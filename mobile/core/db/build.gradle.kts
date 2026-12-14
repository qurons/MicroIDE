plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.sqldelight)
}

kotlin {
    android {
        namespace = "com.microide.core.db"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        withHostTest {}
    }
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(projects.core.common)
            api(libs.sqldelight.runtime) // expose MicroIdeDatabase + SqlDriver to dependents (e.g. feature/sync)
        }
        androidMain.dependencies {
            implementation(libs.sqldelight.android.driver)
        }
        iosMain.dependencies {
            implementation(libs.sqldelight.native.driver)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.sqldelight.sqlite.driver)
        }
    }
}

sqldelight {
    databases {
        create("MicroIdeDatabase") {
            packageName.set("com.microide.core.db")
            // Migrations under src/commonMain/sqldelight/.../migrations/NNN.sqm; schema version = migrations + 1.
        }
    }
}
