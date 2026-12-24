#!/bin/sh

set -eu
set -o pipefail

: "${MINIO_ROOT_USER:?MINIO_ROOT_USER is required}"
: "${MINIO_ROOT_PASSWORD:?MINIO_ROOT_PASSWORD is required}"

: "${MINIO_APP_ACCESS_KEY:?MINIO_APP_ACCESS_KEY is required}"
: "${MINIO_APP_SECRET_KEY:?MINIO_APP_SECRET_KEY is required}"

MINIO_ENDPOINT="${MINIO_ENDPOINT:-http://storage-s3:9000}"
MINIO_BUCKET="${MINIO_BUCKET:-chat-messages}"

POLICY_NAME="ws-chat-policy"
POLICY_FILE="/bootstrap/policies/ws-chat-policy.json"
POLICY_NORMALIZER="/bootstrap/policies/normalize-policy.jq"

fail() {
    echo "[minio-init] ERROR: $1" >&2
    exit 1
}

log() {
    echo "[minio-init] $1"
}

# Validate configuration.

[ "$MINIO_ROOT_USER" != "$MINIO_APP_ACCESS_KEY" ] ||
    fail "Application user must not be the root user."

[ "$MINIO_BUCKET" = "chat-messages" ] ||
    fail "Bucket name does not match the IAM policy."

[ -r "$POLICY_FILE" ] ||
    fail "IAM policy file is not readable."

[ -r "$POLICY_NORMALIZER" ] ||
    fail "IAM policy normalizer is not readable."

jq -e '
    .Version == "2012-10-17"
    and
    (.Statement | type == "array")
    and
    (.Statement | length > 0)
' "$POLICY_FILE" >/dev/null ||
    fail "Invalid IAM policy file."

# Create temporary MinIO Client configuration.

umask 077

config_dir="$(mktemp -d)"

trap 'rm -rf "$config_dir"' EXIT
trap 'exit 1' HUP INT TERM

mc_cmd() {
    mc \
        --config-dir "$config_dir" \
        --no-color \
        --disable-pager \
        "$@"
}

# Authenticate as administrator.

log "Configuring administrator connection..."

mc_cmd alias set \
    admin \
    "$MINIO_ENDPOINT" \
    "$MINIO_ROOT_USER" \
    "$MINIO_ROOT_PASSWORD" >/dev/null ||
    fail "Cannot configure administrator connection."

mc_cmd admin info admin >/dev/null ||
    fail "Administrator authentication failed."

# Ensure bucket exists.

log "Ensuring bucket exists..."

mc_cmd mb --ignore-existing \
    "admin/$MINIO_BUCKET" >/dev/null ||
    fail "Cannot initialize bucket."

# Verify anonymous access.

log "Checking anonymous access..."

anonymous_info="$(
    mc_cmd --json anonymous get "admin/$MINIO_BUCKET"
)" || fail "Cannot read anonymous access configuration."

if ! printf '%s\n' "$anonymous_info" |
    jq -e '
        .status == "success"
        and
        .permission == "private"
    ' >/dev/null
then
    fail "Bucket is not private or response format is unexpected."
fi

# Read existing IAM policies.

log "Checking IAM policy..."

policies="$(
    mc_cmd --json admin policy list admin
)" || fail "Cannot list IAM policies."

policy_exists="$(
    printf '%s\n' "$policies" |
        jq -s -r --arg name "$POLICY_NAME" '
            if all(.[];
                .status == "success"
                and
                (.policy | type == "string")
            )
            then
                any(.[]; .policy == $name)
            else
                error("Unexpected policy list response")
            end
        '
)" || fail "Cannot parse IAM policies."

case "$policy_exists" in
    false)
        log "Creating application IAM policy..."

        mc_cmd admin policy create \
            admin \
            "$POLICY_NAME" \
            "$POLICY_FILE" >/dev/null ||
            fail "Cannot create IAM policy."
        ;;

    true)
        log "IAM policy already exists."
        ;;

    *)
        fail "Unexpected policy existence result."
        ;;
esac

# Compare normalized IAM policies.

normalize_policy() {
    jq -e -S -c -f "$POLICY_NORMALIZER" "$@"
}

actual_policy="$(
    mc_cmd --json admin policy info admin "$POLICY_NAME" |
        jq -e -c '
            select(.status == "success")
            | .policyInfo.Policy
            | select(type == "object")
        ' |
        normalize_policy
)" || fail "Cannot retrieve or normalize IAM policy."

expected_policy="$(
    normalize_policy "$POLICY_FILE"
)" || fail "Cannot normalize expected IAM policy."

[ "$actual_policy" = "$expected_policy" ] ||
    fail "Existing IAM policy differs from expected policy."

log "IAM policy validated."

# Read existing users.

log "Checking application user..."

users="$(
    mc_cmd --json admin user list admin
)" || fail "Cannot list MinIO users."

user_exists="$(
    printf '%s\n' "$users" |
        jq -s -r --arg user "$MINIO_APP_ACCESS_KEY" '
            if all(.[];
                .status == "success"
                and
                (.accessKey | type == "string")
            )
            then
                any(.[]; .accessKey == $user)
            else
                error("Unexpected user list response")
            end
        '
)" || fail "Cannot parse MinIO users."

case "$user_exists" in
    false)
        log "Creating application user..."

        mc_cmd admin user add \
            admin \
            "$MINIO_APP_ACCESS_KEY" \
            "$MINIO_APP_SECRET_KEY" >/dev/null ||
            fail "Cannot create application user."

        log "Attaching application IAM policy..."

        mc_cmd admin policy attach \
            admin \
            "$POLICY_NAME" \
            --user "$MINIO_APP_ACCESS_KEY" >/dev/null ||
            fail "Cannot attach application IAM policy."
        ;;

    true)
        log "Application user already exists."
        ;;

    *)
        fail "Unexpected user existence result."
        ;;
esac

# Validate application user and direct permissions.

log "Validating application user..."

user_info="$(
    mc_cmd --json admin user info \
        admin \
        "$MINIO_APP_ACCESS_KEY"
)" || fail "Cannot read application user."

if ! printf '%s\n' "$user_info" |
    jq -e \
        --arg user "$MINIO_APP_ACCESS_KEY" \
        --arg policy "$POLICY_NAME" '
            .status == "success"
            and
            .accessKey == $user
            and
            .userStatus == "enabled"
            and
            .policyName == $policy
            and
            ((.memberOf // []) == [])
        ' >/dev/null
then
    fail "Unexpected user status, permissions or response format."
fi

# Verify application credentials.

log "Validating application credentials..."

mc_cmd alias set \
    application \
    "$MINIO_ENDPOINT" \
    "$MINIO_APP_ACCESS_KEY" \
    "$MINIO_APP_SECRET_KEY" >/dev/null ||
    fail "Cannot configure application connection."

mc_cmd ls "application/$MINIO_BUCKET" >/dev/null ||
    fail "Application authentication or bucket access failed."

log "Application credentials validated."

log "MINIO_INIT_COMPLETED"
