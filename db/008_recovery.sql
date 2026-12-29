-- A task may be reduced more than once. Keep each release separate from
-- reservations.released, which is cumulative. Old approvals never waive costs.
ALTER TABLE incidents
    ADD COLUMN waive_cost boolean NOT NULL DEFAULT false,
    ADD COLUMN released_quantity integer CHECK (released_quantity BETWEEN 0 AND 100000);

WITH releases AS (
    SELECT i.id, lag(i.completed_quantity, 1, r.quantity) OVER
        (PARTITION BY i.task_id ORDER BY i.id) - i.completed_quantity AS quantity
    FROM incidents i JOIN tasks t ON t.id = i.task_id
    JOIN reservations r ON r.id = t.reservation_id
    WHERE i.status = 'resolved'
)
UPDATE incidents i SET released_quantity = releases.quantity FROM releases WHERE i.id = releases.id;
ALTER TABLE incidents ADD CHECK ((status = 'resolved') = (released_quantity IS NOT NULL));
CREATE INDEX incidents_resolved_task ON incidents(task_id) WHERE status = 'resolved';

-- One replacement per incident. Descendants share the original request's
-- lock and spending limit even when a replacement itself needs recovery.
ALTER TABLE requests
    ADD COLUMN recovery_incident_id bigint UNIQUE REFERENCES incidents(id),
    ADD COLUMN recovery_root_id bigint REFERENCES requests(id),
    ADD CHECK ((recovery_incident_id IS NULL) = (recovery_root_id IS NULL)),
    ADD CHECK (recovery_root_id <> id);
CREATE INDEX requests_recovery_family ON requests(recovery_root_id) WHERE recovery_root_id IS NOT NULL;

-- Preserve outstanding approvals: the new links are null on existing requests.
UPDATE proposals SET request_snapshot = request_snapshot ||
    '{"recovery_incident_id":null,"recovery_root_id":null}'::jsonb WHERE status = 'active';
