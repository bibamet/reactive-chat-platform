
#!/bin/sh
set -eu

export VAULT_ADDR="${VAULT_ADDR:-http://vault:8200}"

: "${VAULT_TOKEN:?VAULT_TOKEN is required}"

BFF_BOOTSTRAP_TOKEN_FILE="${BFF_BOOTSTRAP_TOKEN_FILE:?BFF_BOOTSTRAP_TOKEN_FILE is required}"
WS_CHAT_BOOTSTRAP_TOKEN_FILE="${WS_CHAT_BOOTSTRAP_TOKEN_FILE:?WS_CHAT_BOOTSTRAP_TOKEN_FILE is required}"
KV_BOOTSTRAP_TOKEN_FILE="${KV_BOOTSTRAP_TOKEN_FILE:-/vault-kv-bootstrap/bootstrap-kv.token}"

BOOTSTRAP_POLICY_BFF="${BOOTSTRAP_POLICY_BFF:-bff-approle-bootstrap}"
BOOTSTRAP_POLICY_WS_CHAT="${BOOTSTRAP_POLICY_WS_CHAT:-ws-chat-approle-bootstrap}"
BOOTSTRAP_POLICY_KV="${BOOTSTRAP_POLICY_KV:-kv-bootstrap-policy}"

BOOTSTRAP_TTL="${BOOTSTRAP_TTL:-24h}"
KV_BOOTSTRAP_TTL="${KV_BOOTSTRAP_TTL:-1h}"

VAULT_UID=100
VAULT_GID=1000

BFF_BOOTSTRAP_DIR="$(dirname "$BFF_BOOTSTRAP_TOKEN_FILE")"
WS_CHAT_BOOTSTRAP_DIR="$(dirname "$WS_CHAT_BOOTSTRAP_TOKEN_FILE")"
KV_BOOTSTRAP_DIR="$(dirname "$KV_BOOTSTRAP_TOKEN_FILE")"

umask 077

BOOTSTRAP_TMP_FILE=""

cleanup() {
    if [ -n "$BOOTSTRAP_TMP_FILE" ]; then
        rm -f "$BOOTSTRAP_TMP_FILE"
    fi
}

trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
trap 'exit 129' HUP

prepare_directory() {
    directory="$1"
    owner_uid="$2"
    owner_gid="$3"

    mkdir -p "$directory"
    chown "$owner_uid:$owner_gid" "$directory"
    chmod 700 "$directory"
}

create_bootstrap_token() {
    token_file="$1"
    token_policy="$2"
    token_ttl="$3"
    token_uid="$4"
    token_gid="$5"

    token_dir="$(dirname "$token_file")"

    BOOTSTRAP_TMP_FILE="$(mktemp "$token_dir/.bootstrap.XXXXXX")"

    vault token create \
        -policy="$token_policy" \
        -ttl="$token_ttl" \
        -field=token > "$BOOTSTRAP_TMP_FILE"

    if [ ! -s "$BOOTSTRAP_TMP_FILE" ]; then
        echo "[vault-bootstrap] ERROR: Generated token is empty" >&2
        exit 1
    fi

    chown "$token_uid:$token_gid" "$BOOTSTRAP_TMP_FILE"
    chmod 600 "$BOOTSTRAP_TMP_FILE"

    mv -f "$BOOTSTRAP_TMP_FILE" "$token_file"
    BOOTSTRAP_TMP_FILE=""

    echo "[vault-bootstrap] Token written to $token_file"
}

if [ "$(id -u)" -ne 0 ]; then
    echo "[vault-bootstrap] ERROR: Script must run as root" >&2
    exit 1
fi

echo "[vault-bootstrap] Checking Vault status..."

if ! vault status >/dev/null 2>&1; then
    echo "[vault-bootstrap] ERROR: Vault is sealed or unavailable" >&2
    exit 1
fi

echo "[vault-bootstrap] Checking authentication..."

vault token lookup >/dev/null

echo "[vault-bootstrap] Checking bootstrap policies..."

for policy in \
    "$BOOTSTRAP_POLICY_BFF" \
    "$BOOTSTRAP_POLICY_WS_CHAT" \
    "$BOOTSTRAP_POLICY_KV"
do
    vault policy read "$policy" >/dev/null
done

echo "[vault-bootstrap] Preparing directories..."

prepare_directory "$BFF_BOOTSTRAP_DIR" 0 0
prepare_directory "$WS_CHAT_BOOTSTRAP_DIR" 0 0
prepare_directory "$KV_BOOTSTRAP_DIR" "$VAULT_UID" "$VAULT_GID"

echo "[vault-bootstrap] Creating BFF bootstrap token..."

create_bootstrap_token \
    "$BFF_BOOTSTRAP_TOKEN_FILE" \
    "$BOOTSTRAP_POLICY_BFF" \
    "$BOOTSTRAP_TTL" \
    0 \
    0

echo "[vault-bootstrap] Creating WS Chat bootstrap token..."

create_bootstrap_token \
    "$WS_CHAT_BOOTSTRAP_TOKEN_FILE" \
    "$BOOTSTRAP_POLICY_WS_CHAT" \
    "$BOOTSTRAP_TTL" \
    0 \
    0

echo "[vault-bootstrap] Creating KV bootstrap token..."

create_bootstrap_token \
    "$KV_BOOTSTRAP_TOKEN_FILE" \
    "$BOOTSTRAP_POLICY_KV" \
    "$KV_BOOTSTRAP_TTL" \
    "$VAULT_UID" \
    "$VAULT_GID"

echo "[vault-bootstrap] Bootstrap tokens created successfully."