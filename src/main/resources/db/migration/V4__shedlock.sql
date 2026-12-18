-- ShedLock's required table: one row per named lock, whoever inserts/updates it first
-- (within the DB's own locking) holds the lock until it expires or is released. Not
-- tenant data, so no RLS - this is platform-operational state, like the tenant table.
CREATE TABLE shedlock (
    name       VARCHAR(64) NOT NULL PRIMARY KEY,
    lock_until TIMESTAMP NOT NULL,
    locked_at  TIMESTAMP NOT NULL,
    locked_by  VARCHAR(255) NOT NULL
);
