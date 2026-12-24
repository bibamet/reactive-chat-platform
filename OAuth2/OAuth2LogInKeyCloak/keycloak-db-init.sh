#!/bin/sh

set -eu

: "${PGHOST:?PGHOST is required}"
: "${PGPORT:?PGPORT is required}"
: "${PGUSER:?PGUSER is required}"
: "${PGPASSWORD:?PGPASSWORD is required}"

: "${KEYCLOAK_DB_NAME:?KEYCLOAK_DB_NAME is required}"
: "${KEYCLOAK_DB_USER:?KEYCLOAK_DB_USER is required}"
: "${KEYCLOAK_DB_PASSWORD:?KEYCLOAK_DB_PASSWORD is required}"

export PGPASSWORD

echo "Starting Keycloak database initialization"

# Validate identifiers
for identifier in "$KEYCLOAK_DB_NAME" "$KEYCLOAK_DB_USER"; do
    if ! printf '%s\n' "$identifier" |
        grep -Eq '^[a-z_][a-z0-9_]{0,62}$'; then
        echo "Invalid PostgreSQL identifier" >&2
        exit 1
    fi
done

# Validate generated password format
if ! printf '%s\n' "$KEYCLOAK_DB_PASSWORD" |
    grep -Eq '^[a-f0-9]{64}$'; then
    echo "Expected a 64-character hexadecimal password" >&2
    exit 1
fi

if [ "$KEYCLOAK_DB_USER" = "$PGUSER" ]; then
    echo "Keycloak must use a separate database role" >&2
    exit 1
fi

run_psql() {
    psql -X -w -At \
        -v ON_ERROR_STOP=1 \
        -d postgres "$@"
}

# Check PostgreSQL connectivity
run_psql -c "SELECT 1;" >/dev/null

echo "PostgreSQL connection established"

# Check whether the role exists
role_exists=$(run_psql -c "
    SELECT EXISTS (
        SELECT 1
        FROM pg_roles
        WHERE rolname = '$KEYCLOAK_DB_USER'
    );
")

if [ "$role_exists" = "f" ]; then

    if ! run_psql >/dev/null 2>&1 <<SQL
CREATE ROLE "$KEYCLOAK_DB_USER"
    WITH LOGIN
    NOSUPERUSER
    NOCREATEDB
    NOCREATEROLE
    NOREPLICATION
    NOBYPASSRLS
    PASSWORD '$KEYCLOAK_DB_PASSWORD';
SQL
    then
        echo "Keycloak role creation failed" >&2
        exit 1
    fi

    echo "Keycloak role created"

else
    echo "Keycloak role already exists"
fi

# Verify role attributes
role_valid=$(run_psql -c "
    SELECT EXISTS (
        SELECT 1
        FROM pg_roles
        WHERE rolname = '$KEYCLOAK_DB_USER'
          AND rolcanlogin
          AND NOT rolsuper
          AND NOT rolcreatedb
          AND NOT rolcreaterole
          AND NOT rolreplication
          AND NOT rolbypassrls
    );
")

if [ "$role_valid" != "t" ]; then
    echo "Unexpected Keycloak role privileges" >&2
    exit 1
fi

echo "Keycloak role attributes verified"

# Check whether the database exists
database_exists=$(run_psql -c "
    SELECT EXISTS (
        SELECT 1
        FROM pg_database
        WHERE datname = '$KEYCLOAK_DB_NAME'
    );
")

if [ "$database_exists" = "f" ]; then

    run_psql -c "
        CREATE DATABASE \"$KEYCLOAK_DB_NAME\"
        OWNER \"$KEYCLOAK_DB_USER\";
    " >/dev/null

    echo "Keycloak database created"

else
    echo "Keycloak database already exists"
fi

# Verify database ownership
database_valid=$(run_psql -c "
    SELECT EXISTS (
        SELECT 1
        FROM pg_database
        WHERE datname = '$KEYCLOAK_DB_NAME'
          AND pg_get_userbyid(datdba) = '$KEYCLOAK_DB_USER'
          AND datallowconn
    );
")

if [ "$database_valid" != "t" ]; then
    echo "Unexpected Keycloak database configuration" >&2
    exit 1
fi

echo "Keycloak database ownership verified"

# Restrict access to application databases

echo "Configuring database access privileges"

run_psql <<SQL
BEGIN;

REVOKE ALL PRIVILEGES
    ON DATABASE testdb
    FROM PUBLIC;

REVOKE ALL PRIVILEGES
    ON DATABASE "$KEYCLOAK_DB_NAME"
    FROM PUBLIC;

GRANT CONNECT
    ON DATABASE "$KEYCLOAK_DB_NAME"
    TO "$KEYCLOAK_DB_USER";

COMMIT;
SQL

echo "Database access privileges configured"

# Restrict access to the BFF public schema

psql -X -w -At -v ON_ERROR_STOP=1 -d testdb <<SQL
REVOKE ALL PRIVILEGES
    ON SCHEMA public
    FROM PUBLIC;
SQL

echo "BFF schema privileges configured"

# Configure Keycloak public schema privileges

psql -X -w -At -v ON_ERROR_STOP=1 \
    -d "$KEYCLOAK_DB_NAME" <<SQL
BEGIN;

REVOKE ALL PRIVILEGES
    ON SCHEMA public
    FROM PUBLIC;

GRANT USAGE, CREATE
    ON SCHEMA public
    TO "$KEYCLOAK_DB_USER";

COMMIT;
SQL

echo "Keycloak schema privileges configured"

# Verify connectivity using Keycloak credentials
if ! PGPASSWORD="$KEYCLOAK_DB_PASSWORD" \
    psql -X -w -At \
        -v ON_ERROR_STOP=1 \
        -U "$KEYCLOAK_DB_USER" \
        -d "$KEYCLOAK_DB_NAME" \
        -c "SELECT 1;" >/dev/null; then

    echo "Keycloak database authentication failed" >&2
    exit 1
fi

echo "Keycloak database authentication verified"

echo "KEYCLOAK_DATABASE_INIT_PASSED"