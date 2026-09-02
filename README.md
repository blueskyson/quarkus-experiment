# demo

A Spring Boot (4.1) + Spring Security + JPA/SQLite demo application, with an
EFK (Elasticsearch, Fluentd, Kibana) stack for centralized JSON log
aggregation.

## Running the app only

```bash
./mvnw spring-boot:run
```

The app listens on `http://localhost:8080`. Logs are written to the console
in the usual human-readable format, and also to `logs/app.json` in JSON
(logstash) format for log aggregation.

## JSON logging

[`src/main/resources/logback-spring.xml`](src/main/resources/logback-spring.xml)
adds a second appender, `JSON_FILE`, that uses
[`logstash-logback-encoder`](https://github.com/logstash/logstash-logback-encoder)
to write one JSON object per line (level, logger, message, thread, stack
traces, MDC, etc.) to `${LOG_PATH}` (default `logs/app.json`, rolled daily /
at 50MB). The plain console appender is left untouched for local
readability. This is the file Fluentd tails when running under Docker
Compose.

## Running the full EFK stack

```bash
docker compose up --build
```

This starts 4 containers:

| Service         | Purpose                                   | Port                    |
|------------------|-------------------------------------------|--------------------------|
| `app`            | The Spring Boot application                | http://localhost:8080    |
| `elasticsearch`  | Stores/indexes the log documents          | http://localhost:9200    |
| `fluentd`        | Tails `app.json` and ships it to ES       | (internal, 24224)        |
| `kibana`         | UI for searching/visualizing the logs     | http://localhost:5601    |

The app and Fluentd share a Docker volume (`app-logs`) mounted at
`/var/log/app`. The app writes `app.json` there; Fluentd's `in_tail` input
follows the file, parses each line as JSON, and ships records to
Elasticsearch (`fluent-plugin-elasticsearch`) into a daily index named
`app-logs-YYYY.MM.DD`. See [`docker/fluentd/conf/fluent.conf`](docker/fluentd/conf/fluent.conf).

Elasticsearch takes a few seconds to become healthy; `kibana` and `fluentd`
wait on that healthcheck before starting.

To stop everything (and keep the data volumes for next time):

```bash
docker compose down
```

To also wipe the Elasticsearch data / log position files:

```bash
docker compose down -v
```

### Generating some log traffic

```bash
curl http://localhost:8080/hello
```

Every request (and app startup) produces log lines that flow through to
Elasticsearch within a few seconds (Fluentd flushes every 5s).

## Viewing logs in Kibana

1. Open **http://localhost:5601** and wait for Kibana to finish starting
   (first load after `docker compose up` can take a minute).
2. Go to **Stack Management → Data Views** (or **Kibana → Data Views**,
   depending on version) and click **Create data view**.
   - **Name**: `app-logs`
   - **Index pattern**: `app-logs-*`
   - **Timestamp field**: `@timestamp`
   - Click **Save data view to Kibana**.
3. Go to **Analytics → Discover** in the left navigation menu, select the
   `app-logs` data view, and you should see log entries streaming in
   (make sure the time range picker, top-right, covers "now", e.g. **Last
   15 minutes**).
4. Useful fields to inspect/filter on (visible per-document, or add as
   columns via the field list on the left):
   - `message` – the log message
   - `level` – log level (`INFO`, `WARN`, `ERROR`, ...)
   - `logger_name` – the Java logger/class that emitted the line
   - `thread_name` – the thread name
   - `service` – application name (`demo`)
   - `stack_trace` – present on logged exceptions
5. Search using the KQL bar at the top, e.g.:
   - `level: "ERROR"` — only errors
   - `logger_name: "com.example.demo.*"` — logs from your own code
   - `message: "hello"` — free-text search across the message field
6. To inspect the raw indexed documents directly, use **Dev Tools → Console**
   and run:
   ```
   GET app-logs-*/_search
   {
     "size": 10,
     "sort": [{ "@timestamp": "desc" }]
   }
   ```

Optionally, build a **Dashboard** (Analytics → Dashboard) with a **Lens**
visualization (e.g. a bar chart of log count over time, split by `level`)
for an at-a-glance view of error rates.

## Notes

- Elasticsearch security (`xpack.security.enabled`) is disabled in
  [`docker-compose.yml`](docker-compose.yml) for local-dev simplicity —
  do not use this configuration as-is in production.
- If Kibana shows no data, double check the app is actually receiving
  traffic and that the time range in Discover includes "now" — Fluentd/ES
  latency is a few seconds, not the wall clock time.
