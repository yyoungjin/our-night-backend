#!/usr/bin/env node

import { spawn } from "node:child_process";
import { mkdir, writeFile } from "node:fs/promises";
import { join } from "node:path";

const SUITE_ID = process.env.SUITE_ID || `suite-${Date.now()}`;
const BASE_OUTPUT_DIR = process.env.OUTPUT_DIR || join("load-tests", "results", SUITE_ID);
const BASE_URL = process.env.BASE_URL || "http://localhost:8080";
const STEP_SECONDS = process.env.STEP_SECONDS || "600";
const TABLES_PER_STORE = process.env.TABLES_PER_STORE || "30";
const POS_CONNECTIONS_PER_STORE = process.env.POS_CONNECTIONS_PER_STORE || "5";
const ACTIVE_CUSTOMERS_PER_STORE = process.env.ACTIVE_CUSTOMERS_PER_STORE || "120";
const INCLUDE_SINGLE_STORE_RUNS = process.env.INCLUDE_SINGLE_STORE_RUNS !== "false";

const singleStoreRuns = [
  {
    name: "single-store-a",
    env: {
      SCENARIO: "a",
      STORE_COUNT: "1",
      CUSTOMERS_PER_STORE: "500",
      TABLES_PER_STORE,
      POS_CONNECTIONS_PER_STORE,
      CUSTOMER_STEPS: process.env.CUSTOMER_STEPS || "50,100,200,300,500",
      STEP_SECONDS,
    },
  },
  {
    name: "single-store-correctness",
    env: {
      SCENARIO: "b",
      STORE_COUNT: "1",
      CUSTOMERS_PER_STORE: "200",
      TABLES_PER_STORE,
      BURST_ORDERS: process.env.BURST_ORDERS || "30,60,100",
      STEP_SECONDS: "60",
    },
  },
  {
    name: "same-table-commit",
    env: {
      SCENARIO: "c",
      STORE_COUNT: "1",
      CUSTOMERS_PER_STORE: "50",
      TABLES_PER_STORE,
      SAME_TABLE_COMMITS: process.env.SAME_TABLE_COMMITS || "5,10,20",
      STEP_SECONDS: "30",
    },
  },
  {
    name: "reconnect-storm",
    env: {
      SCENARIO: "e",
      STORE_COUNT: "1",
      CUSTOMERS_PER_STORE: "250",
      ACTIVE_CUSTOMERS_PER_STORE,
      TABLES_PER_STORE,
      POS_CONNECTIONS_PER_STORE,
      STEP_SECONDS: process.env.RECONNECT_STEP_SECONDS || "120",
    },
  },
];

const multiStoreRuns = parseStoreCounts(process.env.MULTI_STORE_COUNTS || "3,5,10,20").map((count) => ({
    name: `multi-store-${count}`,
    env: {
      SCENARIO: "multi",
      STORE_COUNT: String(count),
      CUSTOMERS_PER_STORE: process.env.MULTI_CUSTOMERS_PER_STORE || ACTIVE_CUSTOMERS_PER_STORE,
      ACTIVE_CUSTOMERS_PER_STORE,
      TABLES_PER_STORE,
      POS_CONNECTIONS_PER_STORE,
      STEP_SECONDS: process.env.MULTI_STEP_SECONDS || STEP_SECONDS,
    },
  }));

const runs = [
  ...(INCLUDE_SINGLE_STORE_RUNS ? singleStoreRuns : []),
  ...multiStoreRuns,
];

await mkdir(BASE_OUTPUT_DIR, { recursive: true });

const summaries = [];
for (const run of runs) {
  const runId = `${SUITE_ID}-${run.name}`;
  const outputDir = join(BASE_OUTPUT_DIR, run.name);
  console.log(`[suite] starting ${run.name}`);
  const code = await runLoad({
    ...process.env,
    BASE_URL,
    RUN_ID: runId,
    OUTPUT_DIR: outputDir,
    ...run.env,
  });
  summaries.push({ name: run.name, code, outputDir });
  if (code !== 0 && process.env.CONTINUE_ON_FAILURE !== "true") {
    break;
  }
}

await writeFile(join(BASE_OUTPUT_DIR, "suite-summary.md"), suiteMarkdown(summaries));
console.log(`[suite] summary written to ${join(BASE_OUTPUT_DIR, "suite-summary.md")}`);

function runLoad(env) {
  return new Promise((resolve) => {
    const child = spawn(process.execPath, ["load-tests/ournight-boundary-load.mjs"], {
      env,
      stdio: "inherit",
    });
    child.on("close", resolve);
  });
}

function suiteMarkdown(items) {
  return [
    `# OurNight Boundary Suite ${SUITE_ID}`,
    "",
    `- Base URL: ${BASE_URL}`,
    `- Output: ${BASE_OUTPUT_DIR}`,
    "",
    "| Run | Exit | Artifacts |",
    "| --- | ---: | --- |",
    ...items.map((item) => `| ${item.name} | ${item.code} | ${item.outputDir} |`),
    "",
    "Each run directory contains `result.json`, `metrics.csv`, and `summary.md`.",
    "",
  ].join("\n");
}

function parseStoreCounts(value) {
  return value.split(",").map((v) => Number(v.trim())).filter(Number.isFinite);
}
