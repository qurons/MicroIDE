# ADR-0011: Redis / Cache Decision (MI-105)

- **Status:** Accepted
- **Date:** 2026-12-14
- **Task:** MI-105
- **Related:** ADR-0006 (Durable PostgreSQL Job Queue), MI-113 (`JdbcJobQueue`), MI-151 (`RateLimiter`)

## Context

MicroIDE's architecture initially listed Redis as an optional cache / rate-limit / pub-sub layer. Before public release we needed an explicit architectural decision on whether Redis is required for MVP/Alpha or whether PostgreSQL + in-process / SQLDelight caching is sufficient.

## Decision

1. **Redis is NOT required for MVP / Public Alpha (single-node or low-replica deployment).**
   - **Durable job queue:** Implemented in PostgreSQL (`V5__job_queue.sql`, `JdbcJobQueue`) using `SELECT ... FOR UPDATE SKIP LOCKED`, providing transactional durability without a separate broker.
   - **Build state & logs:** Persisted durably in PostgreSQL (`V6__builds.sql`, `JdbcBuildRepository`).
   - **Board & library catalogs:** Served from PostgreSQL with client-side SQLDelight offline caching on mobile.
   - **Per-user/IP rate limiting:** Handled by the in-process token-bucket `RateLimiter` (`MI-151`) behind edge/reverse-proxy rate limits.
2. **Core system of record NEVER depends on Redis.** Even when Redis is introduced later, projects, files, builds, users, and job states remain strictly in PostgreSQL + S3-compatible object storage.
3. **Explicit trigger conditions for adding Redis in Phase 2+:**
   - API tier scales beyond 2 horizontally scaled replicas and needs shared distributed rate-limit counters.
   - Concurrent SSE log streams exceed ~500 simultaneous connections across multiple API nodes (warranting Redis Pub/Sub fan-out between worker and API nodes).

## Consequences

- **Positive:** Smaller operational footprint, fewer failure modes, lower hosting cost, zero split-brain between queue and database.
- **Negative:** Rate-limit buckets are per-instance until edge or Redis shared counters are added; SSE streaming polls/reads from PostgreSQL `build_log` rather than pushing via Pub/Sub.
- **Reversibility:** High — `JobQueue`, `BuildRepository`, and `RateLimiter` are interface/abstraction boundaries that can swap in a Redis-backed implementation without changing HTTP contracts or mobile clients.
