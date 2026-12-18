-- Short-lived counters shared by all serverless instances; never store raw IPs.
CREATE TABLE login_limits (
    source_hash bytea PRIMARY KEY,
    attempts integer NOT NULL CHECK (attempts > 0),
    expires_at timestamptz NOT NULL
);
CREATE INDEX login_limits_expires_at_idx ON login_limits(expires_at);
