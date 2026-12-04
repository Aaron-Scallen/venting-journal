pluginManagement {
    repositories {
        // On GitHub's builders, Google's mirror of Maven Central avoids Maven Central's 429 rate limits.
        if (System.getenv("CI") != null) maven("https://maven-central.storage-download.googleapis.com/maven2/")
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    plugins {
        id("org.jetbrains.kotlin.jvm") version "2.2.21"
        id("org.jetbrains.kotlin.plugin.serialization") version "2.2.21"
        id("com.android.application") version "8.13.0"
        id("org.jetbrains.kotlin.android") version "2.2.21"
        id("org.jetbrains.kotlin.plugin.compose") version "2.2.21"
        id("com.google.devtools.ksp") version "2.2.21-2.0.5"
    }
}
dependencyResolutionManagement {
    repositories {
        if (System.getenv("CI") != null) maven("https://maven-central.storage-download.googleapis.com/maven2/")
        google()
        mavenCentral()
    }
}
rootProject.name = "venting-journal"
include(":core")
if (System.getenv("SKIP_ANDROID") == null) include(":app")
