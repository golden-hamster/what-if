# Simulation Advance Performance Test

The performance environment uses a dedicated MySQL volume so fixture cleanup cannot modify the normal local database.

## Prepare the database volume

Stop the local MySQL container before copying its candle data.

```powershell
docker stop mydb
powershell -NoProfile -ExecutionPolicy Bypass -File back/scripts/performance/prepare-mysql-volume.ps1 -Force
```

## Start the fixed-resource environment

Set `PERF_DB_ROOT_PASSWORD`, `PERF_JWT_SECRET_KEY`, and `PERF_USER_PASSWORD` in the current shell. `PERF_JWT_SECRET_KEY` must be a Base64-encoded key accepted by `JwtTokenProvider`. Then run:

```powershell
docker compose -f compose.performance.yml up -d --build
```

The application and MySQL each run with 2 vCPU and 1 GiB memory. Fixture cleanup is rejected unless MySQL is mounted from `whatif_performance_mysql_data` or the volume named by `PERF_MYSQL_VOLUME`.

## Prepare fixtures and run k6

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File back/scripts/performance/simulation-advance-fixture.ps1 `
  -Scenario no-state `
  -UserCount 250 `
  -OutputPath back/.agents/reports/issue-120-simulation-turn-query/after/no-state-fixtures.json

powershell -NoProfile -ExecutionPolicy Bypass -File back/scripts/performance/run-simulation-advance.ps1 `
  -Phase after `
  -Scenario no-state `
  -Mode constant `
  -DataFile back/.agents/reports/issue-120-simulation-turn-query/after/no-state-fixtures.json `
  -Rate 40 `
  -RunNumber 1
```

Each run stores k6 HTML and JSON, MySQL statement metrics, and container resource samples under `back/.agents/reports/issue-120-simulation-turn-query/`.

For a portfolio ramp that increases continuously from 5 to 300 RPS, prepare 350 fixtures and run:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File back/scripts/performance/run-simulation-advance.ps1 `
  -Phase after `
  -Scenario no-state `
  -Mode linear-ramp `
  -DataFile back/.agents/reports/issue-120-simulation-turn-query/after/no-state/linear-ramp-fixtures.json `
  -RampStartRate 5 `
  -RampTargetRate 300 `
  -RampDuration 6m `
  -PreAllocatedVUs 350 `
  -MaxVUs 350
```

Run a 5 RPS warmup for 30 seconds first, then recreate the fixtures so the measured ramp starts from the same simulation state. Restore the dedicated MySQL volume from the same source snapshot before switching between the before and after images.

The representative run enables the built-in k6 Web Dashboard and exports the official self-contained HTML report next to the raw and summary files. Use `-SkipDashboard` only for warmups or raw-only measurements.

The issue report directory keeps both report types:

- `before-ramp.html`, `after-ramp.html`: custom same-axis comparison reports generated from run 1 raw metrics
- `before-k6-ramp.html`, `after-k6-ramp.html`: official k6 Web Dashboard exports from an independent run 2

The two runs use the same scenario but are separate repetitions, so their exact values can differ slightly.

## Stop the environment

```powershell
docker compose -f compose.performance.yml down
docker start mydb
```

## Simulation candle reconnect test

Issue 124 compares the unbounded reconnect response with the bounded keyset page response. Use the same dedicated MySQL volume, fixture files, JWT secret, application/MySQL CPU and memory limits for both images.

The fixture script supports two datasets:

- `duration`: one simulation for each of 1, 30, 100, 200 and 300 days
- `ramp`: multiple users fixed at the same representative duration

When ports 3306 or 8080 are already occupied, set `PERF_DB_PORT` and `PERF_APP_PORT` before starting Compose and pass the matching `-BaseUrl` to the scripts.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File back/scripts/performance/simulation-candle-reconnect-fixture.ps1 `
  -Scenario duration `
  -OutputPath back/.agents/reports/issue-124-simulation-candle-keyset/fixtures/duration.json `
  -BaseUrl http://localhost:8080

powershell -NoProfile -ExecutionPolicy Bypass -File back/scripts/performance/measure-simulation-candle-reconnect.ps1 `
  -Phase after `
  -DataFile back/.agents/reports/issue-124-simulation-candle-keyset/fixtures/duration.json `
  -BaseUrl http://localhost:8080
```

Create a separate ramp fixture set so each virtual user owns one simulation. The representative comparison uses 50 users whose simulations have each progressed for 30 days.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File back/scripts/performance/simulation-candle-reconnect-fixture.ps1 `
  -Scenario ramp `
  -UserCount 50 `
  -RampDurationDays 30 `
  -OutputPath back/.agents/reports/issue-124-simulation-candle-keyset/fixtures/ramp.json `
  -BaseUrl http://localhost:8080
```

The ramp runner exports the official k6 Web Dashboard HTML, summary JSON, raw metrics, MySQL statement metrics and container resource samples. Run the same fixture shape, resource limits and ramp for both phases.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File back/scripts/performance/run-simulation-candle-reconnect.ps1 `
  -Phase after `
  -Mode linear-ramp `
  -DataFile back/.agents/reports/issue-124-simulation-candle-keyset/fixtures/ramp.json `
  -RampStartRate 1 `
  -RampTargetRate 20 `
  -RampDuration 3m `
  -PreAllocatedVUs 20 `
  -MaxVUs 50 `
  -BaseUrl http://localhost:8080
```

After switching to the keyset implementation, measure direct historical page requests separately. This is a single-user latency check rather than a load test.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File back/scripts/performance/measure-simulation-candle-pages.ps1 `
  -DataFile back/.agents/reports/issue-124-simulation-candle-keyset/fixtures/duration.json `
  -BaseUrl http://localhost:8080
```

Keep `EXPLAIN ANALYZE` output for recent, 100-day, 200-day and 300-day cursors next to the API measurements. The issue report directory therefore contains `before/`, `after/`, `fixtures/` and `comparison.md`.

## OFFSET versus keyset pagination benchmark

The reconnect benchmark above verifies the troubleshooting change from an unbounded response to a bounded page. The following benchmark is a separate comparison between two bounded 500-candle pagination strategies.

- Both variants use the same 400-day simulation fixtures, database snapshot, 2 vCPU/1 GiB container limits and response contract.
- Sequential measurements compare recent, 100-days-ago and 300-days-ago pages after 5 warmups and over 30 measured requests.
- The adaptive ramp compares the 100-days-ago page. It is deep enough to expose OFFSET scanning cost without making the OFFSET variant collapse before a saturation curve can be observed.
- The 300-days-ago result remains part of the sequential and `EXPLAIN ANALYZE` evidence for the worst-case depth.
- `ramp/` is used in artifact paths because the requested arrival rate increases continuously during the run.
- The OFFSET implementation exists only in the separately built comparison image. The application source kept after the benchmark uses keyset pagination.

Build both images from a worktree with no local changes in `CandleRepository.java` or `SimulationService.java`. The patch changes only the page selection strategy and is reversed immediately after the OFFSET image is built.

```powershell
docker build -t whatif-performance:keyset -f back/Dockerfile.performance back

git apply --check back/scripts/performance/simulation-candle-offset-baseline.patch
git apply back/scripts/performance/simulation-candle-offset-baseline.patch
try {
  docker build -t whatif-performance:offset -f back/Dockerfile.performance back
} finally {
  git apply -R back/scripts/performance/simulation-candle-offset-baseline.patch
}
```

Use `PERF_APP_IMAGE=whatif-performance:offset` or `PERF_APP_IMAGE=whatif-performance:keyset` when recreating only the application container. Keep the MySQL container and fixture file unchanged between variants.

Prepare 400-day fixtures. The set needs one simulation per concurrently active k6 VU; the sequential and EXPLAIN scripts use the first fixture from the same file.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File back/scripts/performance/simulation-candle-reconnect-fixture.ps1 `
  -Scenario ramp `
  -UserCount 50 `
  -RampDurationDays 400 `
  -OutputPath back/.agents/reports/issue-124-simulation-candle-keyset/offset-vs-keyset/fixtures/400-day-ramp.json `
  -BaseUrl http://localhost:8080
```

The sequential and EXPLAIN measurements use the first fixture. The ramp rotates through the same file so each concurrently active k6 VU owns a simulation.

Run the same commands once against the OFFSET image and once against the keyset image.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File back/scripts/performance/measure-simulation-candle-pagination.ps1 `
  -Strategy keyset `
  -DataFile back/.agents/reports/issue-124-simulation-candle-keyset/offset-vs-keyset/fixtures/400-day-ramp.json `
  -BaseUrl http://localhost:8080

powershell -NoProfile -ExecutionPolicy Bypass -File back/scripts/performance/measure-simulation-candle-pagination-explain.ps1 `
  -Strategy keyset `
  -DataFile back/.agents/reports/issue-124-simulation-candle-keyset/offset-vs-keyset/fixtures/400-day-ramp.json

powershell -NoProfile -ExecutionPolicy Bypass -File back/scripts/performance/run-simulation-candle-pagination.ps1 `
  -Strategy keyset `
  -DataFile back/.agents/reports/issue-124-simulation-candle-keyset/offset-vs-keyset/fixtures/400-day-ramp.json `
  -PageDepthDays 100 `
  -RampStartRate 1 `
  -RateIncreasePerSecond 2 `
  -WindowSeconds 5 `
  -ConsecutiveSaturationWindows 2 `
  -WarmupRate 5 `
  -WarmupDurationSeconds 20 `
  -PostSaturationSeconds 20 `
  -SafetyMaxRate 1000 `
  -SafetyMaxDurationSeconds 600 `
  -PreAllocatedVUs 200 `
  -MaxVUs 1000 `
  -BaseUrl http://localhost:8080
```

The runner warms the application at 5 RPS for 20 seconds, clears MySQL statement metrics, and then starts the measured ramp. The requested arrival rate increases by 2 RPS every second. Every completed five-second window is evaluated against the existing single-user p95 for the same strategy and page depth. A saturation candidate is detected after two consecutive windows show at least one of the following:

- completed throughput below 90% of requested throughput
- response validation failures of at least 1%
- dropped iterations
- p95 at least twice the single-user p95

After detection, the ramp continues for 20 seconds. Two consecutive healthy windows reject a transient candidate and resume the ramp; a sustained candidate stops k6 through its local REST API. `SafetyMaxRate` and `SafetyMaxDurationSeconds` are guardrails for a broken or non-triggering detector, not benchmark targets.

Artifacts are written below `back/.agents/reports/issue-124-simulation-candle-keyset/offset-vs-keyset/`:

```text
single-user/
  offset-measurements.json
  keyset-measurements.json
explain/
  offset/
  keyset/
ramp/
  offset/
  keyset/
```

Each adaptive run also writes `*-windows.csv` with requested RPS, completed RPS, p95, failures and dropped iterations per measurement window, plus `*-saturation.json` with the detected saturation point and termination reason. Compare those files together with the official k6 HTML, MySQL rows examined, statement time and application/MySQL CPU and memory. Before interpreting latency, verify that the two single-user files have matching page fingerprints at every depth.
