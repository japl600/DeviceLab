pluginManagement {
    includeBuild("build-logic")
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

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "DeviceLab"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include(":protocol")
include(":core:domain")
include(":core:testing")
include(":simulator")
include(":core:ble")
include(":core:data")
include(":feature:scan")
include(":feature:device")
include(":app")
