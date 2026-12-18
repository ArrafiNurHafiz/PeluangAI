"""Provision a new, isolated schema on a disposable test server only."""
import os
from pathlib import Path

import psycopg
from argon2 import PasswordHasher
from psycopg import sql

with psycopg.connect(os.environ['TEST_DATABASE_URL']) as conn:
    if not conn.info.dbname.endswith('_test'):
        raise SystemExit('Gunakan database terisolasi berakhiran _test.')
    schema = sql.Identifier(os.environ['E2E_SCHEMA'])
    conn.execute(sql.SQL('CREATE SCHEMA {}').format(schema))
    conn.execute(sql.SQL('SET LOCAL search_path TO {}').format(schema))
    for path in sorted((Path(__file__).resolve().parents[3] / 'db').glob('*.sql')):
        conn.execute(path.read_text())
    for username in ('operator', 'pemesan', 'mitra1', 'mitra2'):
        conn.execute('INSERT INTO users (username, password_hash, is_admin) VALUES (%s,%s,%s)',
                     (username, PasswordHasher().hash(os.environ['E2E_PASSWORD']), username == 'operator'))
