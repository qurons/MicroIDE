# iosApp (skeleton)

iOS ikkinchi bosqich (ADR-0001). Bu papkada faqat SwiftUI entry point bor; Xcode project (`iosApp.xcodeproj`)
macOS'da yaratilishi kerak — Windows'da Xcode project'ni yaratib ham, tekshirib ham bo'lmaydi.

macOS'da sozlash:

1. Xcode → New Project → iOS App, nomi `iosApp`, shu papkaga saqlang; `iOSApp.swift` va `ContentView.swift`ni
   qo'shing.
2. Build Phases → New Run Script Phase (Compile Sources'dan oldin):

   ```sh
   cd "$SRCROOT/.."
   ./gradlew :shared:embedAndSignAppleFrameworkForXcode
   ```

3. Build Settings → Framework Search Paths:
   `$(SRCROOT)/../shared/build/xcode-frameworks/$(CONFIGURATION)/$(SDK_NAME)`;
   Other Linker Flags: `-framework MicroIdeShared`.
4. Info.plist'da `CADisableMinimumFrameDurationOnPhone = YES` (Compose 120Hz uchun).

USB firmware upload iOS'da real qurilmada tasdiqlanmaguncha e'lon qilinmaydi (MI-162).
