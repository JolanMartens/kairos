pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }

    plugins {
        // Android Gradle Plugin
        id("com.android.application") version "9.3.2"
        id("com.android.library") version "9.3.2"

        // KSP
        id("com.google.devtools.ksp") version "2.3.11"
        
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
