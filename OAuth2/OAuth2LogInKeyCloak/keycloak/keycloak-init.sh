#!/bin/bash

set -Eeuo pipefail

umask 077

KCADM="/opt/keycloak/bin/kcadm.sh"

REALM="demo"
CLIENT_ID="demo-spa"

KEYCLOAK_URL="${KEYCLOAK_URL:-http://keycloak-login:8084}"

fail() {
    echo "KEYCLOAK_INIT_ERROR: $1" >&2
    exit 1
}

require_env() {
    local name="$1"

    if [[ -z "${!name:-}" ]]; then
        fail "Required variable is empty: $name"
    fi
}

require_env KC_BOOTSTRAP_ADMIN_USERNAME
require_env KC_BOOTSTRAP_ADMIN_PASSWORD

SESSION_DIR="$(mktemp -d)"

CONFIG_FILE="${SESSION_DIR}/kcadm.config"

cleanup() {
    rm -rf -- "$SESSION_DIR"
}

trap cleanup EXIT

kc() {
    "$KCADM" "$@" --config "$CONFIG_FILE"
}

validate_password() {
    local password="$1"

    if [[ ! "$password" =~ ^[a-f0-9]{64}$ ]]; then
        fail "Invalid generated demo password format"
    fi
}

echo "========== 1. ADMIN AUTHENTICATION =========="

if ! KC_CLI_PASSWORD="$KC_BOOTSTRAP_ADMIN_PASSWORD" \
    "$KCADM" config credentials \
        --server "$KEYCLOAK_URL" \
        --realm master \
        --user "$KC_BOOTSTRAP_ADMIN_USERNAME" \
        --config "$CONFIG_FILE" \
        > /dev/null 2>&1
then
    fail "Admin authentication failed"
fi

echo "ADMIN_AUTHENTICATION: PASSED"

echo "========== 2. REALM VALIDATION =========="

realm_state="$(
    kc get "realms/${REALM}" \
        --fields enabled \
        --format csv \
        --noquotes
)" || fail "Cannot retrieve realm"

realm_state="${realm_state//$'\r'/}"

[[ "$realm_state" == "true" ]] \
    || fail "Realm is not enabled"

echo "REALM_VALIDATION: PASSED"

echo "========== 3. CLIENT VALIDATION =========="

client_uuid="$(
    kc get clients \
        -r "$REALM" \
        -q "clientId=${CLIENT_ID}" \
        --fields id \
        --format csv \
        --noquotes
)" || fail "Cannot retrieve client"

client_uuid="${client_uuid//$'\r'/}"

[[ "$client_uuid" =~ ^[a-fA-F0-9-]{36}$ ]] \
    || fail "Expected exactly one demo client"

echo "CLIENT_VALIDATION: PASSED"

echo "========== 4. ROLE VALIDATION =========="

client_roles="$(
    kc get-roles \
        -r "$REALM" \
        --cid "$client_uuid" \
        --fields name \
        --format csv \
        --noquotes
)" || fail "Cannot retrieve client roles"

client_roles="${client_roles//$'\r'/}"

for role in USER ADMIN; do
    if ! grep -Fxq -- "$role" <<< "$client_roles"; then
        fail "Required client role not found: $role"
    fi

    echo "CLIENT_ROLE_FOUND: $role"
done

echo "ROLE_VALIDATION: PASSED"

find_user_id() {
    local username="$1"

    kc get users \
        -r "$REALM" \
        -q "username=${username}" \
        -q exact=true \
        --fields id \
        --format csv \
        --noquotes
}

verify_user() {
    local username="$1"
    local user_id="$2"

    shift 2

    local enabled
    local assigned_roles
    local role

    enabled="$(
        kc get "users/${user_id}" \
            -r "$REALM" \
            --fields enabled \
            --format csv \
            --noquotes
    )" || fail "Cannot retrieve user: $username"

    enabled="${enabled//$'\r'/}"

    [[ "$enabled" == "true" ]] \
        || fail "User is disabled: $username"

    assigned_roles="$(
        kc get-roles \
            -r "$REALM" \
            --uid "$user_id" \
            --cid "$client_uuid" \
            --effective \
            --fields name \
            --format csv \
            --noquotes
    )" || fail "Cannot retrieve user roles: $username"

    assigned_roles="${assigned_roles//$'\r'/}"

    for role in "$@"; do
        if ! grep -Fxq -- "$role" <<< "$assigned_roles"; then
            fail "User $username is missing role $role"
        fi

        echo "USER_ROLE_VERIFIED: $username -> $role"
    done

    echo "USER_VALIDATION: $username PASSED"
}

ensure_user() {
    local username="$1"
    local password_variable="$2"
    local first_name="$3"
    local last_name="$4"

    shift 4

    local user_id
    local password
    local role

    user_id="$(find_user_id "$username")" \
        || fail "Cannot search user: $username"

    user_id="${user_id//$'\r'/}"

    if [[ -n "$user_id" ]]; then

        [[ "$user_id" =~ ^[a-fA-F0-9-]{36}$ ]] \
            || fail "Unexpected user lookup result"

        echo "USER_ALREADY_EXISTS: $username"

        verify_user "$username" "$user_id" "$@"

        echo "EXISTING_USER_PRESERVED: $username"

        return
    fi

    require_env "$password_variable"

    password="${!password_variable}"

    validate_password "$password"

    echo "CREATING_USER: $username"

    if ! user_id="$(
        printf '%s\n' \
            "{
                \"username\": \"$username\",
                \"enabled\": true,
                \"firstName\": \"$first_name\",
                \"lastName\": \"$last_name\",
                \"email\": \"${username}@example.invalid\",
                \"emailVerified\": true,
                \"requiredActions\": [],
                \"credentials\": [
                    {
                        \"type\": \"password\",
                        \"value\": \"$password\",
                        \"temporary\": false
                    }
                ]
            }" |
        kc create users \
            -r "$REALM" \
            -f - \
            -i \
            2>/dev/null
    )"; then
        fail "Cannot create user: $username"
    fi

    unset password

    user_id="${user_id//$'\r'/}"

    [[ "$user_id" =~ ^[a-fA-F0-9-]{36}$ ]] \
        || fail "Unexpected created user ID"

    echo "USER_CREATED: $username"

    local role_args=()

    for role in "$@"; do
        role_args+=(--rolename "$role")
    done

    if ! kc add-roles \
        -r "$REALM" \
        --uid "$user_id" \
        --cid "$client_uuid" \
        "${role_args[@]}" \
        > /dev/null 2>&1
    then
        fail "Cannot assign roles to newly created user: $username"
    fi

    echo "USER_ROLES_ASSIGNED: $username"

    verify_user "$username" "$user_id" "$@"
}

echo "========== 5. DEMO USER =========="

ensure_user \
    "demo-user" \
    "KEYCLOAK_DEMO_USER_PASSWORD" \
    "Demo" \
    "User" \
    USER

echo "========== 6. DEMO ADMIN =========="

ensure_user \
    "demo-admin" \
    "KEYCLOAK_DEMO_ADMIN_PASSWORD" \
    "Demo" \
    "Admin" \
    USER ADMIN

echo "KEYCLOAK_INIT: PASSED"