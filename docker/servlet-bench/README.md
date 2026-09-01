# Tomcat vs Jetty benchmark

Same app, same code, only the embedded servlet container swapped — comparing
raw efficiency under identical, fixed CPU/memory limits. See
[pom.xml](../../pom.xml) for the `tomcat`/`jetty` Maven profiles and
[Dockerfile](Dockerfile) for the generic jar runner used here.

## Why not Netty / Undertow

- **Netty** isn't a drop-in swap: it doesn't implement the Servlet API at
  all, so using it means rewriting to Spring WebFlux (different security
  config, no `HttpSession`, different CSRF classes, and this app's
  JPA/Hibernate-over-SQLite data layer is inherently blocking with no mature
  R2DBC driver) — a different app, not a benchmark of "the same app."
- **Undertow** was dropped from Spring Boot 4.0+ entirely (`spring-boot-starter-undertow`
  doesn't exist for 4.1.0 — confirmed by a 404 against Maven Central). Spring
  Boot 4 requires Servlet 6.1, which Undertow doesn't yet support. There's an
  unofficial community fork; not used here to keep the comparison to
  Spring's own officially supported containers.

Tomcat and Jetty both implement the same Servlet API, so `spring-boot-starter-webmvc`
works identically either way — this really is just a dependency swap.

## 1. Build both variants

```bash
# from the project root
./mvnw clean package -DskipTests                # tomcat (default profile)
cp target/demo-0.0.1-SNAPSHOT.jar demo-tomcat.jar

./mvnw -P jetty clean package -DskipTests        # jetty profile
cp target/demo-0.0.1-SNAPSHOT.jar demo-jetty.jar
```

Sanity check the swap actually happened before trusting any benchmark number:

```bash
./mvnw dependency:build-classpath -Dmdep.outputFile=/dev/stdout 2>/dev/null | tr ':' '\n' | grep -iE "tomcat|jetty"
./mvnw -P jetty dependency:build-classpath -Dmdep.outputFile=/dev/stdout 2>/dev/null | tr ':' '\n' | grep -iE "tomcat|jetty"
```
The tomcat build should show `tomcat-embed-core`; the jetty build should not
(only `tomcat-embed-el`, an unrelated JSP-EL artifact both pull in).

## 2. Build the images

```bash
docker build --build-arg JAR_FILE=demo-tomcat.jar -f docker/servlet-bench/Dockerfile -t bench-tomcat .
docker build --build-arg JAR_FILE=demo-jetty.jar  -f docker/servlet-bench/Dockerfile -t bench-jetty .
```

## 3. Start Redis (needed for the session-backed `/api/me` endpoint)

```bash
docker run -d --name redis -p 6379:6379 redis
```

## 4. Run one variant at a time, pinned to identical resources

Only one variant runs at a time (same host port, and it avoids the two
containers competing with each other for CPU, which would confound the
comparison). `network_mode: host` so the app reaches Redis on `localhost:6379`
without extra networking setup.

```bash
docker run -d --name bench-tomcat --network host --cpus=1 --memory=512m bench-tomcat
# wait for readiness:
until curl -sf http://localhost:8080/hello > /dev/null; do sleep 1; done
```

## 5. Warm up thoroughly before measuring — this is the part that matters

**The first pass at this got a misleading result.** A 300-request warm-up
followed by one 5000-request measured run of `/hello` gave Jetty ~505 req/s.
Running the *exact same* measured command again immediately after, on the
same still-running container, gave **~1076 req/s** — more than double. That
gap wasn't Jetty being unpredictable, it was JIT tiered compilation still
warming up: the first "measured" run was itself acting as additional
warm-up. The fix was a much larger warm-up (thousands of requests) and
several consecutive measured runs to confirm the number had actually
stopped climbing before trusting it — for the full-stack `/api/me` endpoint
(Security filter chain + a Redis round-trip = more code to JIT-compile) this
took on the order of **tens of thousands of requests** to plateau.

```bash
# /hello — lighter endpoint, converges faster
ab -n 300 -c 10 -q http://localhost:8080/hello > /dev/null    # warm-up
ab -n 5000 -c 50 -q http://localhost:8080/hello > /dev/null   # more warm-up
ab -n 5000 -c 50 http://localhost:8080/hello                  # measured — repeat until stable
ab -n 5000 -c 50 http://localhost:8080/hello
ab -n 5000 -c 50 http://localhost:8080/hello
```

```bash
# /api/me — needs a real session cookie first
CSRF_JSON=$(curl -s -c cookies.txt http://localhost:8080/api/csrf)
TOKEN=$(echo "$CSRF_JSON" | python3 -c "import json,sys; print(json.load(sys.stdin)['token'])")
HEADER=$(echo "$CSRF_JSON" | python3 -c "import json,sys; print(json.load(sys.stdin)['headerName'])")
curl -s -b cookies.txt -c cookies.txt -X POST http://localhost:8080/api/login \
  -H "Content-Type: application/json" -H "$HEADER: $TOKEN" \
  -d '{"username":"admin","password":"admin"}'
SESSION=$(grep -oP '(?<=SESSION\s)\S+' cookies.txt | tail -1)

# heavy warm-up — took ~55-70k total requests to plateau in testing
ab -n 5000  -c 50 -q -C "SESSION=$SESSION" http://localhost:8080/api/me > /dev/null
ab -n 5000  -c 50 -q -C "SESSION=$SESSION" http://localhost:8080/api/me > /dev/null
ab -n 15000 -c 50 -q -C "SESSION=$SESSION" http://localhost:8080/api/me > /dev/null
ab -n 15000 -c 50 -q -C "SESSION=$SESSION" http://localhost:8080/api/me > /dev/null
ab -n 15000 -c 50 -q -C "SESSION=$SESSION" http://localhost:8080/api/me > /dev/null

# measured — repeat until two consecutive runs are close
ab -n 15000 -c 50 -C "SESSION=$SESSION" http://localhost:8080/api/me
ab -n 15000 -c 50 -C "SESSION=$SESSION" http://localhost:8080/api/me
```

Swap containers and repeat identically for the other variant:

```bash
docker rm -f bench-tomcat
docker run -d --name bench-jetty --network host --cpus=1 --memory=512m bench-jetty
until curl -sf http://localhost:8080/hello > /dev/null; do sleep 1; done
# ...same warm-up + measured commands, same request counts, for a fair comparison
```

## 6. Clean up

```bash
docker rm -f bench-tomcat bench-jetty redis 2>/dev/null
docker rmi bench-tomcat bench-jetty 2>/dev/null
rm -f demo-tomcat.jar demo-jetty.jar app.db
```

## Results from one run of this procedure

Both containers: `--cpus=1 --memory=512m`, same jar/code, this repo's sandbox
host (not dedicated hardware — see caveats below).

| Endpoint | Tomcat (converged) | Jetty (converged) | Verdict |
|---|---|---|---|
| `/hello` (no DB/session) | ~1335 req/s avg | ~1311 req/s avg | Tied — within each variant's own run-to-run spread |
| `/api/me` (Security filter chain + Redis session lookup) | ~1390–1480 req/s | ~1205–1240 req/s | Tomcat ~15–20% ahead, held up after matching warm-up volume |
| Cold start (1 CPU) | ~18s | ~19s | No meaningful difference |

The tie on `/hello` vs. the gap on `/api/me` is itself a finding: the
difference only shows up once Spring Security's filter chain and a Redis
round-trip are in the request path, not in raw HTTP-server throughput.

## Caveats

- Ran on a shared/virtualized sandbox machine, not dedicated hardware —
  absolute numbers will differ on real infrastructure, and other tenants on
  a shared box can add noise this procedure doesn't control for.
- Each reported number is 1–2 confirmatory runs after warm-up, not a long
  statistically-averaged campaign. Enough to say "Tomcat has a repeatable
  edge on the full-stack path in this environment," not enough to hang a
  strict SLA number on — re-run this on your actual target infrastructure
  for a number you'd want to make a decision with.
