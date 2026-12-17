plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

// MI-042fw: backend API base URL. Defaults to production HTTPS (`https://microide.mosin.uz/api/v1`).
// Override with -PbackendBaseUrl=http://10.0.2.2:8080/api/v1 for local emulator development.
val backendBaseUrl = providers.gradleProperty("backendBaseUrl")
    .getOrElse("https://microide.mosin.uz/api/v1")

// Offline build: optional base URL for first-launch download of toolchain data packages (<base>/<id>.zip).
// Empty = only toolchains bundled in assets/toolchains are used.
val toolchainBaseUrl = providers.gradleProperty("toolchainBaseUrl").getOrElse("")

android {
    namespace = "com.microide.android"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "uz.mosin.microide"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("String", "BACKEND_BASE_URL", "\"$backendBaseUrl\"")
        buildConfigField("String", "TOOLCHAIN_BASE_URL", "\"$toolchainBaseUrl\"")
    }

    buildFeatures {
        buildConfig = true
    }

    val releaseKeystorePath = providers.environmentVariable("MICROIDE_KEYSTORE_PATH")
        .orElse(providers.gradleProperty("microide.keystorePath"))
        .orNull
    val releaseKeystorePassword = providers.environmentVariable("MICROIDE_KEYSTORE_PASSWORD")
        .orElse(providers.gradleProperty("microide.keystorePassword"))
        .orNull
    val releaseKeyAlias = providers.environmentVariable("MICROIDE_KEY_ALIAS")
        .orElse(providers.gradleProperty("microide.keyAlias"))
        .orNull
    val releaseKeyPassword = providers.environmentVariable("MICROIDE_KEY_PASSWORD")
        .orElse(providers.gradleProperty("microide.keyPassword"))
        .orNull

    signingConfigs {
        if (!releaseKeystorePath.isNullOrBlank() &&
            !releaseKeystorePassword.isNullOrBlank() &&
            !releaseKeyAlias.isNullOrBlank() &&
            !releaseKeyPassword.isNullOrBlank()
        ) {
            create("release") {
                storeFile = file(releaseKeystorePath)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".debug"
        }
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        // MI-030: release-like (R8, non-debuggable) build that carries the editor benchmark harness.
        create("benchmark") {
            initWith(getByName("release"))
            applicationIdSuffix = ".benchmark"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
            isDebuggable = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        // Toolchain executables ship as lib*.so and must be extracted to nativeLibraryDir to be exec()-able
        // (Android 10+ W^X: files written to app data cannot be executed).
        jniLibs.useLegacyPackaging = true
    }

    androidResources {
        // Toolchain data packages are already compressed zips.
        noCompress += "zip"
    }
}

dependencies {
    implementation(projects.shared)
    implementation(projects.core.db) // MI-042f: platform SQLDelight DriverFactory injected into AppGraph
    implementation(projects.feature.files) // MI-021: Android app-private AtomicDiskProjectFileStore
    implementation(projects.feature.usb) // MI-121: Android USB serial transports for real USB boards
    implementation(projects.feature.buildflow) // Offline build: LocalBuildOrchestrator + AndroidToolchainManager
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)

    // MI-030 editor benchmark harness (benchmark build type only).
    "benchmarkImplementation"(projects.feature.editor)
    "benchmarkImplementation"(libs.compose.foundation)
}
