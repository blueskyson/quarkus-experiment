# quarkus-experiment

A Spring Boot session-auth demo (username/password login backed by a server-side
session, SQLite for user data). See [HELP.md](HELP.md) for the generated Spring
Initializr reference links.

## Sessions (Spring Session + Redis)

Sessions are stored in Redis instead of the embedded servlet container's memory
(`spring-boot-starter-session-data-redis` in [pom.xml](pom.xml)), so they survive
an app restart and would work across multiple app instances. No Java code needed
this — `spring.session.store-type=redis` in
[application.properties](src/main/resources/application.properties) is enough;
the existing `HttpSessionSecurityContextRepository` in
[SecurityConfig.java](src/main/java/com/example/demo/SecurityConfig.java) keeps
working unchanged since it just reads/writes whatever `HttpSession` is active.

Start Redis locally before running the app:

```bash
docker run -d --name redis -p 6379:6379 redis
```

The app connects to `localhost:6379` by default (see
`spring.data.redis.host`/`spring.data.redis.port` in application.properties).

To inspect stored sessions:

```bash
# list session keys — one per active session, created on first request that
# touches the session (e.g. GET /api/csrf, or logging in via /app.html)
docker exec -it redis redis-cli keys 'spring:session:*'

# dump one session's fields (SPRING_SECURITY_CONTEXT, creationTime,
# lastAccessedTime, maxInactiveInterval, ...) — values look like binary
# garbage since the default serializer is JDK serialization, not JSON
docker exec -it redis redis-cli hgetall spring:session:sessions:<id>
```

The key disappears after `POST /api/logout` or once `maxInactiveInterval`
elapses — rerun the `keys` command to confirm.

To stop and remove the container:

```bash
docker rm -f redis
```

## Istio Load-Balancing Experiment (kind + Helm)

Goal: run 2 replicas of the app (512Mi memory limit each) behind Istio in a
local `kind` cluster, and confirm Istio's sidecar proxy actually spreads
traffic across both pods — using nothing but the app's own access log (no
OpenTelemetry or any other tracing/metrics package). It also doubles as a
concrete demonstration of *why* the Redis-backed session above matters: a
session created by one pod has to be usable by a request that lands on the
other pod.

Everything below (`kind`, `kubectl`, `helm`, `istioctl`) was installed fresh
for this experiment — none of it was preinstalled.

### 1. Tooling

```bash
# kubectl
curl -fsSL -o kubectl "https://dl.k8s.io/release/$(curl -fsSL https://dl.k8s.io/release/stable.txt)/bin/linux/amd64/kubectl"
chmod +x kubectl && mv kubectl ~/.local/bin/

# kind
curl -fsSL -o kind "https://kind.sigs.k8s.io/dl/v0.30.0/kind-linux-amd64"
chmod +x kind && mv kind ~/.local/bin/

# helm
curl -fsSL -o get_helm.sh https://raw.githubusercontent.com/helm/helm/main/scripts/get-helm-3
HELM_INSTALL_DIR=~/.local/bin USE_SUDO=false bash get_helm.sh

# istioctl (adjust version as needed)
curl -fsSL "https://github.com/istio/istio/releases/download/1.31.0/istioctl-1.31.0-linux-amd64.tar.gz" | tar xz
mv istioctl ~/.local/bin/
```

### 2. Cluster + Istio

```bash
kind create cluster --config k8s/kind-config.yaml   # single node named "istio-demo"
istioctl install --set profile=demo -y --context kind-istio-demo

kubectl create namespace session-demo
kubectl label namespace session-demo istio-injection=enabled
```

The `istio-injection=enabled` label is what makes every pod created in that
namespace automatically get an `istio-proxy` sidecar (visible as `2/2`
containers per pod) — that sidecar is the Envoy proxy that actually does the
load balancing described below, with zero app-side code for it.

### 3. Build and load the app image

```bash
docker build -t quarkus-experiment-app:istio-demo .
kind load docker-image quarkus-experiment-app:istio-demo --name istio-demo
```

`kind load docker-image` pushes the locally-built image straight into the
kind node's containerd, so no registry is needed.

### 4. Deploy via Helm

The chart is at [k8s/helm/session-demo](k8s/helm/session-demo):

- `templates/deployment.yaml` — the app, `replicaCount: 2`, each pod capped
  at `resources.limits.memory: 512Mi` (see
  [values.yaml](k8s/helm/session-demo/values.yaml))
- `templates/service.yaml` — plain ClusterIP `Service` in front of both pods
- `templates/redis.yaml` — Redis for sessions (single replica, no
  persistence — this experiment doesn't need it)
- `templates/istio.yaml` — an Istio `Gateway` (binds the shared
  `istio-ingressgateway`) + `VirtualService` (routes host
  `session-demo.local` to the app `Service`) — this is what gets traffic
  *into* the mesh from outside

```bash
helm install session-demo k8s/helm/session-demo -n session-demo
kubectl wait --for=condition=ready pod -l app=session-demo -n session-demo --timeout=180s
```

Confirm both pods actually got the 512Mi limit and the sidecar:

```bash
kubectl get pods -n session-demo -o wide
# app-xxxxx-xxxxx   2/2   Running   ...
# app-xxxxx-yyyyy   2/2   Running   ...
# redis-xxxxx-xxxxx 2/2   Running   ...

kubectl get pod -n session-demo -l app=session-demo \
  -o jsonpath='{range .items[*]}{.metadata.name}{" "}{.spec.containers[0].resources.limits.memory}{"\n"}{end}'
# app-578c9cc495-tb868 512Mi
# app-578c9cc495-wbmvs 512Mi
```

### 5. Verifying the traffic split — no OpenTelemetry, just the access log

Two things make this possible with zero extra dependencies:

1. **Tomcat's built-in access log**, redirected to stdout (so `kubectl logs`
   can read it) and tagged with the pod name via the `HOSTNAME` env var the
   kubelet already sets on every pod — see
   `server.tomcat.accesslog.*` in
   [application.properties](src/main/resources/application.properties).
   This is a servlet-container feature already bundled with
   `spring-boot-starter-webmvc`, not a new package.
2. **`kubectl logs <pod>`** to read each pod's own copy of that log
   directly — no aggregation layer needed since there are only 2 pods.

Port-forward to Istio's ingress gateway (this is the entry point of the
mesh — going through it, rather than straight to the `Service`, is what
makes Envoy/Istio the one doing the load balancing instead of plain
kube-proxy):

```bash
kubectl port-forward -n istio-system svc/istio-ingressgateway 8081:80 &
```

Fire a batch of requests with a `Host` header matching the `VirtualService`
and a distinguishing query string (so the count isn't polluted by the
readiness/liveness probes, which also hit `/hello` on a timer):

```bash
for i in $(seq 1 200); do
  curl -s -o /dev/null -H "Host: session-demo.local" "http://localhost:8081/hello?lbtest=1"
done

kubectl logs -n session-demo <pod-1> -c app | grep -c "GET /hello?lbtest=1"
kubectl logs -n session-demo <pod-2> -c app | grep -c "GET /hello?lbtest=1"
```

**Actual results from this run:**

| Requests sent | Pod A | Pod B |
|---:|---:|---:|
| 100 | 55 | 45 |
| 200 | 98 | 102 |

Both add up exactly to the request count, and land close to a 50/50 split —
confirming Istio's Envoy sidecar is spreading requests across both pod
endpoints of the `app` Service, not pinning to one.

### 6. Bonus: proving the Redis session actually matters here

Login through the gateway, then make several authenticated calls and check
*which* pod answered each one:

```bash
CSRF=$(curl -s -c cookies.txt -H "Host: session-demo.local" http://localhost:8081/api/csrf)
TOKEN=$(python3 -c "import json,sys;print(json.load(sys.stdin)['token'])" <<< "$CSRF")
curl -s -b cookies.txt -c cookies.txt -H "Host: session-demo.local" -X POST \
  http://localhost:8081/api/login -H "Content-Type: application/json" \
  -H "X-CSRF-TOKEN: $TOKEN" -d '{"username":"admin","password":"admin"}'

for i in $(seq 1 10); do
  curl -s -b cookies.txt -H "Host: session-demo.local" -o /dev/null -w "%{http_code} " \
    http://localhost:8081/api/me
done
```

**Actual result:** `POST /api/login` landed on pod `wbmvs`. The 10 follow-up
`GET /api/me` calls got load-balanced across *both* pods (7 to `tb868`, 3 to
`wbmvs` — visible in each pod's access log) — and **every single one
returned 200**. If sessions were still stored in-memory (the servlet
container default, pre-Redis), any of those 7 calls that landed on `tb868`
would have come back `401`, since that pod never saw the login. This is the
concrete reason the Redis session change from the top of this README is a
prerequisite for running more than one replica behind a load balancer at all.

### Cleanup

```bash
helm uninstall session-demo -n session-demo
kind delete cluster --name istio-demo
```
