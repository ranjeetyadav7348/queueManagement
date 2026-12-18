-- Fallout from Phase 3's migrator-credentials fix (see V3's comment / PHASES.md): once
-- migrations started running as a more-privileged role than the app's own, every table a
-- migration creates from then on is OWNED by that migrator role, not by the app's runtime
-- role - so the app has no implicit privileges on it. shedlock (V4) and patient_identity
-- (V5) were silently unusable by the running app ("permission denied for table shedlock"
-- on every @Scheduled tick) until this grant. Every migration from here on that creates a
-- table needs its own GRANT if the migrator and app roles differ - there's no "do this
-- once and forget it" fix for that short of making the migrator and app role the same
-- (which defeats the point of a separate, more-privileged migrator role).
GRANT SELECT, INSERT, UPDATE, DELETE ON shedlock TO ${appRole};
GRANT SELECT, INSERT, UPDATE, DELETE ON patient_identity TO ${appRole};
GRANT USAGE, SELECT ON SEQUENCE patient_identity_id_seq TO ${appRole};
