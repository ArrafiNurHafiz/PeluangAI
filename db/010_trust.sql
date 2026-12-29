-- A provider can manage several assets; identity and reputation follow the provider.
CREATE TABLE businesses (
    provider_id bigint PRIMARY KEY REFERENCES users(id),
    name varchar(120) NOT NULL CHECK (length(btrim(name)) > 0),
    portfolio varchar(2000) NOT NULL DEFAULT '',
    version bigint NOT NULL DEFAULT 1 CHECK (version > 0),
    verified boolean NOT NULL DEFAULT false,
    checked_by bigint REFERENCES users(id) CHECK (checked_by <> provider_id),
    checked_at timestamptz,
    CHECK ((checked_by IS NULL) = (checked_at IS NULL)),
    CHECK (NOT verified OR checked_by IS NOT NULL)
);
CREATE INDEX asset_access_user ON asset_access(user_id);
CREATE INDEX tasks_provider_history ON tasks(provider_id) WHERE status IN ('accepted', 'cancelled');

CREATE TABLE task_reviews (
    task_id bigint PRIMARY KEY REFERENCES tasks(id),
    reviewer_id bigint NOT NULL REFERENCES users(id),
    rating smallint NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment varchar(600) NOT NULL DEFAULT '',
    created_at timestamptz NOT NULL DEFAULT now()
);
