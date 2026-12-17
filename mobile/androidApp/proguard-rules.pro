# MicroIDE release rules. Add library-specific keep rules here with a comment explaining why.

# Sora Editor (LGPL-2.1, ADR-0006): keep the library un-obfuscated and separable so users can replace it
# with a modified version, as LGPL §6 requires. The AAR ships no consumer rules of its own.
-keep class io.github.rosemoe.sora.** { *; }
-keepnames class io.github.rosemoe.sora.**
# Sora 0.24.7 references kotlin.Cloneable$DefaultImpls (absent from kotlin-stdlib 2.4.x) from
# ShareableData$DefaultImpls.clone; unreachable at runtime on Android.
-dontwarn kotlin.Cloneable$DefaultImpls

# Ktor + kotlinx.serialization safety in R8 release builds (APK / Play Store AAB)
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keep,includedescriptorclasses class com.microide.**$$serializer { *; }
-keepclassmembers class com.microide.** {
    *** Companion;
}
-keepclasseswithmembers class com.microide.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-dontwarn org.slf4j.**
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# usb-serial-for-android drivers are looked up through the prober tables.
-keep class com.hoho.android.usbserial.driver.** { *; }
