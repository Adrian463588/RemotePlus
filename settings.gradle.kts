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

rootProject.name = "RemotePlus"
include(
    ":app",
    ":core:model",
    ":core:database",
    ":core:remote",
    ":core:nativebridge",
    ":core:designsystem",
    ":core:ai",
    ":core:speech",
    ":core:iot",
    ":feature:devices",
    ":feature:remote",
    ":feature:energy",
    ":feature:automation",
    ":feature:assistant",
    ":feature:settings",
)
