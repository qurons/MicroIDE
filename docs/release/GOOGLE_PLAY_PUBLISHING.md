# MicroIDE — Google Play Store'ga Joylashtirish Qo'llanmasi va Tayyor Matnlar

Ushbu hujjatda **MicroIDE** Android ilovasini Google Play Console'ga joylashtirish uchun barcha bosqichlar hamda har bir maydonga to'g'ridan-to'g'ri nusxalab qo'yiladigan (**O'zbek**, **English**, **Русский**) matnlar alohida bo'limlarga ajratilgan.

---

## 0. Muhim texnik ma'lumotlar (Play Console uchun)

| Maydon | Qiymat |
|---|---|
| **Application ID (Package Name)** | `com.microide.android` *(Diqqat: Play Console'ga bir marta yuklangach o'zgartirib bo'lmaydi! Agar `uz.mosin.microide` qilmoqchi bo'lsangiz, birinchi AAB yuklashdan OLDIN o'zgartiring.)* |
| **Target SDK / Min SDK** | `targetSdk = 36` (Android 16) · `minSdk = 26` (Android 8.0+) |
| **Release formati** | Signed Android App Bundle (`.aab`) |
| **App turi / Narxi** | App (Ilova) · **Free (Bepul)** · **Reklama yo'q (No Ads)** |
| **Kategoriya** | **Tools** (yoki **Education** / **Productivity**) |
| **Privacy Policy URL** | `https://microide.mosin.uz/privacy` |
| **Account Deletion Web URL** | `https://microide.mosin.uz/account-deletion` |
| **Website / Support URL** | `https://microide.mosin.uz/` |
| **Support Email** | `support@mosin.uz` *(yoki Play Console'dagi haqiqiy ishlaydigan emailingiz)* |

---

## 1. Upload Keystore yaratish va imzolangan `.aab` yig'ish

Google Play faqat imzolangan `.aab` faylini qabul qiladi. Keystore faylini **hech qachon Git'ga qo'shmang** — uni xavfsiz joyda (masalan `~/microide-release-keystore/` + shaxsiy zaxira nusxa) saqlang.

### 1.1. Keystore yaratish (faqat 1 marta)
```bash
mkdir -p ~/microide-release-keystore
keytool -genkeypair -v \
  -keystore ~/microide-release-keystore/microide-upload.jks \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -alias microide-upload
```

### 1.2. Imzolangan Release `.aab` yig'ish
```bash
cd /Users/kuranbay/Projects/MicroIDE/mobile

export MICROIDE_KEYSTORE_PATH="$HOME/microide-release-keystore/microide-upload.jks"
export MICROIDE_KEYSTORE_PASSWORD="<keystore-paroli>"
export MICROIDE_KEY_ALIAS="microide-upload"
export MICROIDE_KEY_PASSWORD="<kalit-paroli>"

./gradlew :androidApp:bundleRelease -PbackendBaseUrl=https://microide.mosin.uz/api/v1 --no-daemon
```
Tayyor fayl yo'li:
`mobile/androidApp/build/outputs/bundle/release/androidApp-release.aab`

---

## 2. Store Listing (Do'kon sahifasi) — Tayyor matnlar

### 2.1. O'zbek tili (`uz` — O'zbekcha)

**App name (Ilova nomi — max 30 belgi):**
```text
MicroIDE: Arduino & ESP32 IDE
```

**Short description (Qisqa tavsif — max 80 belgi):**
```text
Android'da C/C++ kod yozing, bulutda Arduino/ESP32 kompilatsiya va Serial Monitor
```

**Full description (To'liq tavsif — max 4000 belgi):**
```text
MicroIDE — Android telefoningiz yoki planshetingizda Arduino va ESP32 mikrokontrollerlari bilan ishlash uchun mo'ljallangan zamonaviy, tez va oflayn-birinchi (offline-first) mobil dasturlash muhiti.

ASOSIY IMKONIYATLAR

• Professional C/C++ kod muharriri
  Sintaksis yoritish, qator raqamlari, avtomatik indent, qavslarni moslashtirish, qidirish/almashtirish va undo/redo bilan qulay mobil tahrirlash.

• Loyiha va fayllar boshqaruvi (Oflayn)
  Telefonda loyihalar yaratish, shablonlardan boshlash (Blink, SerialEcho, ESP32-S3 Starter), papka va fayllarni boshqarish hamda loyihalarni ZIP formatida eksport/import qilish.

• Bulutli kompilatsiya (Cloud Build)
  Arduino Uno R3 (AVR) va ESP32-S3 kabi platalar uchun haqiqiy arduino-cli bulut serverida C/C++ kodni kompilatsiya qilish, jonli kompilyator loglarini ko'rish va tayyor .hex/.bin firmware faylini yuklab olish.

• Plata va kutubxonalar katalogi
  Board FQBN sozlamalari, versiyaga bog'langan (lockfile) kutubxonalar boshqaruvi va oflayn kesh qo'llab-quvvatlovi.

• USB OTG Serial Monitor va Firmware Upload (Preview)
  USB-C OTG orqali ulangan CDC ACM qurilmalarni aniqlash, baud tezligini tanlash, jonli ASCII/HEX loglarni kuzatish va yuborish. (Eslatma: jismoniy USB OTG orqali flesh qilish qurilma va kabelga bog'liq holda preview bosqichida.)

• Bulut sinxronizatsiyasi va versiyalar tarixi (Ixtiyoriy)
  Hisob yaratmasdan ham to'liq oflayn ishlashingiz mumkin. Ro'yxatdan o'tsangiz, loyihalaringizni xavfsiz HTTPS (TLS 1.3) orqali bulutda sinxronlash va oldingi versiyalarni nusxa sifatida tiklash mumkin.

• Zamonaviy Obsidian Studio dizayni
  Qorong'i (Dark) va Yorug' (Light) rejimlar, O'zbek / Rus / Ingliz tillari hamda telefon va planshetlarga moslashuvchan interfeys.

MAXFIYLIK VA XAVFSIZLIK
• Reklama va yashirin trekerlar yo'q.
• Barcha tarmoq aloqasi faqat shifrlangan HTTPS orqali amalga oshiriladi.
• Kirish tokenlari Android Keystore (AES-256-GCM) ichida xavfsiz saqlanadi.
• Hisob va barcha bulut ma'lumotlarini istalgan vaqtda ilova ichidan yoki veb-portal orqali bir bosishda o'chirish mumkin.
```

---

### 2.2. English (`en-US` — Default Store Language tavsiya etiladi)

**App name (max 30 chars):**
```text
MicroIDE: Arduino & ESP32 IDE
```

**Short description (max 80 chars):**
```text
Mobile C/C++ IDE for Arduino & ESP32 with Cloud Build, Libraries & Serial Monitor
```

**Full description (max 4000 chars):**
```text
MicroIDE is a fast, modern, offline-first mobile IDE built for writing, managing, and compiling Arduino and ESP32 microcontroller firmware directly from your Android phone or tablet.

KEY FEATURES

• Mobile C/C++ Code Editor
  Syntax highlighting, line numbers, auto-indent, bracket matching, find & replace, and undo/redo tailored for touch screens.

• Offline-First Project & File Explorer
  Create multi-file projects, start from ready templates (Blink, SerialEcho, ESP32-S3 Starter), organize folders, and import/export ZIP archives safely.

• Real Cloud Firmware Compilation
  Compile C/C++ sketches for Arduino Uno R3 (AVR) and ESP32-S3 on a real arduino-cli cloud build backend, inspect live compiler logs, and download verified .hex / .bin firmware artifacts.

• Board & Library Manager
  Browse board definitions and options, resolve transitive library dependencies with lockfiles, and access cached catalogs offline.

• USB OTG Serial Monitor & Uploader (Preview)
  Inspect USB OTG CDC ACM devices, select baud rates, monitor live ASCII/HEX serial streams, and transmit commands. (Hardware USB flashing compatibility varies by Android device/cable and is currently in preview.)

• Optional Cloud Sync & Version History
  Works completely offline without an account. Sign in optionally to sync sketches over HTTPS (TLS 1.3) and restore previous project snapshots as copies.

• Obsidian Studio Design
  High-contrast Dark & Light themes, English / Uzbek / Russian interface, and responsive phone & tablet layouts.

PRIVACY & SECURITY
• Zero ads, zero third-party ad trackers, no data selling.
• HTTPS-only network transport in release builds.
• Tokens encrypted at rest via Android Keystore (AES-256-GCM).
• One-tap permanent account & cloud data deletion in-app and on the web.
```

---

### 2.3. Русский (`ru-RU`)

**App name (макс. 30 символов):**
```text
MicroIDE: Arduino & ESP32 IDE
```

**Short description (макс. 80 символов):**
```text
Мобильная IDE для Arduino и ESP32: редактор C/C++, облачная сборка, Serial
```

**Full description (макс. 4000 символов):**
```text
MicroIDE — современная мобильная среда разработки (offline-first) для создания и облачной компиляции прошивок Arduino и ESP32 прямо на Android-смартфоне или планшете.

ОСНОВНЫЕ ВОЗМОЖНОСТИ

• Редактор кода C/C++
  Подсветка синтаксиса, нумерация строк, автоотступы, поиск и замена, скобки и история изменений (undo/redo).

• Локальные проекты и шаблоны (офлайн)
  Работа без регистрации, готовые шаблоны (Blink, SerialEcho, ESP32-S3 Starter), дерево файлов и безопасный импорт/экспорт ZIP-архивов.

• Облачная компиляция прошивок (Cloud Build)
  Сборка скетчей для Arduino Uno R3 (AVR) и ESP32-S3 на реальном сервере arduino-cli, просмотр логов компилятора и загрузка готовых файлов .hex/.bin.

• Каталог плат и менеджер библиотек
  Настройка параметров плат (FQBN), разрешение зависимостей с lockfile и офлайн-кэш каталога.

• USB OTG Serial Monitor и загрузчик (Preview)
  Обнаружение USB CDC ACM устройств, выбор скорости (baud), просмотр ASCII/HEX логов и отправка команд.

• Облачная синхронизация (по желанию)
  Передача данных по HTTPS (TLS 1.3), история версий проектов, тёмная/светлая тема Obsidian Studio и интерфейс на узбекском, русском и английском языках.

БЕЗОПАСНОСТЬ И ПРИВАТНОСТЬ
• Без рекламы и сторонних трекеров.
• Токены шифруются в Android Keystore (AES-256-GCM).
• Полное удаление аккаунта и облачных данных доступно в приложении и через веб-портал.
```

---

## 3. Release Notes (What's new in this release — v0.1.0)

**Uzbek (`uz`):**
```text
MicroIDE 0.1.0 birinchi reliz:
• C/C++ kod muharriri, loyiha va fayl boshqaruvi, ZIP import/eksport
• Arduino Uno R3 va ESP32-S3 uchun real bulutli kompilatsiya (.hex/.bin)
• Plata va kutubxonalar katalogi hamda oflayn kesh
• USB OTG Serial Monitor (Preview)
• O'zbek, Rus va Ingliz tillari hamda Obsidian Studio Dark/Light mavzusi
```

**English (`en-US`):**
```text
MicroIDE 0.1.0 initial release:
• C/C++ code editor, project & file explorer, ZIP import/export
• Real cloud compilation for Arduino Uno R3 & ESP32-S3 (.hex/.bin)
• Board & library manager with offline cache
• USB OTG Serial Monitor (Preview)
• Obsidian Studio Dark/Light theme and EN/UZ/RU localization
```

**Russian (`ru-RU`):**
```text
Первый релиз MicroIDE 0.1.0:
• Редактор C/C++, файловый менеджер проектов, импорт/экспорт ZIP
• Облачная компиляция для Arduino Uno R3 и ESP32-S3 (.hex/.bin)
• Каталог плат и менеджер библиотек с офлайн-кэшем
• USB OTG Serial Monitor (Preview)
• Тёмная/светлая тема Obsidian Studio и языки EN/UZ/RU
```

---

## 4. Play Console → App Content (Majburiy so'rovnomalar uchun aniq javoblar)

### 4.1. Privacy Policy
- **URL:** `https://microide.mosin.uz/privacy`

### 4.2. App Access (Google Play tekshiruvchisi uchun kirish ma'lumotlari)
- **Tanlang:** `All or some functionality in my app is restricted` (chunki Cloud Build va Cloud Sync login talab qiladi).
- **Oldindan qilinadigan ish:** `https://microide.mosin.uz/` da maxsus test hisobi oching (masalan: `playreviewer@mosin.uz`, kuchli parol bilan — admin bo'lmagan oddiy `USER` hisob).
- **Instructions text (Inglizcha nusxalab qo'ying):**
```text
Core editor, offline project manager, board catalog, and USB Serial Monitor work without sign-in.
To test optional Cloud Build and Cloud Project Sync:
1. Open the "Profile / Account" tab from the bottom navigation dock.
2. Tap "Sign In" and enter the demo credentials provided above.
3. Open "Cloud Build", choose Arduino Uno R3 or ESP32-S3, and tap "Start Build" to compile a starter sketch and inspect live compiler logs.
4. You can also test self-service account deletion from Profile -> Delete Account (please avoid deleting the shared demo reviewer account, or register a fresh test email to verify deletion).
```

### 4.3. Ads
- **Tanlang:** `No, my app does not contain ads`

### 4.4. Content Rating (IARC)
- **Category:** Utility, Productivity, Communication, or Other
- Violence / Sexual / Profanity / Gambling / Controlled substances: **Hammasi `No`**
- Users interact / exchange content publicly? **No** (loyihalar faqat shaxsiy hisobda, ijtimoiy tarmoq/chat yo'q)
- Share physical location? **No**
- Digital purchases? **No**
- Natija: **Everyone / PEGI 3 / 3+**.

### 4.5. Target Audience & Content
- **Target age group:** `13-15`, `16-17`, `18 and over` (yoki faqat `18 and over` / `16+` — bolalarga qaratilgan emas).
- **Could your store listing unintentionally appeal to children?** `No`.

### 4.6. News / COVID-19 / Financial / Health / Government Apps
- Barchasida: **`No`**.

### 4.7. Data Safety (Ma'lumotlar xavfsizligi — eng muhim bo'lim!)
Play Console'da quyidagicha belgilang:
1. **Does your app collect or share any of the required user data types?** → **Yes**
2. **Is all of the user data collected by your app encrypted in transit?** → **Yes** (HTTPS TLS 1.3)
3. **Do you provide a way for users to request that their data is deleted?** → **Yes**
   - **Delete account URL:** `https://microide.mosin.uz/account-deletion`
4. **Collected Data Types (faqat quyidagilarni belgilang):**
   - **Personal info → Name** (Display name / username)
     - Collected: **Yes**, Shared: **No**, Optional: **Yes** (users can use the app offline without signing in)
     - Purpose: **App functionality, Account management**
   - **Personal info → Email address**
     - Collected: **Yes**, Shared: **No**, Optional: **Yes**
     - Purpose: **App functionality, Account management**
   - **Personal info → User IDs** (Account UUID)
     - Collected: **Yes**, Shared: **No**, Optional: **Yes**
     - Purpose: **App functionality, Account management**
   - **Files and docs → Files and docs** (Optional synced C/C++ sketches & firmware artifacts)
     - Collected: **Yes**, Shared: **No**, Optional: **Yes**
     - Purpose: **App functionality**
   - **Boshqa barcha kategoriyalar** (Location, Financial, Health, Messages, Photos/Videos, Audio, Contacts, Device IDs, Advertising): **Belgilanmaydi (`No`)**.

---

## 5. Grafika talablari (Play Console'ga yuklash uchun)

| Rasm | O'lcham | Holati |
|---|---|---|
| **App Icon** | `512 × 512 px` (32-bit PNG, alpha yo'q) | Tayyor: `mobile/androidApp/src/main/ic_launcher-playstore.png` |
| **Feature Graphic (Banner)** | `1024 × 500 px` (PNG/JPEG) | Tayyorlash kerak (Obsidian Studio dark fonda MicroIDE logosi + "Arduino & ESP32 Mobile IDE") |
| **Phone Screenshots** | Kamida 2 ta (tavsiya: 4–6 ta), `1080 × 2400 px` (9:16) | Emulyator yoki real telefondan oling: 1) Home/Workspace, 2) C++ Editor, 3) Cloud Build Logs, 4) Board/Library Catalog, 5) Serial Monitor, 6) Profile Dark/Light |
| **Tablet Screenshots (ixtiyoriy)** | 7" va 10" planshet | Responsive grid ko'rinishi |

---

## 6. Play Store'ga chiqarish ketma-ketligi (Yangi shaxsiy Developer hisoblar uchun)

1. **Google Play Console** (`play.google.com/console`) → **Create app** → `MicroIDE: Arduino & ESP32 IDE`, English (Default), App, Free.
2. **Store presence → Main store listing:** Yuqoridagi `en-US`, `uz`, `ru-RU` matnlarni va ikonka/banner/screenshotlarni yuklang.
3. **Policy → App content:** Yuqoridagi 4-bo'limdagi barcha formalarni to'ldiring (Privacy Policy, App Access demo login, Ads, Content Rating, Data Safety + Account Deletion URL).
4. **Testing → Internal testing:** Imzolangan `androidApp-release.aab` ni yuklang, o'zingizning telefoningizda Play Store orqali o'rnatib **Sign Up → Cloud Build (Uno + ESP32-S3) → Editor → Serial Monitor → Delete Account** oqimini tekshiring.
5. **Testing → Closed testing (Production uchun majburiy talab):**
   - Yangi shaxsiy (Personal) Google Play developer hisoblarida Production'ga ruxsat olish uchun kamida **12 ta tester** **14 kun uzluksiz** Closed Testing track'da qatnashishi kerak.
6. **Production → Create new release:** 14 kunlik Closed Testing yakunlangach, Production'ga yuboring va **Staged Rollout** (`10% → 25% → 50% → 100%`) bilan chiqaring.
