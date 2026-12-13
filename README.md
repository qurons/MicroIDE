# MicroIDE

Android (keyin iOS) uchun mikrokontroller dasturlash muhiti: loyiha boshqaruvi, C/C++ editor, cloud build,
USB orqali firmware upload va Serial Monitor.

## Hujjatlar

| Hujjat | Mazmun |
|---|---|
| [MicroIDE_Professional_Project_Plan.md](MicroIDE_Professional_Project_Plan.md) | Mahsulot rejasi (PROJECT_PLAN) |
| [TAD.md](TAD.md) | Texnik arxitektura |
| [TASK_BACKLOG.md](TASK_BACKLOG.md) | Epic → Task → Acceptance criteria |
| [SDD_GUIDE.md](SDD_GUIDE.md), [MicroIDE_SDD_Pack/](MicroIDE_SDD_Pack/) | Spec-driven development, spec'lar |
| [docs/adr/](docs/adr/) | Architecture Decision Records |
| [docs/VERSION_POLICY.md](docs/VERSION_POLICY.md) | Dependency/version qoidalari |
| [docs/PROGRESS.md](docs/PROGRESS.md) | Task holati |
| [CONTRIBUTING.md](CONTRIBUTING.md) | Branch, commit, PR qoidalari |

## Tuzilish

```text
mobile/        Kotlin Multiplatform + Compose Multiplatform (androidApp, shared, core/common, iosApp)
backend/       Spring Boot 4 modular monolith (Java 21)
build-worker/  izolyatsiyalangan Arduino CLI build worker (MI-111 dan boshlab)
infra/         lokal dev infratuzilma
docs/          ADR va siyosatlar
```

## Tez start

Talablar: JDK 21 (backend toolchain), JDK 17+ (Gradle uchun), Android SDK 36.

```bash
# Mobile: testlar + debug APK
cd mobile
./gradlew :core:common:testAndroidHostTest :shared:testAndroidHostTest :androidApp:assembleDebug
./gradlew :androidApp:installDebug        # ulangan qurilma/emulatorga

# Backend: testlar va lokal ishga tushirish (http://localhost:8080)
cd backend
./gradlew test
./gradlew bootRun
curl http://localhost:8080/actuator/health
curl http://localhost:8080/api/v1/system/info
```
