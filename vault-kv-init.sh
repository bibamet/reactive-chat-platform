#!/bin/sh
set -eu
set -o pipefail

: "${KV_BOOTSTRAP_TOKEN_FILE:?KV_BOOTSTRAP_TOKEN_FILE is not set}"

: "${BFF_POSTGRES_USER:?BFF_POSTGRES_USER is required}"
: "${BFF_POSTGRES_PASSWORD:?BFF_POSTGRES_PASSWORD is required}"
: "${BFF_R2DBC_URL:?BFF_R2DBC_URL is required}"

: "${CHAT_POSTGRES_USER:?CHAT_POSTGRES_USER is required}"
: "${CHAT_POSTGRES_PASSWORD:?CHAT_POSTGRES_PASSWORD is required}"
: "${CHAT_R2DBC_URL:?CHAT_R2DBC_URL is required}"
: "${CHAT_JDBC_URL:?CHAT_JDBC_URL is required}"

: "${MINIO_APP_ACCESS_KEY:?MINIO_APP_ACCESS_KEY is required}"
: "${MINIO_APP_SECRET_KEY:?MINIO_APP_SECRET_KEY is required}"

export VAULT_ADDR="${VAULT_ADDR:-http://vault:8200}"

if [ ! -r "$KV_BOOTSTRAP_TOKEN_FILE" ]; then
    echo "[vault-kv] ERROR: Bootstrap token file is not readable." >&2
    exit 1
fi

VAULT_TOKEN="$(cat "$KV_BOOTSTRAP_TOKEN_FILE")"
export VAULT_TOKEN

if [ -z "$VAULT_TOKEN" ]; then
    echo "[vault-kv] ERROR: Bootstrap token is empty." >&2
    exit 1
fi

echo "[vault-kv] Checking Vault connection..."
vault status >/dev/null

echo "[vault-kv] Reading secrets engines..."
mounts="$(vault secrets list -format=json)"

kv_type="$(printf '%s\n' "$mounts" | jq -r '."kv/".type // empty')"
kv_version="$(printf '%s\n' "$mounts" | jq -r '."kv/".options.version // empty')"

if [ -z "$kv_type" ]; then
    echo "[vault-kv] Enabling KV v2 at kv/..."
    vault secrets enable -path=kv -version=2 kv

    mounts="$(vault secrets list -format=json)"
    kv_type="$(printf '%s\n' "$mounts" | jq -r '."kv/".type // empty')"
    kv_version="$(printf '%s\n' "$mounts" | jq -r '."kv/".options.version // empty')"
fi

if [ "$kv_type" != "kv" ] || [ "$kv_version" != "2" ]; then
    echo "[vault-kv] ERROR: kv/ must be KV v2." >&2
    exit 1
fi

# Check whether a KV v2 secret already exists.
secret_exists() {
    path="$1"

    http_code="$(
        {
            printf 'header = "X-Vault-Token: %s"\n' "$VAULT_TOKEN"
        } | curl \
            --silent \
            --show-error \
            --config - \
            --output /dev/null \
            --write-out '%{http_code}' \
            "$VAULT_ADDR/v1/kv/data/$path"
    )" || {
        echo "[vault-kv] ERROR: Cannot contact Vault API." >&2
        exit 1
    }

    case "$http_code" in
        200)
            return 0
            ;;
        404)
            return 1
            ;;
        *)
            echo "[vault-kv] ERROR: Vault returned HTTP $http_code for $path." >&2
            exit 1
            ;;
    esac
}

create_bff_secret() {
    echo "[vault-kv] Creating BFF database secret..."

    jq -n \
        '{
            options: {cas: 0},
            data: {
                url: env.BFF_R2DBC_URL,
                username: env.BFF_POSTGRES_USER,
                password: env.BFF_POSTGRES_PASSWORD
            }
        }' |
        vault write kv/data/bff/db -
}

create_chat_secret() {
    echo "[vault-kv] Creating WS Chat database secret..."

    jq -n \
        '{
            options: {cas: 0},
            data: {
                r2dbc_url: env.CHAT_R2DBC_URL,
                url: env.CHAT_JDBC_URL,
                username: env.CHAT_POSTGRES_USER,
                password: env.CHAT_POSTGRES_PASSWORD
            }
        }' |
        vault write kv/data/ws-chat/db -
}

create_chat_s3_secret() {
    echo "[vault-kv] Creating WS Chat S3 secret..."

    jq -n \
        '{
            options: {cas: 0},
            data: {
                "app.s3.access-key": env.MINIO_APP_ACCESS_KEY,
                "app.s3.secret-key": env.MINIO_APP_SECRET_KEY
            }
        }' |
        vault write kv/data/ws-chat/s3 -
}

validate_chat_s3_secret() {
    echo "[vault-kv] Validating WS Chat S3 secret..."

    if ! vault read -format=json kv/data/ws-chat/s3 |
        jq -e '
            .data.data["app.s3.access-key"] == env.MINIO_APP_ACCESS_KEY
            and
            .data.data["app.s3.secret-key"] == env.MINIO_APP_SECRET_KEY
        ' >/dev/null
    then
        echo "[vault-kv] ERROR: S3 secret validation failed." >&2
        exit 1
    fi

    echo "[vault-kv] WS Chat S3 secret validated."
}

echo "[vault-kv] Checking application secrets..."

if secret_exists "bff/db"; then
    echo "[vault-kv] BFF database secret exists. Skipping."
else
    create_bff_secret
fi

if secret_exists "ws-chat/db"; then
    echo "[vault-kv] WS Chat database secret exists. Skipping."
else
    create_chat_secret
fi

if secret_exists "ws-chat/s3"; then
    echo "[vault-kv] WS Chat S3 secret exists. Skipping."
else
    create_chat_s3_secret
fi

validate_chat_s3_secret

echo "[vault-kv] KV v2 bootstrap completed."