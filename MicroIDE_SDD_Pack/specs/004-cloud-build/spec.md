# SPEC-BUILD-001 — Cloud Build Job

**Version:** 1.0 | **Status:** APPROVED | **Priority:** P0  
**Tasks:** MI-110–MI-118 | **TAD:** Sections 8, 9, 11, 12, 17

## Problem and goals
Mobile IDE project’i tanlangan board uchun cloud’da kompilyatsiya qilinadi; user firmware artifact va diagnostics oladi. Build async, reproducible va izolyatsiyalangan bo‘lishi shart.

## Non-goals
Arbitrary shell command execution, compiler process’ni API JVM ichida ishlatish yoki worker’dan USB hardware’ga bevosita ulanish.

## Functional requirements

| ID | Requirement | Priority |
|---|---|---|
| BUILD-FR-001 | API shall accept a build only if the authenticated user can access the source snapshot. | P0 |
| BUILD-FR-002 | API shall validate board, framework and pinned package/toolchain versions before queueing. | P0 |
| BUILD-FR-003 | Build creation shall support an idempotency key to prevent duplicate jobs on retry. | P0 |
| BUILD-FR-004 | Jobs shall expose QUEUED, PREPARING, COMPILING, PACKAGING and terminal states SUCCEEDED, FAILED, CANCELLED, TIMED_OUT or REJECTED. | P0 |
| BUILD-FR-005 | Worker shall execute each build in an isolated ephemeral environment with resource/time limits. | P0 |
| BUILD-FR-006 | Worker shall not receive application secrets or unrestricted host filesystem access. | P0 |
| BUILD-FR-007 | System shall persist ordered build log events with sequence identifiers. | P0 |
| BUILD-FR-008 | Client shall resume log retrieval from a known sequence identifier. | P1 |
| BUILD-FR-009 | Successful build shall produce an artifact with SHA-256 and build metadata. | P0 |
| BUILD-FR-010 | Only owner or authorized administrator may retrieve logs/artifacts. | P0 |
| BUILD-FR-011 | User shall be able to cancel a non-terminal build. | P1 |
| BUILD-FR-012 | Worker shall clean temporary workspace after job termination. | P0 |

## State transitions
`QUEUED → PREPARING → COMPILING → PACKAGING → SUCCEEDED`  
Any non-terminal state may transition to FAILED, CANCELLED or TIMED_OUT as allowed by the worker policy. Validation failure before queueing returns REJECTED. Terminal states cannot transition.

## Security requirements
- BUILD-SEC-001: Worker runs non-root.
- BUILD-SEC-002: CPU, memory, PID, disk and wall-clock limits are enforced.
- BUILD-SEC-003: Network egress denied by default or explicit allowlist.
- BUILD-SEC-004: No Docker socket, host secrets or cross-job filesystem access.
- BUILD-SEC-005: Artifact type and size validated.
- BUILD-SEC-006: Source and logs are not sent to analytics by default.

## Acceptance scenarios

### BUILD-AT-001 — Valid request
**Given** user owns a valid source snapshot and selects a supported board  
**When** a new idempotency key is submitted  
**Then** API returns build ID and job enters QUEUED.

### BUILD-AT-002 — Duplicate retry
**Given** request with an idempotency key was accepted  
**When** the same user retries the same request with that key  
**Then** the existing job reference is returned and no duplicate job is created.

### BUILD-AT-003 — Unsupported target
**Given** target combination is unsupported  
**When** build is submitted  
**Then** API returns a stable error and creates no worker job.

### BUILD-AT-004 — Timeout
**Given** build exceeds wall-clock limit  
**When** timeout is reached  
**Then** job becomes TIMED_OUT and workspace is cleaned.

### BUILD-AT-005 — Artifact ownership
**Given** user A owns a build  
**When** user B requests its artifact  
**Then** access is denied without exposing a valid download URL.

### BUILD-AT-006 — Log reconnect
**Given** ordered log events exist  
**When** client reconnects with last sequence  
**Then** subsequent/missing events are delivered in sequence.

## Test plan
State machine, validation, idempotency, ownership, worker timeout/limits/cleanup/egress, API/SSE contract, malicious archive and command-injection tests.

## Open questions (Resolved for v1.0)
- **Queue technology:** PostgreSQL `FOR UPDATE SKIP LOCKED` (`JdbcJobQueue`, Flyway `V5__job_queue.sql`).
- **Quotas & retention:** 120 req/min default API rate limit (`MI-151`); 30-day artifact retention, 90-day source retention (`MI-104`).
- **Pinned toolchains:** `arduino:avr@1.8.8`, `esp32:esp32@4.0.0`, `ARDUINO_CLI_VERSION=1.2.0` (`MI-111/MI-116/MI-117`).

## Change history
- **1.0 (2026-12-14):** Resolved open questions and completed MI-152 security review; promoted `DRAFT → APPROVED`.
