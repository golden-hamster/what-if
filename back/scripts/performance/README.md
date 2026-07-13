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
