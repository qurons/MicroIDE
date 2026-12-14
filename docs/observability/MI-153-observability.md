# MI-153 — Observability Baseline (Metrics, Correlation, Alerts)

**Date:** 2026-12-14 · **Status:** DONE (metrics + end-to-end API→worker correlation)

## 1. Correlation Propagation (API → Queue → Worker)

1. `CorrelationIdFilter` accepts a valid `X-Correlation-Id` header or generates a 32-hex ID, binds it to SLF4J `MDC["correlationId"]`, and echoes it in the HTTP response.
2. `BuildService.create(...)` captures `MDC["correlationId"]` onto `BuildJob.correlationId`.
3. `BuildPipeline.submit(...)` encodes `correlationId` in `BuildJobSpec` (`ownerId|boardFqbn|sourceRef|correlationId`).
4. `BuildWorker.processOnce(...)` and `BuildPipeline.processNext(...)` restore `MDC["correlationId"]` for the duration of compilation and clear it in `finally`.
5. `AuditLogger` includes `cid=...` on every security audit line.

## 2. Micrometer Metrics (`BuildMetrics`)

| Metric | Type | Tags | Purpose |
|---|---|---|---|
| `microide.builds.created` | Counter | — | Total cloud builds submitted |
| `microide.builds.completed` | Counter | `outcome=succeeded\|failed\|cancelled` | Terminal build outcomes & error rate |
| `microide.builds.duration` | Timer | — | End-to-end build execution latency (p50/p95/p99) |
| `microide.queue.depth` | Gauge | — | Current queued jobs awaiting a worker |

Exposed via Spring Boot Actuator (`/actuator/metrics` when enabled in staging/prod; health probes at `/actuator/health/liveness` and `/actuator/health/readiness`).

## 3. Recommended Dashboard Panels & Alert Rules

- **Queue backlog alert:** `microide.queue.depth > 50` for 5 minutes → page on-call / scale build workers.
- **Build failure spike:** `rate(microide.builds.completed{outcome="failed"}[5m]) / rate(microide.builds.completed[5m]) > 0.25` → investigate toolchain or worker health.
- **Build p95 duration:** `histogram_quantile(0.95, microide.builds.duration) > 90s` → check worker CPU throttling or cache misses.
- **Auth/Rate-limit anomaly:** spike in `401` / `429` responses on `/api/v1/**` → review `AuditLogger` stream.
