# SPEC-PROJ-001 — Local Project Management

**Version:** 1.0 | **Status:** APPROVED | **Priority:** P0  
**Tasks:** MI-020–MI-024 | **TAD:** Sections 4–6

## Problem and goals
Foydalanuvchi project yaratishi, lokal saqlashi, qayta ochishi va source fayllarini boshqarishi kerak. Saqlash xatosi kodni yo‘qotmasligi kerak.

## Non-goals
Real-time collaboration, avtomatik cloud sync, Git merge UI va har qanday archive formatni import qilish.

## Functional requirements

| ID | Requirement | Priority |
|---|---|---|
| PROJ-FR-001 | System shall allow a user to create a project with a non-empty name. | P0 |
| PROJ-FR-002 | System shall create a project root and versioned manifest for each new project. | P0 |
| PROJ-FR-003 | System shall allow a user to open an existing local project. | P0 |
| PROJ-FR-004 | System shall persist metadata and source files across app restarts. | P0 |
| PROJ-FR-005 | System shall support creating, renaming and deleting source files/folders inside the project root. | P0 |
| PROJ-FR-006 | System shall save files atomically so interrupted writes do not replace a valid file with partial content. | P0 |
| PROJ-FR-007 | System shall show dirty state when editor content differs from persisted content. | P0 |
| PROJ-FR-008 | System shall prevent file operations from escaping the project root. | P0 |
| PROJ-FR-009 | System shall report storage/write failures and preserve in-memory unsaved content where process remains alive. | P0 |
| PROJ-FR-010 | System shall list recent projects in most-recently-opened order. | P1 |
| PROJ-FR-011 | System shall validate manifest schemaVersion before opening a project. | P0 |
| PROJ-FR-012 | System shall not silently overwrite a file on rename/import collision. | P0 |

## Business rules
- PROJ-BR-001: Name is 1–80 Unicode characters after trimming.
- PROJ-BR-002: Name cannot contain path separators or reserved filesystem names.
- PROJ-BR-003: Manifest paths are normalized relative paths.
- PROJ-BR-004: Project ID is unique and immutable.
- PROJ-BR-005: File operations remain inside project root.
- PROJ-BR-006: Dirty document close/replacement requires Save, Discard or Cancel.

## Data contract
Project: UUID id, name, optional description, platform storage reference, manifest schema version, created/updated/lastOpened timestamps, sync state.

ProjectFile: projectId, relativePath, contentHash, sizeBytes, modifiedAt, encoding (UTF-8 default).

Manifest: schemaVersion, projectId, name, framework, optional board and build profiles.

## State model
File: `CLEAN → DIRTY → SAVING → CLEAN`; failure: `SAVING → SAVE_FAILED → SAVING` on retry.  
Project: `CLOSED → OPENING → OPEN`; invalid manifest: `OPENING → OPEN_FAILED`.

## Error behavior
- Storage full: show error; never report save success.
- Permission revoked: explain/re-request access; preserve buffer where possible.
- Invalid manifest: explain incompatibility; do not mutate source.
- Rename collision: ask for another name or explicit replacement.
- Invalid path: reject.
- Interrupted save: previous valid file remains readable.

## Acceptance scenarios

### PROJ-AT-001 — Create project
**Given** the Projects screen is open  
**When** the user submits a valid project name  
**Then** a project with unique ID and valid manifest appears in the list.

### PROJ-AT-002 — Reject empty name
**Given** the create dialog is open  
**When** an empty or whitespace-only name is submitted  
**Then** no project is created and validation is shown.

### PROJ-AT-003 — Persist after restart
**Given** a project has saved source files  
**When** the app restarts  
**Then** project metadata and saved file contents remain available.

### PROJ-AT-004 — Atomic save failure
**Given** a valid saved file exists  
**When** a new save fails during write  
**Then** the old valid file remains readable and save failure is reported.

### PROJ-AT-005 — Path traversal
**Given** a relative path resolves outside project root  
**When** a file operation is attempted  
**Then** it is rejected and no external file is changed.

### PROJ-AT-006 — Dirty close
**Given** an editor document has unsaved changes  
**When** the user closes/replaces it  
**Then** Save, Discard and Cancel choices are offered.

## Test plan
Unit: validators/state transitions. Integration: DB persistence and atomic file save failure. UI: CRUD and dirty-close. Security: traversal and malformed manifest. Regression: app restart and permission changes.

## Open questions (Resolved for v1.0)
- PROJ-OQ-001: **Resolved (2026-12-14)** — MVP uses app-private storage (`core/db` + app-private workspace); user-facing external export/import uses ZIP archives (MI-023). Full SAF folder workspace is deferred post-MVP.
- PROJ-OQ-002: **Resolved** — ZIP import/export implemented in MI-023 (P1).
- PROJ-OQ-003: **Resolved (2026-12-14)** — Archive/project limits aligned with MI-150 `ZipLimits`: max 500 files, max 2 MiB per file, max 20 MiB total archive, max path depth 12.

## Traceability
PROJ-FR-001/002 → MI-020/021; PROJ-FR-003/004 → MI-021; PROJ-FR-005/008 → MI-022; PROJ-FR-006/009 → MI-021; PROJ-FR-007/012 → MI-031/022; PROJ-FR-010 → MI-020/021; PROJ-FR-011 → MI-020/023.

## Change history
- **1.0 (2026-12-14):** Resolved PROJ-OQ-001 and PROJ-OQ-003; status promoted `DRAFT → APPROVED`.
