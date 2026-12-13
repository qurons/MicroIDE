# MicroIDE — Spec-Driven Development Guide

**Version:** 1.0 | **Date:** 2026-12-13 | **Status:** Proposed standard

## 1. Maqsad

MicroIDE’da production kod yozilishidan oldin feature xatti-harakati tekshiriladigan specification bilan belgilanadi. AI coding modellari implementation’ni tasdiqlangan spec asosida bajaradi. Specification, task, test va kod o‘zaro bog‘langan bo‘lishi shart.

**Asosiy qoida:** `APPROVED` specification bo‘lmasa, production implementation boshlanmaydi. Technical spike/PoC bundan mustasno, lekin u production feature hisoblanmaydi.

## 2. Hujjatlar ierarxiyasi

- `PROJECT_PLAN.md` — mahsulot maqsadi, scope va roadmap.
- `TAD.md` — tizim arxitekturasi, texnologiya va boundary’lar.
- `specs/` — har bir feature uchun aniq xatti-harakat, API/data contract, error va acceptance scenarios.
- `TASK_BACKLOG.md` — implementation task’lari; har biri spec ID’ga bog‘lanadi.
- Tests — requirement ID’larni tekshiradi.
- Code — approved spec’ni amalga oshiradi.

Hujjatlar ziddiyat qilsa, taxmin qilmang: Change Request oching.

## 3. Repository tuzilishi

```text
microide/
  PROJECT_PLAN.md
  TAD.md
  TASK_BACKLOG.md
  SDD_GUIDE.md
  specs/
    _index.md
    001-project-management/spec.md
    002-code-editor/spec.md
    004-cloud-build/spec.md
    005-usb-device-serial/spec.md
  templates/
    FEATURE_SPEC_TEMPLATE.md
    API_SPEC_TEMPLATE.md
    DATA_CONTRACT_TEMPLATE.md
    TEST_PLAN_TEMPLATE.md
    CHANGE_REQUEST_TEMPLATE.md
  governance/
    SPEC_REVIEW_CHECKLIST.md
    DEFINITION_OF_READY.md
    TRACEABILITY_MATRIX.md
  mobile/
  backend/
  build-worker/
  infra/
```

## 4. Feature lifecycle

`DRAFT → REVIEW → APPROVED → TASKED → IMPLEMENTING → VERIFICATION → ACCEPTED → RELEASED`

Qo‘shimcha statuslar: `BLOCKED`, `CHANGES_REQUESTED`, `DEPRECATED`.

Faqat `APPROVED` spec production implementation uchun tayyor.

## 5. Har bir feature specification tarkibi

1. Metadata: ID, version, status, owner, related tasks.
2. Problem statement.
3. Goals va non-goals.
4. Actors va preconditions.
5. User stories.
6. Functional requirements — unikal ID bilan.
7. Business rules.
8. State transitions.
9. UI/API/data contracts.
10. Error behavior.
11. Security/privacy.
12. Accessibility va UX states.
13. Given/When/Then acceptance scenarios.
14. Test requirements.
15. Dependencies, assumptions va open questions.
16. Traceability va change history.

Requirement’lar bitta ma’noli, observable va test qilinadigan bo‘lsin. “Tez ishlasin” o‘rniga o‘lchanadigan mezon yozilsin.

## 6. AI coding protokoli

AI modelga quyidagilar beriladi:
- Ushbu SDD guide.
- Tegishli feature spec.
- TAD’ning tegishli bo‘limlari.
- Task ID va scope.
- API/data contract.
- Test plan.
- Repository’dagi mavjud kod.

AI ketma-ketligi:
1. Spec’ni o‘qib qisqacha sharhlaydi.
2. Ambiguity yoki contradiction topsa kod yozmaydi, savol beradi.
3. Implementation plan beradi.
4. Faqat tasdiqlangan scope’da kod yozadi.
5. Requirement ID’lar bo‘yicha test qo‘shadi.
6. Testlarni ishga tushiradi.
7. Requirement → code → test traceability report beradi.
8. Spec’dan og‘ishlarni yashirmasdan bildiradi.

### Standart AI prompt

```text
You are implementing MicroIDE under Spec-Driven Development.

Read SDD_GUIDE.md, the assigned APPROVED feature spec, relevant TAD
sections, the linked task, and related API/data contracts before coding.

Treat approved specifications as the source of truth.
Do not invent missing behavior, API fields, dependency versions, or
platform capabilities. If requirements are ambiguous or conflict,
stop and ask questions.
Do not expand scope or refactor unrelated code.
Map every implemented requirement ID to code and automated tests.
Add negative, boundary, and failure-path tests.
Run relevant tests and report actual results only.
If implementation requires a spec change, propose a Change Request;
do not silently change the spec.

Before coding, return: spec summary, requirement IDs in scope,
ambiguities/risks, implementation plan, planned tests.
After coding, return: requirement-to-code/test traceability, files
changed, commands and actual test results, deviations, limitations.
```

## 7. Review va approval

Review checklist:
- Goals/non-goals aniq.
- Har bir requirement tekshiriladi.
- Edge/error states mavjud.
- API/data contract yetarli.
- Security/privacy ko‘rib chiqilgan.
- Acceptance scenarios bor.
- Open question’lar blocker emas yoki egasi belgilangan.

Security-sensitive build, auth va USB talablarini alohida review qiling.

## 8. Change management

Approved spec o‘zgarsa:
1. Change Request yarating.
2. Sabab va user impact’ni yozing.
3. TAD/API/data/test ta’sirini aniqlang.
4. Spec version’ni oshiring.
5. Acceptance tests’ni yangilang.
6. Bog‘liq task’larni qayta baholang.
7. Review/approval’ni takrorlang.

Implementation spec’dan farq qilsa, spec’ni kodga moslab jimgina o‘zgartirmang. Avval bu bugmi yoki talab o‘zgarishimi aniqlang.

## 9. Traceability

Har bir requirement quyidagilarga bog‘lanadi:
- Feature spec ID.
- Task ID.
- API/data contract.
- Automated test ID.
- PR/commit.
- Verification status.

| Requirement | Task | Test | Status |
|---|---|---|---|
| PROJ-FR-001 | MI-020 | ProjectCreateUseCaseTest | TODO |
| PROJ-FR-006 | MI-021 | ProjectAtomicSaveTest | TODO |
| BUILD-FR-003 | MI-114 | BuildIdempotencyIT | TODO |

## 10. Definition of Ready

Task tayyor, agar:
- Linked spec `APPROVED`.
- Requirement ID va acceptance criteria aniq.
- Dependencies hal qilingan.
- API/data contract kelishilgan.
- Test plan mavjud.
- Open question blocker emas.
- Scope aniq va kichik.

## 11. Definition of Done

Task tugagan, agar:
- Acceptance criteria bajarilgan.
- Har bir requirement code va test bilan traceable.
- Unit/integration/UI testlar o‘tgan.
- Negative/edge case’lar tekshirilgan.
- Security/privacy talablar bajarilgan.
- Hujjatlar yangilangan.
- PR review qilingan.
- Known limitations qayd etilgan.

## 12. CI quality gates

Bosqichma-bosqich quyidagilarni avtomatlashtiring:
- Markdown lint va broken-link check.
- Spec ID uniqueness.
- Task’larda spec reference mavjudligi.
- OpenAPI validation.
- Tests, static analysis va security scan.
- Release oldidan traceability completeness.

CI format va test bajarilishini tekshiradi; requirement mazmunining to‘g‘riligini inson review qiladi.

## 13. MicroIDE uchun SDD ustuvor feature’lar

1. Project file persistence/import/export.
2. Code editor contract.
3. Board catalog va version pinning.
4. Cloud build API/state machine.
5. Build worker isolation.
6. Android USB permission/transport.
7. ESP32-S3 firmware upload.
8. Authentication va ownership.

**Yakuniy jarayon:** specification → review → approval → task → implementation → verification → acceptance.
