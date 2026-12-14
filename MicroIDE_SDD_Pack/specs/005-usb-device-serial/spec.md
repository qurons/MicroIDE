# SPEC-USB-001 — Android USB Device and Serial Session

**Version:** 1.0 | **Status:** APPROVED | **Priority:** P0  
**Tasks:** MI-120–MI-125 | **TAD:** Sections 10, 17, 19

## Problem and goals
Android foydalanuvchisi mos USB serial mikrokontrollerni aniqlashi, permission berishi, serial session ochishi va RX/TX ma’lumotini kuzatishi kerak.

## Non-goals
Har qanday USB qurilmani qo‘llash, iOS USB host’ni Android bilan teng deb hisoblash yoki MVP’da arbitrary firmware upload.

## Functional requirements

| ID | Requirement | Priority |
|---|---|---|
| USB-FR-001 | Android app shall enumerate connected USB devices exposing supported interfaces. | P0 |
| USB-FR-002 | App shall request USB permission before opening a connection. | P0 |
| USB-FR-003 | App shall display device identity and support status before connection. | P0 |
| USB-FR-004 | App shall expose DISCONNECTED, PERMISSION_REQUIRED, CONNECTING, CONNECTED and ERROR states. | P0 |
| USB-FR-005 | App shall close the active session when the USB device is detached. | P0 |
| USB-FR-006 | Serial session shall support configured baud rate and supported framing options. | P0 |
| USB-FR-007 | Serial Monitor shall display incoming data without blocking UI thread. | P0 |
| USB-FR-008 | Serial Monitor shall use a bounded log buffer and backpressure strategy. | P0 |
| USB-FR-009 | App shall show recoverable errors for denied permission or failed connection. | P0 |
| USB-FR-010 | App shall not claim firmware upload support unless board/protocol adapter is validated. | P0 |

## State model
`DISCONNECTED → PERMISSION_REQUIRED → CONNECTING → CONNECTED`  
Denied permission returns to DISCONNECTED. Connection/transport failure enters ERROR. Detach closes resources and returns to DISCONNECTED/ERROR.

## Security and privacy
- USB permission only after user intent.
- Device descriptors treated as untrusted input.
- No automatic firmware upload on connect.
- Serial logs remain local unless user explicitly exports/shares.
- Detach releases interface and connection resources.

## Acceptance scenarios

### USB-AT-001 — Discover
**Given** a supported board is connected via compatible OTG  
**When** user opens Devices  
**Then** device appears with available identity.

### USB-AT-002 — Permission
**Given** device is discovered without permission  
**When** user chooses Connect  
**Then** Android permission flow appears and no serial read occurs before permission.

### USB-AT-003 — Denied
**Given** user denies permission  
**When** result returns  
**Then** app stays disconnected and explains retry.

### USB-AT-004 — Detach
**Given** serial session is connected  
**When** device is unplugged  
**Then** session closes, buffers stop and UI shows disconnected/error.

### USB-AT-005 — Bounded log
**Given** device sends high-volume data  
**When** input exceeds buffer capacity  
**Then** UI remains responsive and documented buffer policy applies.

## Hardware test matrix
Record Android phone/OS, OTG cable, board/revision, USB bridge VID/PID, baud rate, permission, RX/TX, detach recovery and app version.

## Open questions (Resolved for v1.0)
- **USB serial transport:** Framework-only `CdcAcmSerialTransport` for native CDC-ACM (ESP32-S3, Uno R3) with `SerialTransport` port for vendor adapters (`docs/notes/MI-121-serial.md`).
- **Minimum Android API:** API 26 (`android-minSdk = 26`).
- **Initial boards:** ESP32-S3 Dev Module (native USB CDC) and Arduino Uno R3 (`docs/hardware/MI-155-compatibility-matrix.md`).
- **Default log buffer:** 5,000-line bounded ring buffer with drop accounting (`SerialLogBuffer.DEFAULT_MAX_ENTRIES = 5000`).

## Change history
- **1.0 (2026-12-14):** Resolved open questions via MI-121/MI-122/MI-123 PoCs; promoted `DRAFT → APPROVED`.
