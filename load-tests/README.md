# OurNight Boundary Load Tests

Festival MVP boundary tests for one-store and multi-store POS traffic.

## What This Covers

- Test A: POS SSE kept open while customer menu/cart/order/payment traffic runs.
- Test B: burst order commit across tables.
- Test C: same-table simultaneous cart commit.
- Test E: SSE reconnect storm.
- Multi-store: same per-store traffic across multiple stores.

Currently blocked by application code:

- `call request` traffic: customer/host/hall call endpoints are commented out.
- Test D and F need deterministic fault-injection hooks. Do not treat plain load traffic as proof for these consistency cases.

## Local Run

Start local Postgres/Redis and the backend with the `local` profile.

```bash
docker compose up -d
SPRING_PROFILES_ACTIVE=local ./gradlew bootRun
```

Run a short smoke test first:

```bash
STEP_SECONDS=20 CUSTOMER_STEPS=10,20 SCENARIO=a node load-tests/ournight-boundary-load.mjs
```

Artifacts are written under `load-tests/results/<RUN_ID>/`:

- `result.json`: full raw result, scenario metrics, environment, and actuator samples.
- `metrics.csv`: sampled JVM/Hikari/HTTP/process/Postgres/Redis metrics.
- `summary.md`: pass/fail gate, first likely boundary, and compact scenario table.

Progress is printed every `PROGRESS_INTERVAL_MS` while each phase runs:

```text
[progress] running testA customers=200 120/600s 20% req=18322 rps=152.7 p95=411ms p99=1203ms 5xx=0 sse=827/0 errors=3
```

Run the single-store boundary pass:

```bash
STEP_SECONDS=600 CUSTOMER_STEPS=50,100,200,300,500 SCENARIO=all node load-tests/ournight-boundary-load.mjs
```

Run multi-store isolation:

```bash
STORE_COUNT=5 CUSTOMERS_PER_STORE=250 STEP_SECONDS=600 SCENARIO=multi node load-tests/ournight-boundary-load.mjs
STORE_COUNT=10 CUSTOMERS_PER_STORE=250 STEP_SECONDS=600 SCENARIO=multi node load-tests/ournight-boundary-load.mjs
STORE_COUNT=20 CUSTOMERS_PER_STORE=250 STEP_SECONDS=600 SCENARIO=multi node load-tests/ournight-boundary-load.mjs
```

Run the full automated suite:

```bash
SUITE_ID=festival-mvp-001 STEP_SECONDS=600 node load-tests/run-boundary-suite.mjs
```

Useful suite knobs:

- `MULTI_STORE_COUNTS=3,5,10,20`
- `MULTI_CUSTOMERS_PER_STORE=250`
- `TABLES_PER_STORE=30`
- `ACTIVE_CUSTOMERS_PER_STORE=120`
- `POS_CONNECTIONS_PER_STORE=4`
- `CUSTOMER_STEPS=50,100,200,300,500`
- `CONTINUE_ON_FAILURE=true`
- `METRIC_INTERVAL_MS=5000`
- `PROGRESS_INTERVAL_MS=5000`

## Cloud Boundary Run

Run the backend with the dedicated `loadtest` profile, not the normal production
profile. This profile enables only the fixture API, mock load-test auth, and
Actuator health/metrics needed by the runner.

```bash
SPRING_PROFILES_ACTIVE=loadtest \
DB_URL=jdbc:postgresql://<rds-endpoint>:5432/ournight \
DB_USERNAME=<user> \
DB_PASSWORD=<password> \
REDIS_HOST=<elasticache-endpoint> \
REDIS_PORT=6379 \
DB_POOL_MAX=30 \
java -jar app.jar
```

From a separate load-generator machine, first run a small cloud smoke test:

```bash
BASE_URL=https://api.ournight.co.kr \
POSTGRES_COLLECTOR=off \
REDIS_COLLECTOR=off \
STORE_COUNT=1 \
TABLES_PER_STORE=30 \
CUSTOMERS_PER_STORE=120 \
ACTIVE_CUSTOMERS_PER_STORE=40 \
POS_CONNECTIONS_PER_STORE=4 \
STEP_SECONDS=60 \
SCENARIO=multi \
node load-tests/ournight-boundary-load.mjs
```

Then walk up to the festival target instead of jumping straight to 50 stores:

```bash
BASE_URL=https://api.ournight.co.kr \
POSTGRES_COLLECTOR=off \
REDIS_COLLECTOR=off \
INCLUDE_SINGLE_STORE_RUNS=false \
MULTI_STORE_COUNTS=5,10,20,30,50 \
TABLES_PER_STORE=30 \
MULTI_CUSTOMERS_PER_STORE=120 \
ACTIVE_CUSTOMERS_PER_STORE=120 \
POS_CONNECTIONS_PER_STORE=4 \
MULTI_STEP_SECONDS=600 \
node load-tests/run-boundary-suite.mjs
```

For the festival sizing question, treat the target as:

- 50 stores.
- 30 tables per store unless the real floor plan differs.
- 4 active customers per table, so `120` active customers per store.
- 3-4 POS devices per store; use `POS_CONNECTIONS_PER_STORE=4`, then repeat at `5` for headroom.

Do not use a pass here as proof of production capacity unless CloudWatch/RDS and
ElastiCache metrics are also clean. At minimum, confirm app CPU, RDS CPU,
database connections, slow queries, Redis CPU/latency, and ALB target errors.

## External Metrics

The runner collects app metrics from Spring Actuator and infrastructure metrics from Docker containers by default:

- Postgres: `docker exec postgres psql -U postgres -d ournight_local`
- Redis: `docker exec redis redis-cli`

Override these when needed:

```bash
POSTGRES_CONTAINER=my-postgres REDIS_CONTAINER=my-redis node load-tests/ournight-boundary-load.mjs
```

or disable them:

```bash
POSTGRES_COLLECTOR=off REDIS_COLLECTOR=off node load-tests/ournight-boundary-load.mjs
```

Collected Postgres signals:

- `pg_stat_activity`: total/active/waiting connections, longest active query age.
- `pg_locks`: ungranted lock count.
- `pg_stat_statements`: top slow queries, only when the extension is installed.

Collected Redis signals:

- `INFO stats`: ops/sec, errors, rejected connections, hit/miss, expired/evicted keys.
- `LATENCY LATEST`: latest latency events when Redis latency monitoring is enabled.

## Result Interpretation

Use the JSON output to find the first step where:

- API `p95Ms > 1000` or `p99Ms > 3000`.
- `5xx` is non-zero or above 0.1%.
- SSE `errors` increases.
- SSE `delayP95Ms > 2000`.
- Test C returns more than one successful same-table commit.

Also watch external metrics while the script runs:

- Hikari pool wait/active connections.
- Redis latency and rejected/slow commands.
- JVM heap, GC pauses, and CPU.
- Postgres locks and slow queries, especially queries missing `storeId` indexes.
