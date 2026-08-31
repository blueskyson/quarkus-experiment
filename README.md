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

## Redis Cluster (production-like)

For testing against something closer to a real deployment (e.g. a company Redis
Cluster shaped like 1 master + 2 replicas per shard), there's a 9-node cluster
(3 shards × (1 master + 2 replicas) = 3 masters + 6 replicas) in
[docker/redis-cluster](docker/redis-cluster):

```bash
docker compose -f docker/redis-cluster/docker-compose.yml up -d
```

This starts 9 Redis containers (`network_mode: host`, ports 7000–7008 — a
local-dev convenience so cluster redirects resolve to `127.0.0.1` and are
reachable both between nodes and from an app running directly on the host; a
real multi-host deployment would use real advertised addresses instead) and a
one-shot `cluster-init` container that runs
[create-cluster.sh](docker/redis-cluster/create-cluster.sh) once all 9 are
healthy, forming 3 masters with 2 replicas each. Check its output to confirm:

```bash
docker logs redis-cluster-cluster-init-1
```

Run the app against the cluster with the `redis-cluster` profile
([application-redis-cluster.properties](src/main/resources/application-redis-cluster.properties)),
which sets `spring.data.redis.cluster.nodes` (overriding the standalone
`host`/`port` from application.properties) and switches to the non-indexed
session repository — see the note below:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=redis-cluster
```

**Why `spring.session.redis.repository-type=default`:** the default indexed
repository (`RedisIndexedSessionRepository`) subscribes to Redis keyspace
notifications for session-expiry cleanup, but in Cluster mode a client only
subscribes to one random node — expiry events on the other shards get missed.
The non-indexed repository doesn't depend on pub/sub, so it's the safe choice
here. (This app doesn't use indexed-only features like
`FindByIndexNameSessionRepository`, so nothing is lost.)

To confirm sessions are actually sharded across masters (not just landing on
one node), hit `/api/csrf` a few times from different cookie jars, then check
each master:

```bash
for p in 7000 7001 7002; do
  echo "-- master :$p --"
  docker exec redis-cluster-redis-node-0-1 redis-cli -p $p keys '*'
done
```

Different session IDs hash to different masters, so you should see keys
spread across all three, and copies show up on the corresponding replicas too
(e.g. `redis-cli -p 7003 keys '*'` for a replica of the `:7002` shard).

To tear down and wipe all data:

```bash
docker compose -f docker/redis-cluster/docker-compose.yml down -v
```
