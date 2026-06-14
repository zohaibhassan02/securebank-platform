#!/usr/bin/env bash
#
# Registers the SPA OAuth2 client in auth-service VIA THE ADMIN ENDPOINT.
#
# Bootstrapping note: POST /api/v1/admin/clients needs a ROLE_ADMIN *user* token, which only the
# authorization-code flow can mint — and that needs an existing client. So this script relies on the
# local-profile seeder having already created the bootstrap admin user + the SPA client; it then
# obtains an admin token through the real login -> authorize(PKCE) -> token flow and (re)asserts the
# SPA client registration via the admin API. A 409 simply means it is already registered.
#
# Usage: AUTH_BASE=http://localhost:9000 ./scripts/register-spa-client.sh
set -euo pipefail

AUTH="${AUTH_BASE:-http://localhost:9000}"
ADMIN_USER="${ADMIN_USER:-admin@securebank.local}"
ADMIN_PASS="${ADMIN_PASS:-admin-password-123}"
CLIENT_ID="${SPA_CLIENT_ID:-securebank-spa}"
REDIRECT="${SPA_REDIRECT_URI:-http://localhost:5173/callback}"

cookies="$(mktemp)"
trap 'rm -f "$cookies"' EXIT

echo "1) Logging in as ${ADMIN_USER} (form login)…"
curl -sS -c "$cookies" --data-urlencode "username=${ADMIN_USER}" --data-urlencode "password=${ADMIN_PASS}" \
  "${AUTH}/login" -o /dev/null

echo "2) Generating PKCE verifier/challenge…"
verifier="$(openssl rand -base64 60 | tr -d '=+/\n' | cut -c1-64)"
challenge="$(printf '%s' "$verifier" | openssl dgst -binary -sha256 | openssl base64 | tr '+/' '-_' | tr -d '=\n')"

echo "3) Authorizing (client ${CLIENT_ID}) to obtain a code…"
location="$(curl -sS -b "$cookies" -o /dev/null -D - \
  "${AUTH}/oauth2/authorize?response_type=code&client_id=${CLIENT_ID}&scope=openid&redirect_uri=${REDIRECT}&code_challenge=${challenge}&code_challenge_method=S256&state=cli" \
  | tr -d '\r' | awk 'tolower($1)=="location:"{print $2}')"
code="$(printf '%s' "$location" | sed -n 's/.*[?&]code=\([^&]*\).*/\1/p')"
if [ -z "${code}" ]; then
  echo "Failed to obtain an authorization code. Is auth-service running with the 'local' profile (seeder)?" >&2
  echo "Redirect was: ${location}" >&2
  exit 1
fi

echo "4) Exchanging the code for an admin access token…"
token="$(curl -sS \
  --data-urlencode "grant_type=authorization_code" \
  --data-urlencode "client_id=${CLIENT_ID}" \
  --data-urlencode "code=${code}" \
  --data-urlencode "redirect_uri=${REDIRECT}" \
  --data-urlencode "code_verifier=${verifier}" \
  "${AUTH}/oauth2/token" | sed -n 's/.*"access_token":"\([^"]*\)".*/\1/p')"
if [ -z "${token}" ]; then
  echo "Failed to obtain an access token." >&2
  exit 1
fi

echo "5) Registering the SPA client via POST /api/v1/admin/clients…"
http_code="$(curl -sS -o /tmp/spa-client-response.json -w '%{http_code}' \
  -X POST "${AUTH}/api/v1/admin/clients" \
  -H "Authorization: Bearer ${token}" \
  -H 'Content-Type: application/json' \
  -d "{\"clientId\":\"${CLIENT_ID}\",\"publicClient\":true,\"allowedGrantTypes\":[\"authorization_code\",\"refresh_token\"],\"allowedScopes\":[\"openid\",\"profile\"],\"redirectUris\":[\"${REDIRECT}\"]}")"

echo "   -> HTTP ${http_code}"
cat /tmp/spa-client-response.json; echo
case "${http_code}" in
  201) echo "Registered '${CLIENT_ID}' with redirect URI ${REDIRECT}." ;;
  409) echo "'${CLIENT_ID}' already registered (seeder) — redirect URI ${REDIRECT}." ;;
  *)   echo "Unexpected response." >&2; exit 1 ;;
esac
