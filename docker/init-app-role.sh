#!/bin/bash
# Runs once, automatically, the first time the postgres container initializes its data
# directory (docker-entrypoint-initdb.d convention). POSTGRES_USER is a SUPERUSER by
# design of the official postgres image - using it as the app's runtime role would make
# every FORCE ROW LEVEL SECURITY policy in this project silently bypassed (superusers
# always bypass RLS, no error, just quietly wrong). So POSTGRES_USER here is the
# migrator role (matches DB_MIGRATOR_USER), and this script creates a second, ordinary
# LOGIN role for the app's actual runtime connections (matches DB_USER) - no superuser,
# no BYPASSRLS, exactly what Phase 2's isolation guarantee depends on.
set -e

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<-EOSQL
    DO \$\$
    BEGIN
       IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = '${APP_DB_USER}') THEN
          CREATE ROLE "${APP_DB_USER}" LOGIN PASSWORD '${APP_DB_PASSWORD}';
       END IF;
    END
    \$\$;
    GRANT CONNECT ON DATABASE ${POSTGRES_DB} TO "${APP_DB_USER}";
EOSQL
