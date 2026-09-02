# Distributed Tracing (OpenTelemetry → Collector → Tempo) & JFR Profiling

This extends the base [README.md](README.md) (Actuator/Micrometer/Prometheus/
Grafana/cAdvisor) with two more ways to find performance bottlenecks:

1. **Request-level tracing** — see where time goes *across* a single HTTP
   request (controller → service → repository → SQL), via OpenTelemetry →
   OTel Collector → Grafana Tempo.
2. **Method-level CPU profiling** — see where time goes *inside* a specific
   slow method, down to the exact line/leaf call, via JFR (Java Flight
   Recorder) + JDK Mission Control.

Both were built and verified end-to-end against this app; the example
traces/samples below are real captured output, not illustrations.

## Architecture

```
        (OTel Java agent, auto-instrumentation + @WithSpan)
app ──OTLP/gRPC:4317──▶ otel-collector ──OTLP/gRPC:4317──▶ tempo ◀── Grafana (Explore)
                          (batches, debug-logs)              (stores + serves traces)
```

The app also keeps writing metrics straight to Prometheus (unchanged from
the base README) — traces and metrics are two separate exporters so nothing
is duplicated.

## Part 1 — Distributed tracing

### What's instrumented

- The [OpenTelemetry Java agent](https://github.com/open-telemetry/opentelemetry-java-instrumentation)
  (`otel-javaagent.jar`, downloaded into the image in [Dockerfile](Dockerfile))
  is attached via `-javaagent:...` (see `JAVA_TOOL_OPTIONS` on the `app`
  service in [docker-compose.yml](docker-compose.yml)). It auto-instruments
  Spring MVC (one span per HTTP request), Spring Data repositories,
  Hibernate, and JDBC — **zero code changes** needed for those layers.
- For a named "service layer" span, [`AppUserDetailsService.loadUserByUsername`](src/main/java/com/example/demo/AppUserDetailsService.java)
  is annotated `@WithSpan("UserService.loadUserByUsername")` (from
  `opentelemetry-instrumentation-annotations`, see [pom.xml](pom.xml)). The
  agent recognizes `@WithSpan` and wraps the method call in a span — this is
  the pattern to follow for any of your own methods you want to see broken
  out in a trace.
- Traces are exported as OTLP/gRPC to `otel-collector:4317`
  ([config](otel-collector/otel-collector-config.yaml)), which batches them
  and forwards to `tempo:4317` ([config](tempo/tempo.yaml)). The collector
  also logs every span to its own stdout (`debug` exporter) — handy for
  troubleshooting: `docker compose logs otel-collector`.
- Grafana has Tempo pre-wired as a data source (see
  [grafana/provisioning/datasources/datasource.yml](grafana/provisioning/datasources/datasource.yml)).

### Running it

```bash
docker compose up --build
```

(Boot is slower than before — the OTel agent adds ~10s of class-instrumentation
work at startup, and the `app` memory limit was bumped from 768M to 1024M in
`docker-compose.yml` to give the agent + JFR headroom.)

### Producing a trace

`POST /api/login` requires a CSRF token first, same as the real login flow:

```bash
CSRF=$(curl -s -c cookies.txt http://localhost:8080/api/csrf)
TOKEN=$(echo "$CSRF" | python3 -c "import json,sys;print(json.load(sys.stdin)['token'])")
curl -s -b cookies.txt -X POST http://localhost:8080/api/login \
  -H "Content-Type: application/json" -H "X-CSRF-TOKEN: $TOKEN" \
  -d '{"username":"admin","password":"admin"}'
```

### Viewing it in Grafana

1. Open **http://localhost:3000** (`admin`/`admin`).
2. Go to **Explore**, pick the **Tempo** data source.
3. Use the **Search** tab, set **Service Name** = `demo`, run the query —
   you'll see a list of recent traces (`POST /api/login`, `GET /api/csrf`,
   `GET /actuator/prometheus`, ...).
4. Click a `POST /api/login` trace to open the waterfall view.

### What an actual captured trace looks like

This is real output from a `POST /api/login` call against this app (durations
rounded from the raw span timestamps):

```
POST /api/login                              289ms   (Controller — auto-instrumented)
  └── UserService.loadUserByUsername          27ms   (@WithSpan)
       └── UserRepository.findByUsername      25ms   (Spring Data — auto-instrumented)
            └── SELECT com.example.demo.AppUser  24ms   (Hibernate — auto-instrumented)
                 ├── SELECT app.db             <1ms   (JDBC connection — auto-instrumented)
                 └── SELECT app.db.users       <1ms   (JDBC statement, auto-instrumented)
                     db.statement: select au1_0.id,au1_0.password,au1_0.role,
                                   au1_0.username from users au1_0
                                   where au1_0.username=?
```

All six spans share one trace ID — Grafana renders exactly this as a nested
waterfall, which is the "why is `POST /orders` slow" view you're after: you
can see at a glance that in this request, essentially all the time is inside
`UserService.loadUserByUsername` down to the JPA/SQL layer, not in the
controller itself.

To break down your own endpoints the same way, add `@WithSpan("Layer.method")`
to whichever of your own methods you want called out — repositories,
Hibernate, and JDBC are already covered automatically.

## Part 2 — JFR (method-level CPU profiling)

Distributed tracing tells you *which layer* is slow; JFR tells you *which
line* is slow inside that layer. For this, the app image switched from a JRE
base to `eclipse-temurin:21-jdk` (see [Dockerfile](Dockerfile)) so `jcmd`/`jfr`
are available inside the container.

### Always-on recording

`JAVA_TOOL_OPTIONS` in [docker-compose.yml](docker-compose.yml) starts a
continuous rolling recording on boot:

```
-XX:StartFlightRecording=filename=/recordings/continuous.jfr,dumponexit=true,maxsize=250MB,settings=profile
```

`/recordings` is bind-mounted to `./recordings` on the host, so the file is
directly reachable without `docker cp`.

### A demo hot path to profile

[`src/main/java/com/example/demo/jfrdemo/`](src/main/java/com/example/demo/jfrdemo/)
contains a small, deliberately inefficient call chain purely as a profiling
target (not real business logic):

```
JfrDemoController.slow()      GET /jfr-demo/slow (public, no auth)
  └── OrderService.calculatePrice()
       └── RuleEngine.evaluate()
            └── ExpressionParser.parse()     naive tokenizer: repeatedly calls
                                              String.substring() to chop the
                                              first character off a 60,000-char
                                              string — quadratic on purpose
```

```bash
curl http://localhost:8080/jfr-demo/slow
# {"elapsedMs":1550}   -- ~1.2-1.8s per call, real numbers from testing
```

(These methods are also `@WithSpan`-annotated, so the same call chain shows
up as a trace in Tempo/Grafana too, using the tracing setup from Part 1.)

### Capturing an on-demand recording

```bash
docker exec app jcmd 1 JFR.start name=demo settings=profile filename=/recordings/demo.jfr

# generate load while it's recording
for i in 1 2 3; do curl -s http://localhost:8080/jfr-demo/slow; done

docker exec app jcmd 1 JFR.stop name=demo
# -> Stopped recording "demo", written to /recordings/demo.jfr
```

(`jcmd`'s own short-lived JVM inherits `JAVA_TOOL_OPTIONS` too, so you'll see
the OTel agent print a one-line "JDK tool detected, agent will not be
started" notice and a stray `jfr,startup` log for *that* process — harmless,
the target app process (PID 1) is unaffected.)

### Viewing the call tree / flame graph

Open `recordings/demo.jfr` in **[JDK Mission Control](https://adoptium.net/jmc/)**
(free desktop app) → **Java Application → Method Profiling** tab → **Call
Tree** (or **Flame Graph**) view. That's the exact nested-with-self-time view
from the example:

```
OrderService.calculatePrice()
    └── RuleEngine.evaluate()
         └── ExpressionParser.parse()
              └── String.substring()
```

### No-GUI alternative: quick terminal check

The JDK's own `jfr` CLI (also available inside the container) can print and
summarize a recording without any desktop app — this is real output from the
recording captured above:

```bash
docker exec app jfr summary /recordings/demo.jfr

docker exec app jfr print --events jdk.ExecutionSample /recordings/demo.jfr \
  | grep -E "com.example.demo.jfrdemo|String.substring" | sort | uniq -c | sort -rn
```

```
      6     com.example.demo.jfrdemo.RuleEngine.evaluate(List) line: 15
      5     com.example.demo.jfrdemo.ExpressionParser.parse(String) line: 18
      4     java.lang.String.substring(int) line: 2796
      4     java.lang.String.substring(int, int) line: 2828
      2     com.example.demo.jfrdemo.OrderService.calculatePrice() line: 24
      2     com.example.demo.jfrdemo.JfrDemoController.slow() line: 19
```

Each line is one stack-sample count; the more samples a method/line shows up
in, the more actual CPU time it's responsible for — here, `String.substring`
inside `ExpressionParser.parse` is unambiguously the hot leaf, exactly as
expected from how it's written.

## Notes

- `otel-collector`'s `debug` exporter (verbose span logging to its own
  stdout) is convenient for local dev; drop it from
  [otel-collector-config.yaml](otel-collector/otel-collector-config.yaml)'s
  `exporters` list for a quieter setup once you trust the pipeline.
- Tempo's local-disk storage backend (`tempo/tempo.yaml`) is for local dev
  only — no retention/replication; fine for this use case.
- The always-on JFR recording (`settings=profile`) has modest but nonzero
  overhead — expected/accepted for a demo/dev environment, worth reviewing
  before using the same flags in production.
