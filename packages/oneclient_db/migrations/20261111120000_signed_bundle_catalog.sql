CREATE TABLE signed_bundle_catalog (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    public_key TEXT NOT NULL,
    active BLOB NOT NULL
);
