# demo

A Spring Boot (4.1) + Spring Security + JPA/SQLite demo application, with a
Prometheus + Grafana + cAdvisor stack for monitoring application and
container resource usage.

## Running the app only

```bash
./mvnw spring-boot:run
```

The app listens on `http://localhost:8080`.

## Metrics: Actuator + Micrometer

The app exposes metrics via [Spring Boot Actuator](https://docs.spring.io/spring-boot/reference/actuator/index.html)
and [Micrometer](https://micrometer.io/)'s Prometheus registry
(`micrometer-registry-prometheus`, see [pom.xml](pom.xml)). Two endpoints are
exposed (see `management.endpoints.web.exposure.include` in
[application.properties](src/main/resources/application.properties)):

- `GET /actuator/health` — liveness/readiness status
- `GET /actuator/prometheus` — metrics in Prometheus text-exposition format
  (JVM heap/GC, HTTP request latency & counts, Hikari connection pool,
  Tomcat threads, etc.), tagged with `application=demo`

Both are explicitly allowed through Spring Security in
[SecurityConfig.java](src/main/java/com/example/demo/SecurityConfig.java)
(everything else under `/actuator/**` still requires authentication).

## Running the full monitoring stack

```bash
docker compose up --build
```

This starts 4 containers:

| Service      | Purpose                                                        | Port                   |
|--------------|-----------------------------------------------------------------|-------------------------|
| `app`        | The Spring Boot application (CPU/memory limited, see below)     | http://localhost:8080   |
| `cadvisor`   | Collects per-container CPU/memory/network/disk stats from Docker| http://localhost:8081   |
| `prometheus` | Scrapes `app` and `cadvisor` every 15s and stores the time series| http://localhost:9090   |
| `grafana`    | Dashboards over the Prometheus data (login: `admin` / `admin`)  | http://localhost:3000   |

Prometheus is pre-configured (see
[prometheus/prometheus.yml](prometheus/prometheus.yml)) to scrape:
- `app:8080/actuator/prometheus` — application-level metrics (JVM, HTTP, DB pool)
- `cadvisor:8080/metrics` — container-level metrics (CPU, memory, block I/O, network)

Grafana already has Prometheus wired up as its default data source (see
[grafana/provisioning/datasources/datasource.yml](grafana/provisioning/datasources/datasource.yml)) —
nothing to configure by hand.

To stop everything (keeping the Prometheus/Grafana data volumes for next time):

```bash
docker compose down
```

To also wipe stored metrics/dashboards:

```bash
docker compose down -v
```

## CPU / memory limits on the app container

[`docker-compose.yml`](docker-compose.yml) caps the `app` service with
`deploy.resources.limits`:

```yaml
cpus: "1.0"       # 1 CPU core
memory: 768M
```

`docker compose` (v2, no Swarm needed) turns these into the container's
native cgroup limits — you can confirm this yourself:

```bash
docker inspect app --format 'NanoCpus={{.HostConfig.NanoCpus}} Memory={{.HostConfig.Memory}}'
# NanoCpus=1000000000 Memory=805306368  (1.0 CPU, 768 MiB)
```

Since Java 10+, the JVM auto-detects these cgroup limits and sizes its
default heap accordingly, so no extra `-Xmx` flag is needed. Adjust the
`cpus`/`memory` values to whatever you want to test against — cAdvisor and
Grafana (below) let you watch actual usage against the limit in real time,
and if the app is pushed over its memory limit the container gets OOM-killed
by the kernel (visible as `container_oom_events_total` in Prometheus, and as
`Exited (137)` in `docker compose ps`).

## Viewing metrics in Grafana

1. Open **http://localhost:3000** and log in with `admin` / `admin` (you'll
   be prompted to change the password — you can skip that for local dev).
2. The **Prometheus** data source is already configured. Easiest way to get
   a useful dashboard is to import a community one:
   - Go to **Dashboards → New → Import**.
   - For **JVM / Spring Boot application metrics**, use dashboard ID
     **4701** ("JVM (Micrometer)") — shows heap/non-heap memory, GC pauses,
     thread counts, etc. for the `app` service.
   - For **container resource usage (CPU/memory limits from cAdvisor)**,
     use dashboard ID **14282** or **193** ("Docker container & host
     monitoring w/ Prometheus") — shows CPU/memory usage per container
     against the limits set above.
   - Pick the **Prometheus** data source when prompted, then **Import**.
3. Alternatively, build your own panels under **Dashboards → New → New
   Dashboard → Add visualization**, selecting **Prometheus** as the data
   source and entering a PromQL query, e.g.:
   - `rate(http_server_requests_seconds_count{application="demo"}[1m])` —
     request rate per endpoint/status
   - `jvm_memory_used_bytes{application="demo", area="heap"}` — JVM heap usage
   - `container_memory_usage_bytes{name="app"} / container_spec_memory_limit_bytes{name="app"}` —
     % of the memory limit currently used
   - `rate(container_cpu_usage_seconds_total{name="app"}[1m])` — CPU cores
     actually used (compare against the `cpus: "1.0"` limit)
   - `container_cpu_cfs_throttled_periods_total{name="app"}` — how often the
     container hit the CPU limit and got throttled

You can also query Prometheus directly (no Grafana needed) at
**http://localhost:9090/graph**, or check scrape target health at
**http://localhost:9090/targets**.

### Generating some load to watch

```bash
curl http://localhost:8080/hello
# or, to push CPU usage up and see throttling in Grafana:
for i in $(seq 1 20); do curl -s http://localhost:8080/hello > /dev/null & done; wait
```

## Notes

- Grafana/Prometheus auth is left at defaults (`admin`/`admin`,
  no auth on Prometheus) for local-dev simplicity — don't use this
  configuration as-is in production.
- cAdvisor needs read access to the host's cgroup/Docker state, hence the
  `privileged: true` and host mounts in `docker-compose.yml` — this is
  standard practice for cAdvisor and is scoped to that one container.
