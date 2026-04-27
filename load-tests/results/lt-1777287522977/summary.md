# OurNight Load Test lt-1777287522977

- Started: 2026-04-27T10:58:42.977Z
- Finished: 2026-04-27T10:59:13.818Z
- Base URL: http://localhost:8080
- Scenario: b
- Fixture: 1 stores, 30 tables, 500 customers
- Minimum gate: PASS
- First likely boundary: not found

## Scenario Summary

| Step | Requests | 5xx | p95 ms | p99 ms | SSE errors | SSE p95 delay ms |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| testB[0] | 120 | 0 | 24 | 39 | 0 |  |
| testB[1] | 120 | 0 | 27 | 39 | 0 |  |
| testB[2] | 200 | 0 | 26 | 32 | 0 |  |

## Failures

- None against the minimum automated gate.

## Notes

- call request API is currently commented out in the backend, so call RPS is not exercised.
- DB lock waits, Redis command latency, and Postgres query plans still need infra-side metrics unless exposed by the runtime.
- Postgres `pg_stat_statements` slow-query rows are included only when that extension is installed.
