-- A special price belongs only to the immutable quantity in a plan version.
ALTER TABLE proposal_allocations
    ADD COLUMN profile_rate_idr bigint,
    ADD COLUMN note varchar(300),
    ADD CONSTRAINT price_offer_below_profile CHECK (
        (profile_rate_idr IS NULL AND note IS NULL) OR
        (profile_rate_idr IS NOT NULL AND profile_rate_idr > rate_idr AND profile_rate_idr <= 100000000000)
    );
