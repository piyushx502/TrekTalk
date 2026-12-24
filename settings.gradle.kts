pluginManagement {
    includeBuild("build-logic")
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

rootProject.name = "TrekTalk"
include(":app")
include(":core:design")
include(":shared")
include(":trek")
include(":squad")
include(":sos")
include(":history")
include(":maps")
include(":profile")
