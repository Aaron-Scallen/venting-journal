pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "venting-journal"
include(":core")
if (System.getenv("SKIP_ANDROID") == null) include(":app")
