#!/bin/sh
set -eu

BFF_UID=10001
BFF_GID=10001

WS_CHAT_UID=10002
WS_CHAT_GID=10002

: "${VAULT_ADDR:?Need VAULT_ADDR}"
: "${BFF_BOOTSTRAP_TOKEN_FILE:?BFF_BOOTSTRAP_TOKEN_FILE is required}"
: "${WS_CHAT_BOOTSTRAP_TOKEN_FILE:?WS_CHAT_BOOTSTRAP_TOKEN_FILE is required}"
: "${BFF_VAULT_APPROLE_NAME:=bff-role}"
: "${WS_CHAT_VAULT_APPROLE_NAME:=ws-chat-role}"
: "${BFF_OUT_ENV_FILE:?BFF_OUT_ENV_FILE is required}"
: "${WS_CHAT_OUT_ENV_FILE:?WS_CHAT_OUT_ENV_FILE is required}"

BFF_OUT_DIR="$(dirname "$BFF_OUT_ENV_FILE")"
WS_CHAT_OUT_DIR="$(dirname "$WS_CHAT_OUT_ENV_FILE")"

BFF_TMP_FILE=""
WS_CHAT_TMP_FILE=""

cleanup() {
    if [ -n "$BFF_TMP_FILE" ]; then
        rm -f "$BFF_TMP_FILE"
    fi

    if [ -n "$WS_CHAT_TMP_FILE" ]; then
        rm -f "$WS_CHAT_TMP_FILE"
    fi
}

trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
trap 'exit 129' HUP

if [ ! -f "$BFF_BOOTSTRAP_TOKEN_FILE" ]; then
  echo "[init] ERROR: bootstrap token file not found: $BFF_BOOTSTRAP_TOKEN_FILE" >&2
  exit 1
fi

BFF_VAULT_BOOTSTRAP_TOKEN="$(cat "$BFF_BOOTSTRAP_TOKEN_FILE")"
if [ -z "$BFF_VAULT_BOOTSTRAP_TOKEN" ]; then
  echo "[init] ERROR: bootstrap token file is empty: $BFF_BOOTSTRAP_TOKEN_FILE" >&2
  exit 1
fi

export VAULT_ADDR
export VAULT_TOKEN="$BFF_VAULT_BOOTSTRAP_TOKEN"

echo "[init] waiting for vault health..."

attempt=0

until vault status >/dev/null 2>&1; do
    attempt=$((attempt + 1))

    if [ "$attempt" -ge 60 ]; then
        echo "[init] ERROR: Vault did not become ready" >&2
        exit 1
    fi

    sleep 1
done

echo "[init] Vault is ready."

echo "[init] fetching role_id..."
ROLE_ID="$(vault read -field=role_id auth/approle/role/${BFF_VAULT_APPROLE_NAME}/role-id)"

echo "[init] generating secret_id..."
SECRET_ID="$(vault write -field=secret_id -f auth/approle/role/${BFF_VAULT_APPROLE_NAME}/secret-id)"

umask 077
mkdir -p "$BFF_OUT_DIR"
chown 0:0 "$BFF_OUT_DIR"
chmod 700 "$BFF_OUT_DIR"

# BFF credentials

BFF_TMP_FILE="$(mktemp "$BFF_OUT_DIR/.credentials.XXXXXX")"

cat > "$BFF_TMP_FILE" <<EOF
VAULT_ROLE_ID=$ROLE_ID
VAULT_SECRET_ID=$SECRET_ID
EOF

chown "$BFF_UID:$BFF_GID" "$BFF_TMP_FILE"
chmod 400 "$BFF_TMP_FILE"

mv -f "$BFF_TMP_FILE" "$BFF_OUT_ENV_FILE"
BFF_TMP_FILE=""

chown "$BFF_UID:$BFF_GID" "$BFF_OUT_DIR"
chmod 500 "$BFF_OUT_DIR"

echo "[init] wrote $BFF_OUT_ENV_FILE"

if [ ! -f "$WS_CHAT_BOOTSTRAP_TOKEN_FILE" ]; then
  echo "[init] ERROR: bootstrap token file not found: $WS_CHAT_BOOTSTRAP_TOKEN_FILE" >&2
  exit 1
fi

WS_CHAT_VAULT_BOOTSTRAP_TOKEN="$(cat "$WS_CHAT_BOOTSTRAP_TOKEN_FILE")"
if [ -z "$WS_CHAT_VAULT_BOOTSTRAP_TOKEN" ]; then
  echo "[init] ERROR: bootstrap token file is empty: $WS_CHAT_BOOTSTRAP_TOKEN_FILE" >&2
  exit 1
fi

export VAULT_TOKEN="$WS_CHAT_VAULT_BOOTSTRAP_TOKEN"

echo "[init] fetching role_id..."
ROLE_ID="$(vault read -field=role_id auth/approle/role/${WS_CHAT_VAULT_APPROLE_NAME}/role-id)"

echo "[init] generating secret_id..."
SECRET_ID="$(vault write -field=secret_id -f auth/approle/role/${WS_CHAT_VAULT_APPROLE_NAME}/secret-id)"

# WS Chat credentials

mkdir -p "$WS_CHAT_OUT_DIR"
chown 0:0 "$WS_CHAT_OUT_DIR"
chmod 700 "$WS_CHAT_OUT_DIR"

WS_CHAT_TMP_FILE="$(mktemp "$WS_CHAT_OUT_DIR/.credentials.XXXXXX")"

cat > "$WS_CHAT_TMP_FILE" <<EOF
VAULT_ROLE_ID=$ROLE_ID
VAULT_SECRET_ID=$SECRET_ID
EOF

chown "$WS_CHAT_UID:$WS_CHAT_GID" "$WS_CHAT_TMP_FILE"
chmod 400 "$WS_CHAT_TMP_FILE"

mv -f "$WS_CHAT_TMP_FILE" "$WS_CHAT_OUT_ENV_FILE"
WS_CHAT_TMP_FILE=""

chown "$WS_CHAT_UID:$WS_CHAT_GID" "$WS_CHAT_OUT_DIR"
chmod 500 "$WS_CHAT_OUT_DIR"

echo "[init] wrote $WS_CHAT_OUT_ENV_FILE"