# SecureBank — Deployment (Docker, Kubernetes, Helm)

This directory holds everything needed to containerize and deploy the platform.

```
infra/
├── k8s/                 # raw manifests (reference/teaching — Helm is the real path)
└── helm/securebank/     # umbrella Helm chart (per-service subcharts + bundled local datastores)
```

Container images are defined by a `Dockerfile` in each `services/*` directory and in `frontend/`.

## Prerequisites

- Docker
- [`kind`](https://kind.sigs.k8s.io/) (or minikube), `kubectl`, `helm` (v3.8+ / v4)
- `brew install kind helm` on macOS

## Quick start (local kind cluster)

From the repo root:

```bash
make k8s-local
```

That target: builds all six images → creates the `securebank` kind cluster (if absent) → loads the
images into it → `helm upgrade --install` with `values-local.yaml` → waits for readiness.

### Use the app in your browser

```bash
make k8s-forward     # port-forwards gateway:8080, auth:9000, frontend:5173 (Ctrl-C to stop)
```

Then open **http://localhost:5173** and either register a new account or sign in with a seeded one:

| Account | Password |
|---------|----------|
| `demo@securebank.local` | `demo-password-123` |
| `admin@securebank.local` | `admin-password-123` |

Then **Add funds** (deposit) to fund your wallet and **Transfer** to another user. Sign out clears the
session (RP-initiated logout) so the next sign-in prompts for credentials.

> The three ports are fixed: the SPA bundle and the seeded OAuth client expect the gateway at
> `:8080`, auth as the OIDC authority at `:9000`, and the frontend at `:5173` (redirect `/callback`).
> `values-local` sets `AUTH_ISSUER=http://localhost:9000` so the browser's token validation passes;
> resource servers still validate by JWKS signature, so in-cluster auth is unaffected. Visiting
> `http://localhost:9000` directly shows a Spring "Whitelabel" page — that's expected; it's the
> OAuth/OIDC API server, not a web page. The app is `http://localhost:5173`.

Tear down:

```bash
make k8s-down        # delete the kind cluster
```

## What gets deployed

| Component | Chart | Notes |
|-----------|-------|-------|
| auth / gateway / wallet / transaction | Java subcharts | liveness `/actuator/health/liveness`, readiness `/actuator/health/readiness` |
| notification | Node subchart | probes on `/health` |
| frontend | nginx subchart | probes on `/healthz` |
| mongodb / kafka / redis | `infra` subchart | single-instance, **ephemeral** (emptyDir) — local only |

The umbrella shares one set of templates (`templates/_app.tpl`: deployment/service/configmap/hpa) that
every service subchart includes, so config lives in each subchart's `values.yaml`.

## Local vs production

| | `values-local.yaml` | `values-prod.yaml` (placeholder) |
|--|--|--|
| Datastores | bundled `infra` subchart | `infra.enabled=false`; Bitnami/managed |
| Gateway | NodePort `30080` | LoadBalancer + Ingress |
| Replicas / HPA | 1 / off | 3 / on (needs metrics-server) |
| Secrets | dev values in ConfigMap | `secret.enabled=true` + `existingSecret` |

**Switching to Bitnami datastores for prod:** uncomment the `mongodb`/`kafka` dependencies in
`helm/securebank/Chart.yaml`, run `helm dependency update infra/helm/securebank`, then deploy with
`-f values-prod.yaml`. (Bitnami's free catalog availability changed in 2025 — pin chart versions and
use a registry mirror as needed.)

## Runbook

```bash
NS=securebank
REL=securebank

# Install / upgrade (idempotent)
helm upgrade --install $REL infra/helm/securebank -f infra/helm/securebank/values-local.yaml \
  -n $NS --create-namespace --wait --timeout 12m

# Inspect
helm -n $NS status $REL
helm -n $NS history $REL
kubectl -n $NS get pods,svc,hpa

# Roll back to the previous revision (or REVISION number)
helm -n $NS rollback $REL
helm -n $NS rollback $REL 3

# Logs
kubectl -n $NS logs deploy/auth-service -f
kubectl -n $NS logs -l app.kubernetes.io/name=wallet-service --tail=200

# Port-forward a service
kubectl -n $NS port-forward svc/gateway-service 8080:8080
kubectl -n $NS port-forward svc/auth-service 9000:9000

# Uninstall
helm -n $NS uninstall $REL
```

## Raw manifests (`k8s/`)

Illustrative manifests showing each primitive (Deployment, Service, ConfigMap, Secret, HPA,
NetworkPolicy for `auth-service`; Deployment, Service, Ingress for the gateway). Apply with
`kubectl apply -f infra/k8s/` if you want to drive them directly — but Helm is the supported path.

## Caveats (local kind)

- **NetworkPolicy** is *not enforced* by kind's default CNI (kindnet) — needs Calico/Cilium.
- **HPA** needs metrics-server (not installed by default on kind); HPAs are off in `values-local`.
- **Storage is ephemeral** (emptyDir) in the `infra` subchart — data is lost on pod restart.
- The Java images build with Maven inside Docker (multi-stage, layered jars); the first build pulls
  dependencies and is slow.
