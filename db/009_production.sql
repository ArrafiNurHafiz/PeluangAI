ALTER TABLE requests ADD COLUMN quality_standard text
    CHECK (length(btrim(quality_standard)) BETWEEN 1 AND 4000);

-- A new nullable column changes to_jsonb(requests). Never copy mutable terms
-- from the live request into an existing approval.
UPDATE proposals SET request_snapshot = request_snapshot || '{"quality_standard":null}'::jsonb
WHERE status = 'active' AND NOT (request_snapshot ? 'quality_standard');

ALTER TABLE tasks
    ADD COLUMN stage text NOT NULL DEFAULT 'pending'
        CHECK (stage IN ('pending', 'ingredients', 'cooking', 'packing', 'ready', 'in_transit')),
    ADD COLUMN submitted_at timestamptz,
    ADD COLUMN accepted_at timestamptz;

CREATE TABLE task_progress (
    task_id bigint NOT NULL REFERENCES tasks(id),
    stage text NOT NULL CHECK (stage IN ('ingredients', 'cooking', 'packing', 'ready', 'in_transit')),
    recorded_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (task_id, stage)
);

CREATE TABLE task_inspections (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    task_id bigint NOT NULL REFERENCES tasks(id),
    submitted_at timestamptz,
    inspected_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    expected_quantity integer NOT NULL CHECK (expected_quantity BETWEEN 1 AND 100000),
    received_quantity integer NOT NULL CHECK (received_quantity BETWEEN 0 AND 100000),
    packaging_ok boolean NOT NULL,
    standard_ok boolean NOT NULL,
    note varchar(500) NOT NULL,
    passed boolean GENERATED ALWAYS AS
        (expected_quantity = received_quantity AND packaging_ok AND standard_ok) STORED
);
CREATE INDEX task_inspections_history ON task_inspections(task_id, id);
