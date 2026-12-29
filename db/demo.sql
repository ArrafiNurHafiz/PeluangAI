-- Run once with psql as the migration owner. Never reuse the production schema.
\set ON_ERROR_STOP on
BEGIN;
CREATE SCHEMA peluang_demo;
SET LOCAL search_path TO peluang_demo;
\ir 001_auth_assets.sql
\ir 002_profiles.sql
\ir 003_requests.sql
\ir 004_planning.sql
\ir 005_price_offers.sql
\ir 006_rental_returns.sql
\ir 007_login_limits.sql
\ir 008_recovery.sql
\ir 009_production.sql
\ir 010_trust.sql

-- No password login or administrator in the shared demonstration workspace.
INSERT INTO users (username, password_hash) VALUES ('demo', '!'), ('dapur_melati', '!');
INSERT INTO assets (name, unit) VALUES ('Dapur Demo', 'kotak'), ('Dapur Melati', 'kotak');
INSERT INTO asset_access (asset_id, user_id) VALUES (1, 1), (2, 2);
INSERT INTO profiles (user_id, asset_id, category, region, specification, rate_idr)
SELECT user_id, asset_id, 'Katering', 'Bandung', 'Nasi ayam', 10000 FROM asset_access;
INSERT INTO slots (asset_id, starts_at, ends_at, capacity)
SELECT id, now(), now() + interval '30 days', 300 FROM assets;
INSERT INTO requests (owner_id, category, region, specification, unit, quantity, budget_idr,
                      starts_at, ends_at, deadline, splittable, status)
SELECT id, 'Katering', 'Bandung', 'Nasi ayam', 'kotak', 200, 2400000,
       now() + interval '23 days', now() + interval '23 days 2 hours', now() + interval '21 days', true, 'published'
FROM users;
INSERT INTO interests (request_id, user_id, slot_id)
SELECT id, 2, 2 FROM requests WHERE owner_id = 1;

\ir demo_accounts.sql

INSERT INTO businesses(provider_id, name, portfolio)
SELECT u.id, a.name, 'Contoh menu demo: nasi ayam kotak, Bandung.'
FROM users u JOIN asset_access aa ON aa.user_id=u.id JOIN assets a ON a.id=aa.asset_id
WHERE u.username LIKE 'dapur_%' ON CONFLICT (provider_id) DO NOTHING;

GRANT USAGE ON SCHEMA peluang_demo TO :"runtime";
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA peluang_demo TO :"runtime";
GRANT DELETE ON sessions, interests TO :"runtime";
GRANT USAGE ON ALL SEQUENCES IN SCHEMA peluang_demo TO :"runtime";
COMMIT;
