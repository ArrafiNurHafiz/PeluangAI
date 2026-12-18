-- A task's acceptance or cancellation is not evidence of physical return.
ALTER TABLE reservations ADD COLUMN returned_at timestamptz;
CREATE INDEX reservations_pending_by_slot ON reservations(slot_id) WHERE returned_at IS NULL;

-- Existing approvals predate asset-wide holds and may already conflict.
UPDATE proposals SET status = 'invalid'
WHERE status = 'active' AND lower(request_snapshot->>'unit') = 'hari';
