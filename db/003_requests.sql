CREATE TABLE requests (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    owner_id bigint NOT NULL REFERENCES users(id),
    category varchar(120) CHECK (category IS NULL OR length(btrim(category)) > 0),
    region varchar(120) CHECK (region IS NULL OR length(btrim(region)) > 0),
    specification text CHECK (specification IS NULL OR length(btrim(specification)) > 0),
    unit varchar(40) CHECK (unit IS NULL OR length(btrim(unit)) > 0),
    quantity integer CHECK (quantity BETWEEN 1 AND 100000),
    budget_idr bigint CHECK (budget_idr BETWEEN 0 AND 100000000000),
    starts_at timestamptz,
    ends_at timestamptz,
    deadline timestamptz,
    splittable boolean,
    status varchar(20) NOT NULL DEFAULT 'draft' CHECK (status IN ('draft', 'published', 'confirmed')),
    CHECK (starts_at IS NULL OR ends_at IS NULL OR starts_at < ends_at),
    CHECK (deadline IS NULL OR starts_at IS NULL OR deadline <= starts_at),
    CHECK (status = 'draft' OR (category IS NOT NULL AND region IS NOT NULL
        AND specification IS NOT NULL AND unit IS NOT NULL AND quantity IS NOT NULL
        AND budget_idr IS NOT NULL AND starts_at IS NOT NULL AND ends_at IS NOT NULL
        AND deadline IS NOT NULL AND splittable IS NOT NULL))
);
CREATE INDEX requests_owner_idx ON requests(owner_id, id);
CREATE INDEX requests_active_idx ON requests(status, deadline);

CREATE TABLE interests (
    request_id bigint NOT NULL REFERENCES requests(id),
    user_id bigint NOT NULL REFERENCES users(id),
    slot_id bigint NOT NULL REFERENCES slots(id),
    PRIMARY KEY (request_id, user_id, slot_id)
);
CREATE INDEX interests_slot_idx ON interests(slot_id);
