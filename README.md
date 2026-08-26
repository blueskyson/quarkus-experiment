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
