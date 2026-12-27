pluginManagement {
    repositories {
        google()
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
        maven {
            url = uri("https://gitlab.com/api/v4/projects/26519650/packages/maven")
            content {
                includeGroupByRegex("de\\.connect2x\\.trixnity.*")
            }
        }
        maven { url = uri("https://jitpack.io") }
        maven { url = uri("https://s3.eu-central-1.amazonaws.com/matrix-sdk-android/matrix-sdk-android") }
    }
}

rootProject.name = "MatrixTalk"
include(":shared")
include(":app")
include(":desktop-app")
