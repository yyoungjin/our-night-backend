# OurNight Load Test lt-1777287615683

- Started: 2026-04-27T11:00:15.683Z
- Finished: 2026-04-27T11:01:18.039Z
- Base URL: http://localhost:8080
- Scenario: e
- Fixture: 1 stores, 30 tables, 500 customers
- Minimum gate: FAIL
- First likely boundary: not found

## Scenario Summary

| Step | Requests | 5xx | p95 ms | p99 ms | SSE errors | SSE p95 delay ms |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| testE | 22081 | 0 | 748 | 908 | 0 | 1777287616758 |

## Failures

- testE: SSE p95 delay 1777287616758ms > 2000ms

## Notes

- call request API is currently commented out in the backend, so call RPS is not exercised.
- DB lock waits, Redis command latency, and Postgres query plans still need infra-side metrics unless exposed by the runtime.
- Postgres `pg_stat_statements` slow-query rows are included only when that extension is installed.
