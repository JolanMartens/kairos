pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }

    plugins {
        // Android Gradle Plugin
        id("com.android.application") version "9.0.1"
        id("com.android.library") version "9.0.1"

        // Kotlin
        id("org.jetbrains.kotlin.android") version "2.2.21"

        // KSP
        id("com.google.devtools.ksp") version "2.2.21-2.0.5"
        
        // Firebase/Google Services (available, but optionally applied in :app)
        id("com.google.gms.google-services") version "4.5.0"
        id("com.google.firebase.crashlytics") version "3.0.8"
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "switchly"
include(":app")
