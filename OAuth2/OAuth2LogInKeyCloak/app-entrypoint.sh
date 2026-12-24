#!/bin/sh
set -eu

ENV_FILE="${ENV_FILE:-/vault-bff-credentials/bff-vault-approle.env}"

echo "[app] waiting for $ENV_FILE ..."

for i in $(seq 1 60); do
    if [ -f "$ENV_FILE" ]; then
        break
    fi
    sleep 1
done

if [ ! -f "$ENV_FILE" ]; then
    echo "[app] ERROR: env file not found: $ENV_FILE" >&2
    exit 1
fi

. "$ENV_FILE"

: "${VAULT_ROLE_ID:?VAULT_ROLE_ID is missing}"
: "${VAULT_SECRET_ID:?VAULT_SECRET_ID is missing}"

export VAULT_ROLE_ID VAULT_SECRET_ID

echo "[app] Vault AppRole credentials loaded, starting app..."

exec "$@"