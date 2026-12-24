#!/bin/sh
set -eu

DATA_DIR="/vault/file"
AUDIT_DIR="/vault/audit"

prepare_directory() {
    dir="$1"

    mkdir -p "$dir"

    echo "[vault-permissions] Checking ownership: $dir"

    find "$dir" \
        \( ! -user vault -o ! -group vault \) \
        -exec chown vault:vault {} +

    MODE="$(stat -c '%a' "$dir")"

    if [ "$MODE" != "700" ]; then
        echo "[vault-permissions] Changing mode of $dir to 700"
        chmod 700 "$dir"
    fi
}

prepare_directory "$DATA_DIR"
prepare_directory "$AUDIT_DIR"

echo "[vault-permissions] Permissions prepared"
echo "[vault-permissions] Starting standard Vault entrypoint"

exec docker-entrypoint.sh "$@"