#!/usr/bin/env bash
# HTTP hanya pada loopback; semua akses LAN wajib melalui HTTPS.
set -euo pipefail
cd "$(dirname "$0")"
: "${DATABASE_URL:?Atur DATABASE_URL untuk PostgreSQL aplikasi}"
engine=${CONTAINER_ENGINE:-podman}
mounts=()
export TLS_LISTEN='' TLS_CONFIG='' TUNNEL_CONFIG=''
if [[ ${1:-} == --local ]]; then
  export PRIVATE_IP=127.0.0.1 GATEWAY_PORT=3100
  export PUBLIC_ORIGIN=http://127.0.0.1:3100
elif [[ ${1:-} == --tunnel ]]; then
  : "${TUNNEL_HOST:?Atur TUNNEL_HOST ke nama domain Cloudflare}"
  label='[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?'
  [[ ${#TUNNEL_HOST} -le 253 && $TUNNEL_HOST =~ ^($label\.)+$label$ ]] || {
    echo 'Atur TUNNEL_HOST ke nama domain tanpa protokol, port, atau path.' >&2; exit 1;
  }
  export PRIVATE_IP=127.0.0.1 GATEWAY_PORT=3101
  export PUBLIC_ORIGIN="https://$TUNNEL_HOST"
  export TUNNEL_CONFIG='set_real_ip_from 127.0.0.1; real_ip_header CF-Connecting-IP; if ($http_x_forwarded_proto != https) { return 403; }'
else
  : "${TLS_DIR:?Atur path absolut TLS_DIR berisi fullchain.pem dan privkey.pem}"
  [[ $TLS_DIR == /* && -r "$TLS_DIR/fullchain.pem" && -r "$TLS_DIR/privkey.pem" ]] || {
    echo 'Periksa lokasi dan izin berkas TLS.' >&2; exit 1;
  }
  export PRIVATE_IP=${PRIVATE_IP:-127.0.0.1} GATEWAY_PORT=18443 TLS_LISTEN=ssl
  export TLS_CONFIG='ssl_certificate /etc/peluang/fullchain.pem; ssl_certificate_key /etc/peluang/privkey.pem; ssl_protocols TLSv1.2 TLSv1.3;'
  export PUBLIC_ORIGIN="https://$PRIVATE_IP:$GATEWAY_PORT"
  mounts=(-v "$TLS_DIR:/etc/peluang:ro")
fi
export GATEWAY_HOST=${PUBLIC_ORIGIN#*://} PUBLIC_SCHEME=${PUBLIC_ORIGIN%%:*}
.venv/bin/python - <<'PY'
import os
from ipaddress import IPv4Address, IPv4Network
from socket import SOL_SOCKET, SO_REUSEADDR, socket
ip = IPv4Address(os.environ['PRIVATE_IP'])
if not any(ip in IPv4Network(net) for net in ('127.0.0.0/8','10.0.0.0/8','172.16.0.0/12','192.168.0.0/16')):
    raise SystemExit('PRIVATE_IP harus berupa alamat loopback atau IPv4 privat.')
for host, port in [('127.0.0.1', 18081), (str(ip), int(os.environ['GATEWAY_PORT']))]:
    with socket() as probe:
        probe.setsockopt(SOL_SOCKET, SO_REUSEADDR, 1)
        try:
            probe.bind((host, port))
        except OSError as exc:
            raise SystemExit(f'Tidak bisa menggunakan {host}:{port}: {exc}') from exc
PY
if [[ $TLS_LISTEN == ssl ]]; then
  openssl x509 -in "$TLS_DIR/fullchain.pem" -noout -checkip "$PRIVATE_IP" | grep -q 'does match' || {
    echo 'Sertifikat tidak cocok dengan PRIVATE_IP.' >&2; exit 1;
  }
  openssl x509 -in "$TLS_DIR/fullchain.pem" -checkend 0 -noout
fi
children=()
cleanup() {
  trap - EXIT INT TERM
  for pid in "${children[@]}"; do kill "$pid" 2>/dev/null || true; done
  wait || true
}
trap cleanup EXIT
trap 'exit 130' INT TERM
unset TEST_DATABASE_URL
.venv/bin/uvicorn server:app --host 127.0.0.1 --port 18081 --no-access-log &
children+=("$!")
unset DATABASE_URL TOKENHUB_API_KEY GOOGLE_API_KEY GEMINI_API_KEY NINEROUTER_API_KEY PGPASSWORD PGOPTIONS
"$engine" run --rm --network host -e PRIVATE_IP -e GATEWAY_PORT -e TLS_LISTEN -e TLS_CONFIG \
  -e GATEWAY_HOST -e PUBLIC_SCHEME -e TUNNEL_CONFIG \
  -v "$PWD/private.conf.template:/etc/nginx/templates/default.conf.template:ro" \
  "${mounts[@]}" docker.io/library/nginx:1.28-alpine &
children+=("$!")
echo "Alamat API: $PUBLIC_ORIGIN/api/v1/"
wait -n
exit 1
