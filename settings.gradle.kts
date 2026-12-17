pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // LiveKit's Android SDK (added for the Live AI Video Avatar feature)
        // transitively depends on com.github.davidliu:audioswitch, published
        // via JitPack rather than Maven Central/Google.
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "mistreal_mini"
include(":app")
 