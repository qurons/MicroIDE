rootProject.name = "MicroIDE"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

include(":androidApp")
include(":shared")
include(":core:common")
include(":core:db")
include(":feature:editor")
include(":feature:usb")
include(":feature:buildflow")
include(":feature:sync")
include(":feature:files")
include(":feature:catalog")
