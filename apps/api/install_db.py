"""Initialize the managed, persistent installation. Never run against a review database."""
import hashlib
import os
import secrets
from pathlib import Path

import psycopg
from argon2 import PasswordHasher
from psycopg import sql

API = Path(__file__).resolve().parent
STATE = API / '.local'


def initialize(db):
    db.execute("SELECT pg_advisory_xact_lock(71253012)")
    db.execute('CREATE SCHEMA IF NOT EXISTS installer')
    db.execute('''CREATE TABLE IF NOT EXISTS installer.migrations (
                    filename text PRIMARY KEY, checksum text NOT NULL)''')
    applied = dict(db.execute('SELECT filename, checksum FROM installer.migrations'))
    migrations = sorted((API.parents[1] / 'db').glob('[0-9][0-9][0-9]_*.sql'))
    if not migrations or set(applied) - {path.name for path in migrations}:
        raise SystemExit('Berkas migrasi tidak lengkap. Database tidak diubah.')
    for path in migrations:
        content = path.read_bytes()
        checksum = hashlib.sha256(content).hexdigest()
        if path.name not in applied:
            db.execute(content.decode())
            db.execute('INSERT INTO installer.migrations VALUES (%s, %s)', (path.name, checksum))
        elif applied[path.name] != checksum:
            raise SystemExit(f'Migrasi berubah: {path.name}. Gunakan migrasi baru.')

    if not db.execute("SELECT 1 FROM pg_roles WHERE rolname='peluang_app'").fetchone():
        password = (STATE / 'app-password').read_bytes().strip()
        verifier = db.pgconn.encrypt_password(password, b'peluang_app', b'scram-sha-256').decode()
        db.execute(sql.SQL('CREATE ROLE peluang_app LOGIN PASSWORD {}').format(sql.Literal(verifier)))
    db.execute('GRANT USAGE ON SCHEMA public TO peluang_app')
    db.execute('GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA public TO peluang_app')
    db.execute('GRANT DELETE ON sessions, login_limits, asset_access, interests TO peluang_app')
    db.execute('GRANT USAGE ON ALL SEQUENCES IN SCHEMA public TO peluang_app')

    if not db.execute('SELECT 1 FROM users LIMIT 1').fetchone():
        # Write before commit so a failed disk write never leaves an inaccessible admin.
        credentials = STATE / 'initial-admin'
        if not credentials.exists():
            with credentials.open('x') as file:
                file.write(secrets.token_urlsafe(24) + '\n')
        password = credentials.read_text().strip()
        if len(password) < 12:
            raise SystemExit('Berkas sandi awal tidak lengkap.')
        db.execute("INSERT INTO users(username,password_hash,is_admin) VALUES('admin', %s, true)",
                   (PasswordHasher().hash(password),))
    if not db.execute('SELECT 1 FROM users WHERE is_admin').fetchone():
        raise SystemExit('Tidak ada administrator. Periksa database sebelum melanjutkan.')


if __name__ == '__main__':
    with psycopg.connect(host='127.0.0.1', port=int(os.environ['PGPORT']), dbname='peluang', user='postgres',
                         password=(STATE / 'postgres-password').read_text().strip()) as connection:
        initialize(connection)
    print('Skema, izin aplikasi, dan akun administrator siap.')
