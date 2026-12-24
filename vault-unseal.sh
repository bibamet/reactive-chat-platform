#!/bin/sh
set -eu

export VAULT_ADDR="${VAULT_ADDR:-http://vault:8200}"

BOOTSTRAP_POLICY_BFF="${BOOTSTRAP_POLICY_BFF:-bff-approle-bootstrap}"
BOOTSTRAP_POLICY_WS_CHAT="${BOOTSTRAP_POLICY_WS_CHAT:-ws-chat-approle-bootstrap}"
BOOTSTRAP_POLICY_KV="${BOOTSTRAP_POLICY_KV:-kv-bootstrap-policy}"

export BOOTSTRAP_POLICY_BFF
export BOOTSTRAP_POLICY_WS_CHAT
export BOOTSTRAP_POLICY_KV

echo "[vault] Waiting for Vault..."

attempt=0

while :; do
    set +e
    vault status >/dev/null 2>&1
    status_code=$?
    set -e

    case "$status_code" in
        0|2)
            break
            ;;
    esac

    attempt=$((attempt + 1))

    if [ "$attempt" -ge 60 ]; then
        echo "[vault] ERROR: Vault did not become reachable" >&2
        exit 1
    fi

    sleep 1
done

echo "[vault] Checking initialization status..."

set +e
vault operator init -status >/dev/null 2>&1
init_code=$?
set -e

case "$init_code" in
    0)
        echo "[vault] Vault is initialized."
        ;;
    2)
        echo "[vault] ERROR: Vault is not initialized." >&2
        echo "[vault] Run 'vault operator init' manually." >&2
        exit 1
        ;;
    *)
        echo "[vault] ERROR: Cannot determine initialization status." >&2
        exit 1
        ;;
esac

echo "[vault] Checking seal status..."

set +e
vault status >/dev/null 2>&1
status_code=$?
set -e

if [ "$status_code" -eq 2 ]; then
    : "${UNSEAL_KEY1:?UNSEAL_KEY1 is required}"
    : "${UNSEAL_KEY2:?UNSEAL_KEY2 is required}"

    echo "[vault] Unsealing Vault..."

    vault operator unseal "$UNSEAL_KEY1" >/dev/null
    vault operator unseal "$UNSEAL_KEY2" >/dev/null
fi

if ! vault status >/dev/null 2>&1; then
    echo "[vault] ERROR: Vault is still sealed or unavailable" >&2
    exit 1
fi

echo "[vault] Vault is initialized and unsealed."

: "${VAULT_TOKEN:?VAULT_TOKEN is required}"

export VAULT_TOKEN

echo "[vault] Authenticating..."

vault token lookup >/dev/null

echo "[vault] Ensuring audit logging..."

audit_devices="$(vault audit list -format=json)"

if ! printf "%s\n" "$audit_devices" | grep -q '"file/":'; then
    vault audit enable file file_path=/vault/audit/audit.log
fi

unset audit_devices

echo "[vault] Uploading policies..."

vault policy write bff-policy /vault/bff-policy.hcl

vault policy write ws-chat-policy /vault/ws-chat-policy.hcl

vault policy write \
    "$BOOTSTRAP_POLICY_BFF" \
    /vault/bff-approle-bootstrap.hcl

vault policy write \
    "$BOOTSTRAP_POLICY_WS_CHAT" \
    /vault/ws-chat-approle-bootstrap.hcl

vault policy write \
    "$BOOTSTRAP_POLICY_KV" \
    /vault/kv-bootstrap-policy.hcl

echo "[vault] Ensuring AppRole authentication..."

auth_methods="$(vault auth list)"

if ! printf "%s\n" "$auth_methods" | grep -q '^approle/'; then
    vault auth enable approle
fi

unset auth_methods

echo "[vault] Configuring BFF AppRole..."

vault write auth/approle/role/bff-role \
    token_policies="bff-policy" \
    token_ttl="1h" \
    token_max_ttl="4h" \
    secret_id_ttl="0" \
    secret_id_num_uses=0

echo "[vault] Configuring WS Chat AppRole..."

vault write auth/approle/role/ws-chat-role \
    token_policies="ws-chat-policy" \
    token_ttl="1h" \
    token_max_ttl="4h" \
    secret_id_ttl="0" \
    secret_id_num_uses=0

echo "[vault] Creating bootstrap tokens..."

/bin/sh /vault-bootstrap-tokens.sh

echo "[vault] Bootstrap completed successfully."