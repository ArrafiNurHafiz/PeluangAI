#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${TEST_DATABASE_URL:?Gunakan database uji PostgreSQL terisolasi berakhiran _test}"
unset GEMINI_API_KEY NO_COLOR
# Testing the configured router is opt-in. CI and offline runs exercise the failure path.
export TOKENHUB_API_KEY='' GOOGLE_API_KEY='' PELUANG_ASSISTANT=9router
if [[ ${E2E_LIVE_AI:-} != 1 ]]; then export NINEROUTER_API_KEY=''; fi
E2E_PASSWORD=$(openssl rand -hex 24)
E2E_SCHEMA=e2e_$(openssl rand -hex 8)
export E2E_PASSWORD E2E_SCHEMA
../api/.venv/bin/python e2e/setup.py
TLS_DIR=$(mktemp -d)
export TLS_DIR
cleanup() {
  if [[ -n ${server:-} ]]; then kill "$server" 2>/dev/null || true; wait "$server" || true; fi
  rm -f "$TLS_DIR/privkey.pem" "$TLS_DIR/fullchain.pem"
  rmdir "$TLS_DIR"
}
trap cleanup EXIT
openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:prime256v1 -nodes -days 1 \
  -subj '/CN=127.0.0.1' -addext 'subjectAltName=IP:127.0.0.1' \
  -keyout "$TLS_DIR/privkey.pem" -out "$TLS_DIR/fullchain.pem"
export PRIVATE_IP=127.0.0.1
export DATABASE_URL=$TEST_DATABASE_URL
unset TEST_DATABASE_URL
PGOPTIONS="-c search_path=$E2E_SCHEMA" bash ../api/private.sh &
server=$!
unset DATABASE_URL
# Don't reuse an unrelated server on these fixed ports.
origin=https://127.0.0.1:18443
for path in /api/v1/ready /; do
  curl -fs --retry-all-errors --retry 20 --retry-delay 1 --max-time 3 --cacert "$TLS_DIR/fullchain.pem" "$origin$path" -o /dev/null || {
    echo "Gerbang HTTPS tidak siap: $path" >&2; exit 1;
  }
done
kill -0 "$server"
node_modules/.bin/playwright test
# Check that a burst of malformed login requests is throttled before reaching authentication.
status=$(curl -sS --cacert "$TLS_DIR/fullchain.pem" -H "Origin: $origin" -H 'X-Requested-With: XMLHttpRequest' \
  -H 'Content-Type: application/json' -d '{}' -o /dev/null -w '%{http_code}' "$origin/api/v1/auth/login?[1-8]")
[[ $status == *429* ]] || { echo 'Pembatasan login gagal' >&2; exit 1; }
echo 'TLS dan pembatasan login: OK'
