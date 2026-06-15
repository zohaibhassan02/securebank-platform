#!/usr/bin/env bash
#
# Port-forward the three services the browser needs for the SPA demo, then open http://localhost:5173.
# The ports are fixed: the SPA bundle and the seeded OAuth client expect exactly these
# (gateway :8080 for APIs, auth :9000 as the OIDC authority, frontend :5173 with redirect /callback).
#
# Ctrl-C stops all three.
set -euo pipefail
NS="${NS:-securebank}"

echo "Forwarding ${NS}: gateway :8080, auth :9000, frontend :5173 …"
kubectl -n "$NS" port-forward svc/gateway-service 8080:8080 >/dev/null 2>&1 &
kubectl -n "$NS" port-forward svc/auth-service 9000:9000 >/dev/null 2>&1 &
kubectl -n "$NS" port-forward svc/frontend 5173:80 >/dev/null 2>&1 &
trap 'kill 0' EXIT

cat <<'EOF'

  SecureBank is at  ->  http://localhost:5173

  Sign in with a seeded account:
    demo@securebank.local  / demo-password-123
    admin@securebank.local / admin-password-123
  …or register a new one, then Deposit to fund your wallet and Transfer to another user.

  (Ctrl-C to stop port-forwarding.)
EOF

wait
