"""Provision accounts locally by an operator with database access."""
import argparse
import getpass
import os
import re

import psycopg
from argon2 import PasswordHasher


def main() -> None:
    parser = argparse.ArgumentParser(description="Provision a local PeluangAI account")
    parser.add_argument("--bootstrap", action="store_true", help="Create the initial admin only if there are no accounts")
    parser.add_argument("--admin", action="store_true", help="Grant administrator rights (operator action)")
    args = parser.parse_args()
    username = input("Username: ").strip()
    if not re.fullmatch(r"[A-Za-z0-9_.-]{3,64}", username):
        parser.error("Username must contain 3–64 letters, digits, dots, underscores or hyphens")
    password = getpass.getpass("Password (at least 12 characters): ")
    if len(password) < 12 or len(password) > 1024:
        parser.error("Password must contain 12–1024 characters")
    if password != getpass.getpass("Confirm password: "):
        parser.error("Passwords do not match")
    password_hash = PasswordHasher().hash(password)
    with psycopg.connect(os.environ["DATABASE_URL"]) as db:
        # Serialize first-admin initialization against other provisioning processes.
        db.execute("LOCK TABLE users IN SHARE ROW EXCLUSIVE MODE")
        existing = db.execute("SELECT EXISTS (SELECT 1 FROM users)").fetchone()[0]
        if args.bootstrap and existing:
            parser.error("Bootstrap is only allowed when no accounts exist")
        if not args.bootstrap and not existing:
            parser.error("Bootstrap an administrator first")
        db.execute("INSERT INTO users (username, password_hash, is_admin) VALUES (%s, %s, %s)",
                   (username, password_hash, args.bootstrap or args.admin))
    print("Account created.")


if __name__ == "__main__":
    main()
