# MicroIDE — ishlash qoidalari

Asosiy jarayon: [SDD_GUIDE.md](SDD_GUIDE.md). `APPROVED` spec bo'lmasa production feature yozilmaydi;
technical spike/PoC bundan mustasno.

## Branch nomlash

```text
<type>/MI-<task-id>-<qisqa-tavsif>
```

| type | qachon |
|---|---|
| `feat` | yangi imkoniyat (approved spec asosida) |
| `fix` | bug tuzatish |
| `spike` | PoC / texnik tadqiqot (production emas) |
| `docs` | faqat hujjat |
| `chore` | build, dependency, CI |
| `refactor` | xatti-harakatni o'zgartirmaydigan qayta tuzish |

Misol: `feat/MI-020-project-domain-model`, `spike/MI-030-editor-poc`.

## Commit convention

[Conventional Commits](https://www.conventionalcommits.org/) + task ID:

```text
feat(mobile/project): add project name validation [MI-020]

PROJ-FR-001, PROJ-BR-001, PROJ-BR-002.
```

Scope'lar: `mobile`, `mobile/<module>`, `backend`, `backend/<module>`, `worker`, `infra`, `docs`.

## Pull request

- `.github/pull_request_template.md` to'ldiriladi.
- Har bir requirement ID kod va test bilan bog'lanadi.
- "Testlar o'tdi" faqat haqiqatda ishga tushirilganda yoziladi.
- Secret, keystore, `.env`, build artifact va firmware fayllari commit qilinmaydi (`.gitignore`).

## Repository tuzilishi

```text
MicroIDEV1/
  docs/adr/            Architecture Decision Records
  docs/VERSION_POLICY.md
  MicroIDE_SDD_Pack/   specs, templates, governance
  mobile/              KMP + Compose Multiplatform ilova
  backend/             Spring Boot modular monolith
  build-worker/        izolyatsiyalangan Arduino CLI worker (MI-111+)
  infra/               lokal dev infratuzilma (docker compose va h.k.)
```
