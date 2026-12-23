#!/usr/bin/env bash
set -euo pipefail

: "${KEYCLOAK_URL:=http://localhost:8091}"
: "${KEYCLOAK_REALM:=loanpayment}"
: "${KEYCLOAK_ADMIN:=admin}"
: "${KEYCLOAK_ADMIN_PASSWORD:?Set KEYCLOAK_ADMIN_PASSWORD in environment}"
: "${DEMO_CUSTOMER_PASSWORD:?Set DEMO_CUSTOMER_PASSWORD in environment}"
: "${DEMO_OFFICER_PASSWORD:?Set DEMO_OFFICER_PASSWORD in environment}"
: "${DEMO_ADMIN_PASSWORD:?Set DEMO_ADMIN_PASSWORD in environment}"

ADMIN_TOKEN=$(curl -fsS -X POST "${KEYCLOAK_URL}/realms/master/protocol/openid-connect/token" \
  -d "client_id=admin-cli" \
  -d "grant_type=password" \
  -d "username=${KEYCLOAK_ADMIN}" \
  -d "password=${KEYCLOAK_ADMIN_PASSWORD}" | python3 -c "import json,sys; print(json.load(sys.stdin)['access_token'])")

set_user_password() {
  local username="$1"
  local password="$2"
  local user_id
  user_id=$(curl -fsS -H "Authorization: Bearer ${ADMIN_TOKEN}" \
    "${KEYCLOAK_URL}/admin/realms/${KEYCLOAK_REALM}/users?username=${username}&exact=true" \
    | python3 -c "import json,sys; u=json.load(sys.stdin); print(u[0]['id'])")
  curl -fsS -X PUT -H "Authorization: Bearer ${ADMIN_TOKEN}" -H "Content-Type: application/json" \
    "${KEYCLOAK_URL}/admin/realms/${KEYCLOAK_REALM}/users/${user_id}/reset-password" \
    -d "{\"type\":\"password\",\"temporary\":false,\"value\":\"${password}\"}"
}

set_user_password "demo-customer" "${DEMO_CUSTOMER_PASSWORD}"
set_user_password "demo-officer" "${DEMO_OFFICER_PASSWORD}"
set_user_password "demo-admin" "${DEMO_ADMIN_PASSWORD}"
echo "Keycloak demo user passwords configured via environment variables."
