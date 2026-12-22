-- Extend an existing demo only. One atomic operation; never reset participants' work.
DO $$
DECLARE
    buyer bigint;
    catering bigint;
    kitchen record;
    provider bigint;
    asset bigint;
    slot bigint;
BEGIN
    SET LOCAL search_path TO peluang_demo;
    INSERT INTO users (username, password_hash) VALUES ('panitia', '!')
    ON CONFLICT (username) DO NOTHING RETURNING id INTO buyer;
    IF buyer IS NULL THEN
        IF (SELECT count(*) FROM users WHERE NOT is_admin AND password_hash = '!'
            AND username IN ('panitia', 'dapur_sari', 'dapur_rasa', 'dapur_nusa', 'dapur_laras', 'dapur_jaya')) <> 6 THEN
            RAISE EXCEPTION 'Incomplete or conflicting demo accounts';
        END IF;
        RETURN;
    END IF;

    INSERT INTO requests (owner_id, category, region, specification, unit, quantity, budget_idr,
                          starts_at, ends_at, deadline, splittable, status)
    VALUES (buyer, 'Katering', 'Bandung', 'Nasi ayam', 'kotak', 400, 5000000,
            now() + interval '23 days', now() + interval '23 days 2 hours', now() + interval '21 days', true, 'published')
    RETURNING id INTO catering;

    FOR kitchen IN SELECT * FROM (VALUES
        ('dapur_sari',  'Dapur Sari',  150, 10500, true),
        ('dapur_rasa',  'Dapur Rasa',  150, 11000, true),
        ('dapur_nusa',  'Dapur Nusa',  100, 11500, true),
        ('dapur_laras', 'Dapur Laras', 120, 10750, false),
        ('dapur_jaya',  'Dapur Jaya',  180, 11250, false)
    ) AS kitchens(username, name, capacity, rate, interested) LOOP
        INSERT INTO users (username, password_hash) VALUES (kitchen.username, '!') RETURNING id INTO provider;
        INSERT INTO assets (name, unit) VALUES (kitchen.name, 'kotak') RETURNING id INTO asset;
        INSERT INTO asset_access (asset_id, user_id) VALUES (asset, provider);
        INSERT INTO profiles (user_id, asset_id, category, region, specification, rate_idr)
        VALUES (provider, asset, 'Katering', 'Bandung', 'Nasi ayam', kitchen.rate);
        INSERT INTO slots (asset_id, starts_at, ends_at, capacity)
        VALUES (asset, now(), now() + interval '30 days', kitchen.capacity) RETURNING id INTO slot;
        IF kitchen.interested THEN
            INSERT INTO interests (request_id, user_id, slot_id) VALUES (catering, provider, slot);
        END IF;
    END LOOP;
END $$;
