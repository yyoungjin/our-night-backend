# OurNight Load Test lt-1777287598075

- Started: 2026-04-27T10:59:58.075Z
- Finished: 2026-04-27T10:59:59.224Z
- Base URL: http://localhost:8080
- Scenario: d
- Fixture: 1 stores, 30 tables, 500 customers
- Minimum gate: PASS
- First likely boundary: not found

## Scenario Summary

| Step | Requests | 5xx | p95 ms | p99 ms | SSE errors | SSE p95 delay ms |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |

## Failures

- None against the minimum automated gate.

## Notes

- call request API is currently commented out in the backend, so call RPS is not exercised.
- DB lock waits, Redis command latency, and Postgres query plans still need infra-side metrics unless exposed by the runtime.
- Postgres `pg_stat_statements` slow-query rows are included only when that extension is installed.
