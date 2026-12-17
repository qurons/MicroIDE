# Offline toolchain packaging (on-device compilation)

The app can compile sketches on the phone without the cloud build service
(`LocalBuildOrchestrator` in `feature/buildflow`). The Kotlin side — sketch
preprocessing, build recipes, core caching, ELF → ESP image conversion,
partition table generation, size reporting and uploading — is in the repo.
**The compiler binaries are not**, and cannot be written as source code. This
document describes exactly what has to be built and dropped into the project.

Until a toolchain package is present, the Build screen's **Offline** toggle
reports `Toolchain for <platform> is not installed` and the cloud build keeps
working as before.

## 1. Where things go

| What | Where in the repo | Where on the device |
|---|---|---|
| Executables (gcc, cc1, cc1plus, as, ld, ar, objcopy, size, collect2, lto-wrapper) | `mobile/androidApp/src/main/jniLibs/arm64-v8a/lib<name>.so` | `applicationInfo.nativeLibraryDir` (read-only, executable) |
| `toolchain.json` manifest | `mobile/androidApp/src/main/assets/toolchains/<id>/toolchain.json` | read from assets |
| Data package (headers, libc, libgcc, ld scripts, Arduino core, ESP-IDF libs) | `mobile/androidApp/src/main/assets/toolchains/<id>/package.zip` **or** downloaded (see §5) | extracted to `noBackupFilesDir/toolchains/<id>/` |

`<id>` is `BoardPlatform.toolchainId`: `avr`, `esp32`, `esp32s3`, `esp32c3`,
`esp8266`.

### Why executables must be `lib*.so`

Since Android 10 (targetSdk ≥ 29) an app cannot `exec()` a file it wrote to its
own data directory (W^X). The only app-owned executable location is the native
library directory, which the installer fills from `jniLibs/`. Therefore every
binary is renamed to `lib<something>.so`, shipped in `jniLibs/arm64-v8a/`, and
`AndroidToolchainManager` symlinks it to the path gcc expects inside the
extracted tree (e.g. `bin/avr-gcc → <nativeLibraryDir>/libavr_gcc.so`).
`androidApp/build.gradle.kts` already sets `jniLibs.useLegacyPackaging = true`
so the files are extracted to disk on install.

## 2. `toolchain.json`

```json
{
  "platform": "avr",
  "version": "avr-gcc-7.3.0-static+arduino-avr-1.8.6",
  "core": "hardware/arduino-avr",
  "sdk": null,
  "tools": {
    "gcc": "bin/avr-gcc", "g++": "bin/avr-g++", "ar": "bin/avr-gcc-ar",
    "objcopy": "bin/avr-objcopy", "size": "bin/avr-size"
  },
  "executables": {
    "bin/avr-gcc": "libavr_gcc.so",
    "bin/avr-g++": "libavr_gxx.so",
    "bin/avr-gcc-ar": "libavr_gcc_ar.so",
    "bin/avr-objcopy": "libavr_objcopy.so",
    "bin/avr-size": "libavr_size.so",
    "avr/bin/as": "libavr_as.so",
    "avr/bin/ld": "libavr_ld.so",
    "avr/bin/ar": "libavr_ar.so",
    "libexec/gcc/avr/7.3.0/cc1": "libavr_cc1.so",
    "libexec/gcc/avr/7.3.0/cc1plus": "libavr_cc1plus.so",
    "libexec/gcc/avr/7.3.0/collect2": "libavr_collect2.so"
  },
  "env": { "GCC_EXEC_PREFIX": "${ROOT}/lib/gcc/" },
  "features": [],
  "packageSha256": "<sha-256 of package.zip, hex>"
}
```

* `version` is the install stamp: change it to force re-extraction after an
  app update.
* `${ROOT}` is replaced with the extracted package root.
* `core` is the Arduino core directory inside the package (`cores/`,
  `variants/`, `libraries/`, and for ESP32 `tools/partitions/default.csv` +
  `boot_app0.bin`).
* `sdk` (ESP32 only) is the precompiled ESP-IDF directory for that chip, i.e.
  the content of `esp32-arduino-libs/<mcu>` (`flags/`, `include/`, `lib/`,
  `ld/`, `bin/bootloader_*.elf|bin`, `qio_qspi/` …).
* `packageSha256`: hash of `package.zip`. Required in practice when the
  package is downloaded (§5): a download whose hash does not match is
  deleted, and an already downloaded package that no longer matches (older
  app version) is fetched again. Bundled assets are covered by the APK
  signature and are not re-hashed.
* `features`: add `"lto"` only if the gcc build can load `liblto_plugin`
  (see §3). Without it the AVR recipe compiles without `-flto`, which costs a
  few hundred bytes of flash but works with a fully static gcc.

`GCC_EXEC_PREFIX` is required: gcc locates `cc1`/`as` relative to its own
path, but it resolves symlinks first, so without the variable it would look
inside `nativeLibraryDir`.

## 3. Building the binaries

Requirements for every executable:

1. **aarch64 (arm64-v8a), statically linked against musl.** Android's bionic
   libc cannot run glibc-linked binaries; a static musl build has no loader
   dependency. Build with a `aarch64-linux-musl` cross toolchain
   (e.g. `musl-cross-make`) as the *host* compiler (Canadian cross:
   `--build=x86_64-linux-gnu --host=aarch64-linux-musl --target=<target>`).
2. `LDFLAGS=-static`, `--disable-nls`, `--disable-plugin` (unless you also
   ship `liblto_plugin.so` as a real shared library and enable `lto`).
3. Keep the binaries small: `--disable-libssp`, strip with
   `aarch64-linux-musl-strip`.

| Toolchain id | Target | Upstream to match |
|---|---|---|
| `avr` | `avr` | Arduino's `avr-gcc 7.3.0-atmel3.6.1-arduino7` + `arduino:avr 1.8.6` core |
| `esp32`, `esp32s3` | `xtensa-esp32-elf`, `xtensa-esp32s3-elf` | Espressif `crosstool-NG` release used by arduino-esp32 3.x (`esp-14.2.0_20241119` or whatever the pinned core uses) |
| `esp32c3` | `riscv32-esp-elf` | same Espressif crosstool-NG release |
| `esp8266` | `xtensa-lx106-elf` | `esp-quick-toolchain` gcc 10.3 used by `esp8266:esp8266 3.1.2` |

For `esp8266` set `"core"` to the extracted `esp8266:esp8266` core and either
leave `"sdk"` null (the recipe uses `<core>/tools/sdk`) or point it there. The
core must contain `bootloaders/eboot/eboot.elf` and
`tools/sdk/ld/eagle.app.v6.common.ld.h`; the image is built in Kotlin
(`Esp8266Image.kt`, port of `elf2bin.py`) and flashed at 0x0, so no Python is
needed. The recipe uses the core's defaults: NONOS SDK 2.2.x 190703, lwIP v2
low memory, 32 KB IRAM / 32 KB cache, vtables in flash, and the flash layout
`4M2M` (NodeMCU) or `1M64` (Generic module). A board option `eesz` selects another
layout.

Notes for the Xtensa toolchains: Espressif's current releases use
*dynconfig* (`libxtensa-*.so` loaded at runtime for the chip). A static build
cannot `dlopen`, so build crosstool-NG with the overlay compiled in
(one toolchain per chip, `--with-xtensa-dynconfig=no` / using the
`xtensa-overlays` for `esp32` and `esp32s3` respectively).

The ESP32 package does **not** need `esptool` or Python: image conversion
(`elf2image`), the partition table (`gen_esp32part`) and flashing are
implemented in Kotlin (`EspImage.kt`, `EspSerialUploader.kt`).

## 4. Package layout (`package.zip`)

```
package.zip
├── bin/                      # empty placeholders are fine; real files come from symlinks
├── lib/gcc/<target>/<ver>/   # libgcc.a, crt*.o, specs, include/
├── libexec/gcc/<target>/<ver>/
├── <target>/                 # sysroot: include/, lib/ (avr-libc / newlib), bin/ placeholders
├── hardware/arduino-avr/     # = "core" for avr
└── esp32-arduino-libs/esp32/ # = "sdk" for esp32 (ESP32 packages only)
```

Paths listed under `executables` are created as symlinks after extraction;
anything at those paths inside the zip is replaced. Entries with `..` are
rejected (zip-slip check).

Approximate sizes (compressed): AVR ≈ 25–35 MB, each ESP32 variant ≈
120–200 MB (most of it is the precompiled ESP-IDF). That is why the ESP
packages are better downloaded than bundled.

## 5. Option B: download on first use

Executables always ship in the APK, but the large data packages can be fetched
on first use. Build the app with

```
./gradlew :androidApp:assembleRelease -PtoolchainBaseUrl=https://example.com/microide/toolchains
```

The app then downloads `<base>/<id>.zip` into
`noBackupFilesDir/toolchain-downloads/` (resumable `.part` file) the first
time an offline build is started for that platform, or when
`AndroidToolchainManager.download()` is called (e.g. from a Wi-Fi-only
settings action). After that, builds work fully offline. Host the zips over
HTTPS. Each download is checked against `packageSha256` from the bundled manifest. Only `https://`
URLs are accepted, and an interrupted download resumes with an HTTP `Range`
request.

## 6. Verifying a package

1. Install the APK on an arm64 device (Android 10+).
2. Build screen → **Offline** → choose *Arduino Uno* → build the Blink sketch.
3. The first build extracts the package and compiles the core (cached in
   `noBackupFilesDir/core-cache/`), subsequent builds compile only the sketch.
4. A failure at the *Toolchain* stage prints `gcc --version` output; an
   `exit 126/127` or `not found` there almost always means a dynamically linked
   binary or a missing `GCC_EXEC_PREFIX`.

## 7. What is still missing

* Real toolchain binaries and packages (this document).
* The ESP8266 and ESP32 recipes follow `platform.txt` but have only been
  checked against fakes. Verify them against a real toolchain build.
* Hardware validation of the AVR (STK500v1/v2, AVR109) and esptool uploaders
  on real boards; they are tested against protocol-level fakes only.
