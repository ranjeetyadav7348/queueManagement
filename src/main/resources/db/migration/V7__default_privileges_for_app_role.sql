-- Broader, forward-looking fix for the grant gap V6 patched one table at a time: rather
-- than remembering a GRANT in every future migration that creates a table, set default
-- privileges once so every future table the migrator role creates automatically grants
-- the app role access too. ALTER DEFAULT PRIVILEGES here applies to objects created by
-- whichever role runs this migration (the migrator) - exactly the role whose future
-- CREATE TABLE statements need to keep granting the app role access.
--
-- Also re-grants on everything that exists right now, which matters most on a brand new
-- deployment where every table from V1 onward was created by the migrator role from the
-- very first migration (unlike this project's own dev history, where V1-V3 happened to
-- be created by the app role itself, before a separate migrator role existed at all).
GRANT USAGE ON SCHEMA public TO ${appRole};
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO ${appRole};
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO ${appRole};

ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO ${appRole};
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT USAGE, SELECT ON SEQUENCES TO ${appRole};
