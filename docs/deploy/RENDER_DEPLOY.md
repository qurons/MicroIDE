# MicroIDE — Render.com'ga Deploy Qilish Yo'riqnomasi

Loyiha ildizida tayyor **`render.yaml`** Blueprint fayli mavjud — Render.com uni o'qib, **PostgreSQL 17** bazasi hamda **MicroIDE Backend + Obsidian Studio Web Admin Console** (`/`, `/admin`) servisini avtomatik **HTTPS** bilan yaratadi.

## 1. Render.com'ga 1 bosishda joylash (Blueprint)

1. [https://dashboard.render.com](https://dashboard.render.com) ga kiring (GitHub orqali).
2. Yuqori o'ngdan **New + → Blueprint** ni bosing.
3. GitHub repozitoriyidan **`qurons/MicroIDE`** (`main` branch) ni tanlang.
4. Render `render.yaml` faylini avtomatik aniqlaydi va quyidagilarni ko'rsatadi:
   - **`microide-db`** — Managed PostgreSQL 17 (`free` plan)
   - **`microide-backend`** — Docker Web Service (`./backend/Dockerfile`, avtomatik generatsiya qilinadigan `MICROIDE_JWT_SECRET`, `/actuator/health/readiness`)
5. **Apply** tugmasini bosing (birinchi Docker build ~2–4 daqiqa oladi).

## 2. Deploydan keyin tekshirish

Deploy `Live` bo'lgach, Render sizga HTTPS manzil beradi (masalan: `https://microide-backend.onrender.com`):

1. **Server tayyorligi:** `https://microide-backend.onrender.com/actuator/health/readiness` → `{"status":"UP"}`
2. **Web Portal va Admin Panel:** `https://microide-backend.onrender.com/admin`
   - **Hisob & Profil → Ro'yxatdan o'tish** orqali birinchi hisobingizni yarating — u avtomatik **`ADMIN`** huquqini oladi!
   - **Umumiy & Admin** bo'limida PostgreSQL 17, foydalanuvchilar va bulut buildlar jonli ko'rinadi.

## 3. Android va iOS ilovani Render serveriga ulash

### Android APK yig'ish (real Render HTTPS API bilan)
```bash
cd mobile
./gradlew :androidApp:assembleDebug -PbackendBaseUrl=https://microide-backend.onrender.com/api/v1
adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
```
*(Release APK uchun `:androidApp:assembleRelease` ishlating — HTTPS bo'lgani uchun Android release xavfsizlik tekshiruvidan to'liq o'tadi.)*

### iOS ilovani Render API ga ulash
```bash
cd mobile/iosApp
xcodebuild -project iosApp.xcodeproj -scheme MicroIDE \
  -configuration Release \
  MICROIDE_BACKEND_BASE_URL=https://microide-backend.onrender.com/api/v1 build
```

## 4. Haqiqiy `arduino-cli` (AVR + ESP32) kompilatsiyaga o'tish

- Free tarif (`512 MB RAM`) da tez va barqaror ishlashi uchun `render.yaml` default ravishda `backend/Dockerfile` + `local-sim` kompilyatoridan foydalanadi.
- Haqiqiy `.hex`/`.bin` C++ firmware yig'ish uchun Render'da `microide-backend` tarifini **Standard (2 GB+ RAM)** ga o'tkazing va `render.yaml` da:
  - `dockerfilePath: ./backend/Dockerfile.worker`
  - `MICROIDE_WORKER_COMPILER: arduino-cli`
  qilib push qiling — Render avtomatik qayta yig'ib ishga tushiradi.
