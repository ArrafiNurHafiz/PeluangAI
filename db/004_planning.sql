CREATE TABLE proposals (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    request_id bigint NOT NULL REFERENCES requests(id),
    version integer NOT NULL CHECK (version > 0),
    status text NOT NULL CHECK (status IN ('active', 'invalid', 'confirmed')),
    request_snapshot jsonb NOT NULL,
    expires_at timestamptz NOT NULL,
    total_idr bigint NOT NULL CHECK (total_idr >= 0),
    shortage integer NOT NULL CHECK (shortage >= 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (request_id, version)
);
CREATE UNIQUE INDEX proposals_one_active ON proposals(request_id) WHERE status = 'active';

CREATE TABLE proposal_allocations (
    proposal_id bigint NOT NULL REFERENCES proposals(id),
    slot_id bigint NOT NULL REFERENCES slots(id),
    asset_id bigint NOT NULL REFERENCES assets(id),
    profile_id bigint NOT NULL REFERENCES profiles(id),
    provider_id bigint NOT NULL REFERENCES users(id),
    quantity integer NOT NULL CHECK (quantity BETWEEN 1 AND 100000),
    rate_idr bigint NOT NULL CHECK (rate_idr BETWEEN 0 AND 100000000000),
    slot_start timestamptz NOT NULL,
    slot_end timestamptz NOT NULL,
    slot_capacity integer NOT NULL,
    PRIMARY KEY (proposal_id, slot_id)
);
CREATE INDEX proposal_allocations_slot ON proposal_allocations(slot_id);
CREATE INDEX proposal_allocations_profile ON proposal_allocations(profile_id);
CREATE INDEX proposal_allocations_asset_provider ON proposal_allocations(asset_id, provider_id);

CREATE TABLE proposal_decisions (
    proposal_id bigint NOT NULL REFERENCES proposals(id),
    user_id bigint NOT NULL REFERENCES users(id),
    approved boolean NOT NULL,
    decided_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (proposal_id, user_id)
);

CREATE TABLE orders (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    request_id bigint NOT NULL UNIQUE REFERENCES requests(id),
    proposal_id bigint NOT NULL UNIQUE REFERENCES proposals(id),
    owner_id bigint NOT NULL REFERENCES users(id),
    idempotency_key varchar(128) NOT NULL,
    status text NOT NULL CHECK (status IN ('active', 'completed')),
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (owner_id, idempotency_key)
);
CREATE TABLE reservations (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id bigint NOT NULL REFERENCES orders(id),
    slot_id bigint NOT NULL REFERENCES slots(id),
    quantity integer NOT NULL CHECK (quantity BETWEEN 1 AND 100000),
    released integer NOT NULL DEFAULT 0 CHECK (released BETWEEN 0 AND quantity),
    UNIQUE (order_id, slot_id)
);
CREATE TABLE tasks (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id bigint NOT NULL REFERENCES orders(id),
    reservation_id bigint NOT NULL UNIQUE REFERENCES reservations(id),
    provider_id bigint NOT NULL REFERENCES users(id),
    quantity integer NOT NULL CHECK (quantity BETWEEN 1 AND 100000),
    status text NOT NULL CHECK (status IN ('assigned', 'submitted', 'revision', 'accepted', 'cancelled')),
    UNIQUE (order_id, reservation_id)
);
CREATE TABLE incidents (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    task_id bigint NOT NULL REFERENCES tasks(id),
    created_by bigint NOT NULL REFERENCES users(id),
    description text NOT NULL CHECK (length(btrim(description)) > 0),
    completed_quantity integer NOT NULL CHECK (completed_quantity >= 0),
    resolution text NOT NULL CHECK (length(btrim(resolution)) > 0),
    status text NOT NULL CHECK (status IN ('open', 'resolved')),
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX incidents_one_open_task ON incidents(task_id) WHERE status = 'open';
CREATE TABLE incident_approvals (
    incident_id bigint NOT NULL REFERENCES incidents(id),
    user_id bigint NOT NULL REFERENCES users(id),
    PRIMARY KEY (incident_id, user_id)
);

-- Changing a physical slot, its offered profile, or asset authorization closes
-- every affected version, even if a value is later changed back.
CREATE FUNCTION invalidate_slot_proposals() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    UPDATE proposals SET status = 'invalid' WHERE status = 'active' AND id IN
        (SELECT proposal_id FROM proposal_allocations WHERE slot_id = OLD.id);
    RETURN OLD;
END $$;
CREATE TRIGGER planning_slot_changed AFTER DELETE OR UPDATE OF asset_id, starts_at, ends_at, capacity ON slots
    FOR EACH ROW EXECUTE FUNCTION invalidate_slot_proposals();

CREATE FUNCTION invalidate_profile_proposals() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    UPDATE proposals SET status = 'invalid' WHERE status = 'active' AND id IN
        (SELECT proposal_id FROM proposal_allocations WHERE profile_id = OLD.id);
    RETURN OLD;
END $$;
CREATE TRIGGER planning_profile_changed AFTER UPDATE OR DELETE ON profiles
    FOR EACH ROW EXECUTE FUNCTION invalidate_profile_proposals();

CREATE FUNCTION invalidate_access_proposals() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    UPDATE proposals SET status = 'invalid' WHERE status = 'active' AND id IN
        (SELECT proposal_id FROM proposal_allocations WHERE asset_id = OLD.asset_id AND provider_id = OLD.user_id);
    RETURN OLD;
END $$;
CREATE TRIGGER planning_access_removed AFTER UPDATE OR DELETE ON asset_access
    FOR EACH ROW EXECUTE FUNCTION invalidate_access_proposals();
