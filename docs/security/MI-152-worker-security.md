# MI-152 — Build Worker Security Review & Threat Model

**Date:** 2026-12-14 · **Status:** PARTIAL (policy-as-code & artifact integrity verified; live container scan/egress drill gated in CI) · **ADR:** [ADR-0004](../adr/0004-build-worker-isolation.md)

## 1. Threat Model (Untrusted User C/C++ Source Compilation)

User sketches compiled by `arduino-cli` can invoke arbitrary C/C++ preprocessor directives (`#include "/etc/passwd"`), custom compiler flags, or malicious library hooks during build. The worker assumes **every compilation payload is untrusted**.

| Threat | Attack Vector | Mitigation in Code | Verification Status |
|---|---|---|---|
| **Host secret / filesystem escape** | `#include` of host files, reading host env vars, bind-mount traversal | `WorkerIsolationPolicy.hardenedDefault`: `--user 65534:65534`, `--read-only`, `--cap-drop ALL`, `--security-opt no-new-privileges`, `EphemeralWorkspace` per job (cleaned up in `finally`), `ContainerRunSpec` explicitly blocks host secret env forwarding | **Unit-tested** (`IsolationTest` 9/9) |
| **Network egress / SSRF / data exfil** | Build script calls metadata endpoint (`169.254.169.254`) or external C2 | `NetworkMode.NONE` (`--network none`), toolchains pre-baked into immutable worker image | **Policy unit-tested**; live container `docker run --network none` egress test **pending CI** |
| **Resource exhaustion (CPU/RAM/fork bomb/disk)** | Infinite template recursion, fork bomb, giant output artifact | `memoryLimitBytes=512MiB`, `cpuLimit=1.0`, `pidsLimit=128`, `TimeoutGuard` interrupts/kills job after 120s, `--rm` auto-remove | **Policy + TimeoutGuard unit-tested**; live cgroup stress test **pending CI** |
| **Supply-chain / mutable image drift** | `:latest` base image or unpinned toolchain silently changing | `WorkerIsolationPolicy` rejects `:latest`/untagged images; `build-worker/Dockerfile` pins `ARDUINO_CLI_VERSION=1.2.0`; CI `worker-image` job rejects `:latest` and checks `USER 65534:65534` | **Enforced in policy + CI**; Trivy/Grype CVE scan **required before release** |
| **Artifact tampering / cross-tenant leak** | Overwriting or reading another user's firmware binary | Owner-namespaced S3 keys (`ownerId/builds/{id}/firmware.bin`), SHA-256 computed on upload (`Checksums`) and returned via `ArtifactDto` + `X-Checksum-Sha256`, cross-owner access returns `404` | **Verified live** (`BuildApiTest`, `BuildArtifactS3IT`, `S3ObjectStorageMinioIT`) |

## 2. Release-Blocking Findings (Must Close Before Public Release)

| ID | Severity | Finding | Owner / Target |
|---|---|---|---|
| **WKR-SEC-01** | High | Automated container vulnerability scan (Trivy/Grype) on built `build-worker` image not yet wired into `.github/workflows/ci.yml` | Before Closed Beta (MI-154 follow-up) |
| **WKR-SEC-02** | High | Live container egress & cgroup OOM/fork-bomb verification against real Docker runtime pending CI runner with base image pull | Before Hardware Alpha / Closed Beta |
| **WKR-SEC-03** | Medium | `BuildController` still uses in-memory `BuildRepository` rather than durable DB + containerized `BuildWorker` execution | MI-110/MI-113 production wiring |
