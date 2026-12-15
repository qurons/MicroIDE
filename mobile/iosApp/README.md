# MicroIDE iOS App (`iosApp`)

Native SwiftUI host embedding the Kotlin Multiplatform + Compose Multiplatform `MicroIdeShared.framework` with:
- Obsidian Studio Dark + Light UI with live status-bar `.preferredColorScheme` sync
- Native iOS Keychain (`IosKeychainTokenStore`), `NSUserDefaults` (`IosPreferences`), SQLDelight (`NativeSqliteDriver`), and `NSFileManager` atomic disk storage (`IosDiskProjectFileStore`)
- `AppIcon-1024.png` (Obsidian Chip + `</>`) and Obsidian Launch Screen (`#0B101A`)
- UZ / RU / EN multi-language UI and User Profile

## Build & Run in Xcode

1. Open `mobile/iosApp/iosApp.xcodeproj` in Xcode (or regenerate from `project.yml` via `xcodegen generate`).
2. Select an iPhone / iPad Simulator (or your signed Apple Developer Team for a real device).
3. Press **Run (⌘R)** — the pre-build script automatically invokes `./gradlew :shared:embedAndSignAppleFrameworkForXcode`.

## CLI Build (iOS Simulator)

```bash
cd mobile/iosApp
xcodebuild -project iosApp.xcodeproj -scheme MicroIDE \
  -destination 'platform=iOS Simulator,name=iPhone 18 Pro' \
  -configuration Debug build
```

To point at a production HTTPS backend:
```bash
xcodebuild -project iosApp.xcodeproj -scheme MicroIDE \
  -configuration Release \
  MICROIDE_BACKEND_BASE_URL=https://api.microide.uz/api/v1 build
```

> Note: Direct USB-C / Lightning firmware flashing is not available on standard iOS without MFi hardware; iOS uses Cloud Build, Code Editor, File Explorer, Boards, Libraries, and Sync.
