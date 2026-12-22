CREATE TABLE asset_access (
    asset_id bigint NOT NULL REFERENCES assets(id),
    user_id bigint NOT NULL REFERENCES users(id),
    PRIMARY KEY (asset_id, user_id)
);

CREATE TABLE profiles (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id bigint NOT NULL REFERENCES users(id),
    asset_id bigint NOT NULL REFERENCES assets(id),
    category varchar(120),
    region varchar(120),
    specification text,
    rate_idr bigint CHECK (rate_idr BETWEEN 0 AND 100000000000)
);
CREATE INDEX profiles_user_id_idx ON profiles(user_id);
CREATE INDEX profiles_asset_id_idx ON profiles(asset_id);

CREATE TABLE slots (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    asset_id bigint NOT NULL REFERENCES assets(id),
    starts_at timestamptz NOT NULL,
    ends_at timestamptz NOT NULL,
    capacity integer NOT NULL CHECK (capacity BETWEEN 1 AND 100000),
    reserved integer NOT NULL DEFAULT 0 CHECK (reserved BETWEEN 0 AND capacity),
    CHECK (starts_at < ends_at)
);
CREATE INDEX slots_asset_interval_idx ON slots(asset_id, starts_at, ends_at);
