#!/usr/bin/env node

import { randomUUID } from "node:crypto";
import { execFile } from "node:child_process";
import { mkdir, writeFile } from "node:fs/promises";
import { join } from "node:path";
import { setTimeout as sleep } from "node:timers/promises";
import { promisify } from "node:util";

const BASE_URL = env("BASE_URL", "http://localhost:8080");
const RUN_ID = env("RUN_ID", `lt-${Date.now()}`);
const STORE_COUNT = intEnv("STORE_COUNT", 1);
const TABLES_PER_STORE = intEnv("TABLES_PER_STORE", 30);
const CUSTOMERS_PER_STORE = intEnv("CUSTOMERS_PER_STORE", 500);
const ACTIVE_CUSTOMERS_PER_STORE = intEnv("ACTIVE_CUSTOMERS_PER_STORE", Math.min(200, CUSTOMERS_PER_STORE));
const POS_CONNECTIONS_PER_STORE = intEnv("POS_CONNECTIONS_PER_STORE", 5);
const STEP_SECONDS = intEnv("STEP_SECONDS", 600);
const SCENARIO = env("SCENARIO", "all");
const OUTPUT_DIR = env("OUTPUT_DIR", join("load-tests", "results", RUN_ID));
const METRIC_INTERVAL_MS = intEnv("METRIC_INTERVAL_MS", 5000);
const PROGRESS_INTERVAL_MS = intEnv("PROGRESS_INTERVAL_MS", 5000);
const POSTGRES_COLLECTOR = env("POSTGRES_COLLECTOR", "docker");
const POSTGRES_CONTAINER = env("POSTGRES_CONTAINER", "postgres");
const POSTGRES_DB = env("POSTGRES_DB", "ournight_local");
const POSTGRES_USER = env("POSTGRES_USER", "postgres");
const REDIS_COLLECTOR = env("REDIS_COLLECTOR", "docker");
const REDIS_CONTAINER = env("REDIS_CONTAINER", "redis");
const execFileAsync = promisify(execFile);
let progress;

const results = {
  runId: RUN_ID,
  baseUrl: BASE_URL,
  startedAt: new Date().toISOString(),
  environment: {
    scenario: SCENARIO,
    storeCount: STORE_COUNT,
    tablesPerStore: TABLES_PER_STORE,
    customersPerStore: CUSTOMERS_PER_STORE,
    activeCustomersPerStore: ACTIVE_CUSTOMERS_PER_STORE,
    posConnectionsPerStore: POS_CONNECTIONS_PER_STORE,
    stepSeconds: STEP_SECONDS,
    customerSteps: env("CUSTOMER_STEPS", "50,100,200,300,500"),
    burstOrders: env("BURST_ORDERS", "30,60,100"),
    sameTableCommits: env("SAME_TABLE_COMMITS", "5,10,20"),
    metricIntervalMs: METRIC_INTERVAL_MS,
    progressIntervalMs: PROGRESS_INTERVAL_MS,
    postgresCollector: POSTGRES_COLLECTOR,
    postgresContainer: POSTGRES_CONTAINER,
    postgresDb: POSTGRES_DB,
    redisCollector: REDIS_COLLECTOR,
    redisContainer: REDIS_CONTAINER,
  },
  notes: [],
  scenarios: {},
  samples: [],
};

main().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});

async function main() {
  await mkdir(OUTPUT_DIR, { recursive: true });
  const sampler = new ActuatorSampler(BASE_URL, METRIC_INTERVAL_MS);
  progress = new ProgressReporter(PROGRESS_INTERVAL_MS);
  sampler.start();
  progress.start();
  console.log(`[load] creating fixture runId=${RUN_ID}`);
  try {
    const fixture = await postJson("/__load-test/fixtures/festival", {
      runId: RUN_ID,
      storeCount: STORE_COUNT,
      tablesPerStore: TABLES_PER_STORE,
      customersPerStore: CUSTOMERS_PER_STORE,
    });
    results.fixture = summarizeFixture(fixture);
    results.notes.push("call request API is currently commented out in the backend, so call RPS is not exercised.");

    if (SCENARIO === "all" || SCENARIO === "a") {
      results.scenarios.testA = await testA(fixture.stores[0], fixture.hostUserId);
    }
    if (SCENARIO === "all" || SCENARIO === "b") {
      results.scenarios.testB = await testB(fixture.stores[0]);
    }
    if (SCENARIO === "all" || SCENARIO === "c") {
      results.scenarios.testC = await testC(fixture.stores[0]);
    }
    if (SCENARIO === "all" || SCENARIO === "e") {
      results.scenarios.testE = await testE(fixture.stores[0], fixture.hostUserId);
    }
    if (SCENARIO === "all" || SCENARIO === "multi") {
      results.scenarios.multiStore = await multiStore(fixture);
    }
  } finally {
    results.samples = await sampler.stop();
    progress.stop();
  }

  results.finishedAt = new Date().toISOString();
  results.assessment = assessResults(results);
  await writeArtifacts(results);
  console.log(JSON.stringify(results, null, 2));
}

async function testA(store, hostUserId) {
  const steps = parseList(env("CUSTOMER_STEPS", "50,100,200,300,500"));
  const summary = [];
  for (const customers of steps) {
    console.log(`[testA] customers=${customers} sse=${POS_CONNECTIONS_PER_STORE} duration=${STEP_SECONDS}s`);
    const metrics = new Metrics(`testA-${customers}`);
    progress.phase(`testA customers=${customers}`, STEP_SECONDS, metrics);
    const sse = await openSseGroup(store.storeId, hostUserId, POS_CONNECTIONS_PER_STORE, metrics);
    const stop = deadline(STEP_SECONDS);
    const workers = Array.from({ length: customers }, (_, i) =>
      customerLoop(store, i, stop, metrics)
    );
    await Promise.all(workers);
    await closeSseGroup(sse);
    summary.push(metrics.snapshot({ customers, sseConnections: POS_CONNECTIONS_PER_STORE }));
    progress.phaseDone();
    await sleep(1000);
  }
  return summary;
}

async function testB(store) {
  const bursts = parseList(env("BURST_ORDERS", "30,60,100"));
  const summary = [];
  for (const orders of bursts) {
    console.log(`[testB] order burst=${orders}/10s`);
    const metrics = new Metrics(`testB-${orders}`);
    progress.phase(`testB burst=${orders}`, 10, metrics);
    const tasks = Array.from({ length: orders }, async (_, i) => {
      await sleep(Math.floor((i / orders) * 10_000));
      return commitOneCart(store, i, metrics);
    });
    const responses = await Promise.allSettled(tasks);
    summary.push(metrics.snapshot({
      attemptedOrders: orders,
      fulfilled: responses.filter((r) => r.status === "fulfilled").length,
      rejected: responses.filter((r) => r.status === "rejected").length,
    }));
    progress.phaseDone();
  }
  return summary;
}

async function testC(store) {
  const groups = parseList(env("SAME_TABLE_COMMITS", "5,10,20"));
  const summary = [];
  for (const customers of groups) {
    console.log(`[testC] same table simultaneous commits=${customers}`);
    const metrics = new Metrics(`testC-${customers}`);
    progress.phase(`testC sameTable=${customers}`, 30, metrics);
    const tableId = store.tableIds[0];
    const menuId = store.menuIds[0];
    await Promise.all(
      store.customers.slice(0, customers).map((customer) =>
        enterAndAdd(store, tableId, menuId, customer.userId, metrics)
      )
    );
    const snapshot = await timed(metrics, "cart.snapshot", () =>
      getJson(`/api/customer/tables/${tableId}/cart/snapshot`, store.customers[0].userId)
    );
    const seenVersion = snapshot.meta.v;
    const responses = await Promise.allSettled(
      store.customers.slice(0, customers).map((customer) =>
        timed(metrics, "cart.commit.sameTable", () =>
          postJson(
            `/api/customer/tables/${tableId}/cart/commit`,
            { seenVersion, commitId: randomUUID() },
            customer.userId
          )
        )
      )
    );
    summary.push(metrics.snapshot({
      customers,
      successes: responses.filter((r) => r.status === "fulfilled").length,
      conflicts: responses.filter((r) => r.status === "rejected").length,
    }));
    progress.phaseDone();
  }
  return summary;
}

async function testE(store, hostUserId) {
  const activeCustomers = Math.min(ACTIVE_CUSTOMERS_PER_STORE, store.customers.length);
  console.log(`[testE] reconnect storm with ${activeCustomers} customer loops`);
  const metrics = new Metrics("testE-reconnect");
  progress.phase("testE reconnect storm", Math.min(STEP_SECONDS, 120), metrics);
  let sse = await openSseGroup(store.storeId, hostUserId, POS_CONNECTIONS_PER_STORE, metrics);
  const stop = deadline(Math.min(STEP_SECONDS, 120));
  const workers = Array.from({ length: activeCustomers }, (_, i) => customerLoop(store, i, stop, metrics));
  await sleep(5000);
  await closeSseGroup(sse);
  await sleep(1000);
  sse = await openSseGroup(store.storeId, hostUserId, POS_CONNECTIONS_PER_STORE, metrics);
  await Promise.all(workers);
  await closeSseGroup(sse);
  progress.phaseDone();
  return metrics.snapshot({ customers: activeCustomers, reconnects: POS_CONNECTIONS_PER_STORE });
}

async function multiStore(fixture) {
  const metrics = new Metrics("multi-store");
  const activeCustomers = Math.min(ACTIVE_CUSTOMERS_PER_STORE, CUSTOMERS_PER_STORE);
  console.log(
    `[multi] stores=${fixture.stores.length}, activeCustomersPerStore=${activeCustomers}, ` +
    `posConnectionsPerStore=${POS_CONNECTIONS_PER_STORE}`
  );
  progress.phase(`multi stores=${fixture.stores.length}`, Math.min(STEP_SECONDS, 180), metrics);
  const sseGroups = [];
  for (const store of fixture.stores) {
    sseGroups.push(...await openSseGroup(store.storeId, fixture.hostUserId, POS_CONNECTIONS_PER_STORE, metrics));
  }
  const stop = deadline(Math.min(STEP_SECONDS, 180));
  await Promise.all(
    fixture.stores.flatMap((store) =>
      Array.from({ length: Math.min(activeCustomers, store.customers.length) }, (_, i) =>
        customerLoop(store, i, stop, metrics)
      )
    )
  );
  await closeSseGroup(sseGroups);
  progress.phaseDone();
  return metrics.snapshot({
    stores: fixture.stores.length,
    customers: fixture.stores.length * Math.min(activeCustomers, CUSTOMERS_PER_STORE),
    sseConnections: fixture.stores.length * POS_CONNECTIONS_PER_STORE,
  });
}

async function customerLoop(store, customerIndex, stop, metrics) {
  const customer = store.customers[customerIndex % store.customers.length];
  const tableId = store.tableIds[customerIndex % store.tableIds.length];
  const menuId = store.menuIds[customerIndex % store.menuIds.length];
  while (!stop()) {
    const action = Math.random();
    try {
      if (action < 0.45) {
        await timed(metrics, "menu.list", () => getJson(`/api/host/stores/${store.storeId}/menus`, customer.userId));
      } else if (action < 0.75) {
        await enterAndAdd(store, tableId, menuId, customer.userId, metrics);
      } else if (action < 0.92) {
        const order = await commitOneCart(store, customerIndex, metrics);
        if (Math.random() < 0.5) {
          await timed(metrics, "payment.request", () =>
            postJson(`/api/customer/stores/${store.storeId}/orders/${order.orderId}/payment-verification`, {}, customer.userId)
          );
        }
      } else {
        await timed(metrics, "hall.pendingPayments", () => getJson(`/api/pos/${store.storeId}/hall/orders/pending-payments`, customer.userId));
      }
    } catch (error) {
      metrics.error(error);
    }
    await sleep(50 + Math.floor(Math.random() * 250));
  }
}

async function commitOneCart(store, index, metrics) {
  const customer = store.customers[index % store.customers.length];
  const tableId = store.tableIds[index % store.tableIds.length];
  const menuId = store.menuIds[index % store.menuIds.length];
  await enterAndAdd(store, tableId, menuId, customer.userId, metrics);
  const snapshot = await timed(metrics, "cart.snapshot", () =>
    getJson(`/api/customer/tables/${tableId}/cart/snapshot`, customer.userId)
  );
  return timed(metrics, "cart.commit", () =>
    postJson(
      `/api/customer/tables/${tableId}/cart/commit`,
      { seenVersion: snapshot.meta.v, commitId: randomUUID() },
      customer.userId
    )
  );
}

async function enterAndAdd(store, tableId, menuId, userId, metrics) {
  await timed(metrics, "table.enter", () => getJson(`/api/customer/tables/${tableId}`, userId));
  await timed(metrics, "cart.delta", () =>
    postJson(`/api/customer/tables/${tableId}/cart/items/delta`, { menuId, delta: 1 }, userId)
  );
}

async function openSseGroup(storeId, hostUserId, count, metrics) {
  const group = [];
  for (let i = 0; i < count; i += 1) {
    const ticket = await timed(metrics, "sse.ticket", () =>
      getJson(`/api/pos/${storeId}/notifications/ticket`, hostUserId)
    );
    const controller = new AbortController();
    const connectionId = `${RUN_ID}-${storeId}-${i}-${randomUUID()}`;
    const promise = readSse(
      `/api/pos/${storeId}/notifications/subscribe?ticket=${ticket.ticket}&connectionId=${connectionId}`,
      controller,
      metrics
    );
    group.push({ controller, promise });
  }
  await sleep(250);
  return group;
}

async function closeSseGroup(group) {
  for (const conn of group) conn.controller.abort();
  await Promise.allSettled(group.map((conn) => conn.promise));
}

async function readSse(path, controller, metrics) {
  try {
    const res = await fetch(`${BASE_URL}${path}`, { signal: controller.signal });
    if (!res.ok) throw new HttpError("sse.subscribe", res.status, await res.text());
    const reader = res.body.getReader();
    const decoder = new TextDecoder();
    let buffer = "";
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      buffer += decoder.decode(value, { stream: true });
      let idx;
      while ((idx = buffer.indexOf("\n\n")) >= 0) {
        const raw = buffer.slice(0, idx);
        buffer = buffer.slice(idx + 2);
        metrics.sseEvent(raw);
      }
    }
  } catch (error) {
    if (error.name !== "AbortError") metrics.sseError(error);
  }
}

async function timed(metrics, name, fn) {
  const start = performance.now();
  try {
    const value = await fn();
    metrics.ok(name, performance.now() - start);
    return value;
  } catch (error) {
    metrics.fail(name, performance.now() - start, error);
    throw error;
  }
}

async function getJson(path, userId) {
  const res = await fetch(`${BASE_URL}${path}`, { headers: headers(userId) });
  return parseResponse("GET " + path, res);
}

async function postJson(path, body, userId) {
  const res = await fetch(`${BASE_URL}${path}`, {
    method: "POST",
    headers: headers(userId, true),
    body: JSON.stringify(body),
  });
  return parseResponse("POST " + path, res);
}

async function parseResponse(name, res) {
  const text = await res.text();
  if (!res.ok) throw new HttpError(name, res.status, text);
  return text ? JSON.parse(text) : {};
}

function headers(userId, json = false) {
  const result = {};
  if (json) result["Content-Type"] = "application/json";
  if (userId) result["X-Load-Test-User-Id"] = userId;
  return result;
}

class Metrics {
  constructor(name) {
    this.name = name;
    this.latencies = new Map();
    this.status = new Map();
    this.errors = [];
    this.sse = { events: 0, errors: 0, delaysMs: [] };
    this.startedAt = Date.now();
  }

  ok(name, ms) {
    this.addLatency(name, ms);
    this.addStatus("2xx");
  }

  fail(name, ms, error) {
    this.addLatency(name, ms);
    this.addStatus(error instanceof HttpError ? `${Math.floor(error.status / 100)}xx` : "client");
    this.error(error);
  }

  error(error) {
    if (this.errors.length < 20) {
      this.errors.push(String(error.message || error).slice(0, 400));
    }
  }

  sseError(error) {
    this.sse.errors += 1;
    this.error(error);
  }

  sseEvent(raw) {
    this.sse.events += 1;
    const idLine = raw.split("\n").find((line) => line.startsWith("id:"));
    const idMs = idLine ? Number(idLine.slice(3).trim().split("-")[0]) : NaN;
    if (Number.isFinite(idMs)) this.sse.delaysMs.push(Date.now() - idMs);
  }

  addLatency(name, ms) {
    if (!this.latencies.has(name)) this.latencies.set(name, []);
    this.latencies.get(name).push(ms);
  }

  addStatus(key) {
    this.status.set(key, (this.status.get(key) || 0) + 1);
  }

  snapshot(extra = {}) {
    const all = [...this.latencies.values()].flat();
    return {
      ...extra,
      requests: all.length,
      status: Object.fromEntries(this.status),
      p95Ms: percentile(all, 95),
      p99Ms: percentile(all, 99),
      byEndpoint: Object.fromEntries(
        [...this.latencies.entries()].map(([name, values]) => [
          name,
          { count: values.length, p95Ms: percentile(values, 95), p99Ms: percentile(values, 99) },
        ])
      ),
      sse: {
        events: this.sse.events,
        errors: this.sse.errors,
        delayP95Ms: percentile(this.sse.delaysMs, 95),
        delayP99Ms: percentile(this.sse.delaysMs, 99),
      },
      sampleErrors: this.errors,
    };
  }

  progressSnapshot() {
    const all = [...this.latencies.values()].flat();
    const elapsedSec = Math.max(1, Math.round((Date.now() - this.startedAt) / 1000));
    return {
      elapsedSec,
      requests: all.length,
      rps: Math.round((all.length / elapsedSec) * 10) / 10,
      p95Ms: percentile(all, 95),
      p99Ms: percentile(all, 99),
      status: Object.fromEntries(this.status),
      sseEvents: this.sse.events,
      sseErrors: this.sse.errors,
      errors: this.errors.length,
    };
  }
}

class HttpError extends Error {
  constructor(name, status, body) {
    super(`${name} failed with HTTP ${status}: ${String(body).slice(0, 240)}`);
    this.status = status;
  }
}

class ActuatorSampler {
  constructor(baseUrl, intervalMs) {
    this.baseUrl = baseUrl;
    this.intervalMs = intervalMs;
    this.samples = [];
    this.running = false;
    this.timer = null;
    this.metricNames = [
      "jvm.memory.used",
      "jvm.memory.max",
      "jvm.threads.live",
      "jvm.gc.pause",
      "process.cpu.usage",
      "system.cpu.usage",
      "hikaricp.connections",
      "hikaricp.connections.active",
      "hikaricp.connections.idle",
      "hikaricp.connections.pending",
      "hikaricp.connections.timeout",
      "http.server.requests",
    ];
  }

  start() {
    this.running = true;
    this.loop();
  }

  async stop() {
    this.running = false;
    if (this.timer) clearTimeout(this.timer);
    await this.collect("stop");
    return this.samples;
  }

  async loop() {
    while (this.running) {
      await this.collect("interval");
      await new Promise((resolve) => {
        this.timer = setTimeout(resolve, this.intervalMs);
      });
    }
  }

  async collect(reason) {
    const sample = {
      at: new Date().toISOString(),
      reason,
      metrics: {},
    };
    const metricResults = await Promise.allSettled(
      this.metricNames.map(async (name) => [name, await fetchMetric(this.baseUrl, name)])
    );
    for (const result of metricResults) {
      if (result.status === "fulfilled" && result.value[1]) {
        sample.metrics[result.value[0]] = result.value[1];
      }
    }
    sample.process = {
      rssBytes: process.memoryUsage().rss,
      heapUsedBytes: process.memoryUsage().heapUsed,
    };
    sample.external = {
      postgres: await collectPostgres(),
      redis: await collectRedis(),
    };
    this.samples.push(sample);
  }
}

class ProgressReporter {
  constructor(intervalMs) {
    this.intervalMs = intervalMs;
    this.current = null;
    this.timer = null;
    this.running = false;
  }

  start() {
    this.running = true;
    this.tick();
  }

  stop() {
    this.running = false;
    if (this.timer) clearTimeout(this.timer);
  }

  phase(name, plannedSeconds, metrics) {
    this.current = {
      name,
      plannedSeconds,
      metrics,
      startedAt: Date.now(),
    };
    this.print();
  }

  phaseDone() {
    this.print("done");
    this.current = null;
  }

  tick() {
    if (!this.running) return;
    this.print();
    this.timer = setTimeout(() => this.tick(), this.intervalMs);
  }

  print(status = "running") {
    if (!this.current) return;
    const elapsed = Math.round((Date.now() - this.current.startedAt) / 1000);
    const percent = this.current.plannedSeconds
      ? Math.min(100, Math.round((elapsed / this.current.plannedSeconds) * 100))
      : null;
    const snapshot = this.current.metrics.progressSnapshot();
    const progressText = percent == null
      ? `${elapsed}s`
      : `${elapsed}/${this.current.plannedSeconds}s ${percent}%`;
    console.log(
      `[progress] ${status} ${this.current.name} ${progressText} ` +
      `req=${snapshot.requests} rps=${snapshot.rps} p95=${snapshot.p95Ms ?? "-"}ms ` +
      `p99=${snapshot.p99Ms ?? "-"}ms 5xx=${snapshot.status["5xx"] ?? 0} ` +
      `sse=${snapshot.sseEvents}/${snapshot.sseErrors} errors=${snapshot.errors}`
    );
  }
}

async function collectPostgres() {
  if (POSTGRES_COLLECTOR === "off") return null;
  const activitySql = `
    select
      count(*) as connections,
      count(*) filter (where state = 'active') as active,
      count(*) filter (where wait_event is not null) as waiting,
      coalesce(max(extract(epoch from now() - query_start)) filter (where state = 'active'), 0)::bigint as max_active_seconds
    from pg_stat_activity
    where datname = current_database();
  `;
  const locksSql = `
    select count(*) as ungranted_locks
    from pg_locks
    where not granted;
  `;
  const statementsSql = `
    select
      calls,
      round(total_exec_time::numeric, 2) as total_exec_ms,
      round(mean_exec_time::numeric, 2) as mean_exec_ms,
      left(regexp_replace(query, '\\s+', ' ', 'g'), 160) as query
    from pg_stat_statements
    order by total_exec_time desc
    limit 5;
  `;
  try {
    const [activity, locks, statements] = await Promise.all([
      runPsql(activitySql),
      runPsql(locksSql),
      runPsql(statementsSql, true),
    ]);
    return {
      activity: parsePgRow(activity, ["connections", "active", "waiting", "maxActiveSeconds"]),
      locks: parsePgRow(locks, ["ungrantedLocks"]),
      slowQueries: parsePgStatements(statements),
    };
  } catch (error) {
    return { error: String(error.message || error).slice(0, 300) };
  }
}

async function collectRedis() {
  if (REDIS_COLLECTOR === "off") return null;
  try {
    const [info, latency] = await Promise.all([
      runRedis(["INFO", "stats"]),
      runRedis(["LATENCY", "LATEST"], true),
    ]);
    return {
      stats: parseRedisInfo(info),
      latencyLatest: latency.trim().split("\n").filter(Boolean).slice(0, 20),
    };
  } catch (error) {
    return { error: String(error.message || error).slice(0, 300) };
  }
}

async function runPsql(sql, allowFailure = false) {
  const args = POSTGRES_COLLECTOR === "docker"
    ? ["exec", "-i", POSTGRES_CONTAINER, "psql", "-U", POSTGRES_USER, "-d", POSTGRES_DB, "-At", "-F", ",", "-c", sql]
    : ["-U", POSTGRES_USER, "-d", POSTGRES_DB, "-At", "-F", ",", "-c", sql];
  const command = POSTGRES_COLLECTOR === "docker" ? "docker" : "psql";
  return runCommand(command, args, allowFailure);
}

async function runRedis(args, allowFailure = false) {
  const commandArgs = REDIS_COLLECTOR === "docker"
    ? ["exec", "-i", REDIS_CONTAINER, "redis-cli", ...args]
    : args;
  const command = REDIS_COLLECTOR === "docker" ? "docker" : "redis-cli";
  return runCommand(command, commandArgs, allowFailure);
}

async function runCommand(command, args, allowFailure = false) {
  try {
    const { stdout, stderr } = await execFileAsync(command, args, { timeout: 3000, maxBuffer: 1024 * 1024 });
    if (stderr && !allowFailure) return stdout;
    return stdout;
  } catch (error) {
    if (allowFailure) return "";
    throw error;
  }
}

function parsePgRow(text, keys) {
  const parts = text.trim().split(",").filter((part) => part.length > 0);
  return Object.fromEntries(keys.map((key, index) => [key, numeric(parts[index])]));
}

function parsePgStatements(text) {
  return text.trim().split("\n").filter(Boolean).map((line) => {
    const [calls, totalExecMs, meanExecMs, ...queryParts] = line.split(",");
    return {
      calls: numeric(calls),
      totalExecMs: numeric(totalExecMs),
      meanExecMs: numeric(meanExecMs),
      query: queryParts.join(","),
    };
  });
}

function parseRedisInfo(text) {
  const wanted = new Set([
    "total_commands_processed",
    "instantaneous_ops_per_sec",
    "total_net_input_bytes",
    "total_net_output_bytes",
    "rejected_connections",
    "expired_keys",
    "evicted_keys",
    "keyspace_hits",
    "keyspace_misses",
    "total_error_replies",
  ]);
  const result = {};
  for (const line of text.split("\n")) {
    const [key, value] = line.trim().split(":");
    if (wanted.has(key)) result[key] = numeric(value);
  }
  return result;
}

function numeric(value) {
  const number = Number(value);
  return Number.isFinite(number) ? number : value ?? "";
}

async function fetchMetric(baseUrl, name) {
  try {
    const res = await fetch(`${baseUrl}/actuator/metrics/${name}`);
    if (!res.ok) return null;
    const body = await res.json();
    return Object.fromEntries(body.measurements.map((m) => [m.statistic.toLowerCase(), m.value]));
  } catch {
    return null;
  }
}

async function writeArtifacts(result) {
  await mkdir(OUTPUT_DIR, { recursive: true });
  await writeFile(join(OUTPUT_DIR, "result.json"), JSON.stringify(result, null, 2));
  await writeFile(join(OUTPUT_DIR, "metrics.csv"), metricsCsv(result.samples));
  await writeFile(join(OUTPUT_DIR, "summary.md"), summaryMarkdown(result));
  console.log(`[load] artifacts written to ${OUTPUT_DIR}`);
}

function metricsCsv(samples) {
  const rows = [
    [
      "at",
      "rssBytes",
      "heapUsedBytes",
      "jvmMemoryUsed",
      "jvmThreadsLive",
      "processCpuUsage",
      "systemCpuUsage",
      "hikariActive",
      "hikariIdle",
      "hikariPending",
      "hikariTimeouts",
      "httpServerRequestsCount",
      "postgresConnections",
      "postgresActive",
      "postgresWaiting",
      "postgresUngrantedLocks",
      "redisOpsPerSec",
      "redisTotalErrors",
      "redisRejectedConnections",
    ],
  ];
  for (const sample of samples) {
    rows.push([
      sample.at,
      sample.process?.rssBytes ?? "",
      sample.process?.heapUsedBytes ?? "",
      sample.metrics["jvm.memory.used"]?.value ?? "",
      sample.metrics["jvm.threads.live"]?.value ?? "",
      sample.metrics["process.cpu.usage"]?.value ?? "",
      sample.metrics["system.cpu.usage"]?.value ?? "",
      sample.metrics["hikaricp.connections.active"]?.value ?? "",
      sample.metrics["hikaricp.connections.idle"]?.value ?? "",
      sample.metrics["hikaricp.connections.pending"]?.value ?? "",
      sample.metrics["hikaricp.connections.timeout"]?.count ?? "",
      sample.metrics["http.server.requests"]?.count ?? "",
      sample.external?.postgres?.activity?.connections ?? "",
      sample.external?.postgres?.activity?.active ?? "",
      sample.external?.postgres?.activity?.waiting ?? "",
      sample.external?.postgres?.locks?.ungrantedLocks ?? "",
      sample.external?.redis?.stats?.instantaneous_ops_per_sec ?? "",
      sample.external?.redis?.stats?.total_error_replies ?? "",
      sample.external?.redis?.stats?.rejected_connections ?? "",
    ]);
  }
  return rows.map((row) => row.map(csvCell).join(",")).join("\n") + "\n";
}

function csvCell(value) {
  const text = String(value ?? "");
  return /[",\n]/.test(text) ? `"${text.replaceAll('"', '""')}"` : text;
}

function assessResults(result) {
  const scenarioRows = flattenScenarioRows(result.scenarios);
  const failures = [];
  for (const row of scenarioRows) {
    const label = row.label;
    if ((row.status?.["5xx"] || 0) > 0) failures.push(`${label}: 5xx=${row.status["5xx"]}`);
    if (row.p95Ms != null && row.p95Ms > 1000) failures.push(`${label}: p95 ${row.p95Ms}ms > 1000ms`);
    if (row.p99Ms != null && row.p99Ms > 3000) failures.push(`${label}: p99 ${row.p99Ms}ms > 3000ms`);
    if (row.sse?.errors > 0) failures.push(`${label}: SSE errors=${row.sse.errors}`);
    if (row.sse?.delayP95Ms != null && row.sse.delayP95Ms > 2000) failures.push(`${label}: SSE p95 delay ${row.sse.delayP95Ms}ms > 2000ms`);
    if (label.startsWith("testC") && row.successes > 1) failures.push(`${label}: same-table commit success count=${row.successes}`);
  }
  return {
    passedMinimumGate: failures.length === 0,
    failures,
    firstLikelyBoundary: scenarioRows.find((row) =>
      (row.p95Ms != null && row.p95Ms > 1000) ||
      (row.p99Ms != null && row.p99Ms > 3000) ||
      (row.status?.["5xx"] || 0) > 0 ||
      (row.sse?.errors || 0) > 0
    )?.label ?? null,
    sampleCount: result.samples.length,
  };
}

function flattenScenarioRows(scenarios) {
  const rows = [];
  for (const [name, value] of Object.entries(scenarios)) {
    if (Array.isArray(value)) {
      value.forEach((row, index) => rows.push({ ...row, label: `${name}[${index}]` }));
    } else if (value && typeof value === "object") {
      rows.push({ ...value, label: name });
    }
  }
  return rows;
}

function summaryMarkdown(result) {
  const rows = flattenScenarioRows(result.scenarios);
  const lines = [
    `# OurNight Load Test ${result.runId}`,
    "",
    `- Started: ${result.startedAt}`,
    `- Finished: ${result.finishedAt}`,
    `- Base URL: ${result.baseUrl}`,
    `- Scenario: ${result.environment.scenario}`,
    `- Fixture: ${result.fixture?.stores ?? 0} stores, ${result.fixture?.tables ?? 0} tables, ${result.fixture?.customers ?? 0} customers`,
    `- Minimum gate: ${result.assessment.passedMinimumGate ? "PASS" : "FAIL"}`,
    `- First likely boundary: ${result.assessment.firstLikelyBoundary ?? "not found"}`,
    "",
    "## Scenario Summary",
    "",
    "| Step | Requests | 5xx | p95 ms | p99 ms | SSE errors | SSE p95 delay ms |",
    "| --- | ---: | ---: | ---: | ---: | ---: | ---: |",
  ];
  for (const row of rows) {
    lines.push(`| ${row.label} | ${row.requests ?? ""} | ${row.status?.["5xx"] ?? 0} | ${row.p95Ms ?? ""} | ${row.p99Ms ?? ""} | ${row.sse?.errors ?? ""} | ${row.sse?.delayP95Ms ?? ""} |`);
  }
  lines.push("", "## Failures", "");
  if (result.assessment.failures.length === 0) {
    lines.push("- None against the minimum automated gate.");
  } else {
    lines.push(...result.assessment.failures.map((failure) => `- ${failure}`));
  }
  lines.push("", "## Notes", "");
  lines.push(...result.notes.map((note) => `- ${note}`));
  lines.push("- DB lock waits, Redis command latency, and Postgres query plans still need infra-side metrics unless exposed by the runtime.");
  lines.push("- Postgres `pg_stat_statements` slow-query rows are included only when that extension is installed.");
  return lines.join("\n") + "\n";
}

function percentile(values, p) {
  if (!values.length) return null;
  const sorted = [...values].sort((a, b) => a - b);
  return Math.round(sorted[Math.min(sorted.length - 1, Math.ceil((p / 100) * sorted.length) - 1)]);
}

function deadline(seconds) {
  const end = Date.now() + seconds * 1000;
  return () => Date.now() >= end;
}

function summarizeFixture(fixture) {
  return {
    stores: fixture.stores.length,
    tables: fixture.stores.reduce((sum, store) => sum + store.tableIds.length, 0),
    customers: fixture.stores.reduce((sum, store) => sum + store.customers.length, 0),
  };
}

function parseList(value) {
  return value.split(",").map((v) => Number(v.trim())).filter(Number.isFinite);
}

function intEnv(name, fallback) {
  return Number.parseInt(env(name, String(fallback)), 10);
}

function env(name, fallback) {
  return process.env[name] || fallback;
}
