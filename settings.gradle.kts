rootProject.name = "CodeHax"

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        google()
    }
}

// Pure Kotlin/JVM modules. Android modules (app, core:data, core:designsystem,
// core:editor, feature:*) are added in Stage 4 when the Android SDK is available.
include(
    ":core:lang",
    ":core:analysis",
    ":core:judge",
    ":core:content",
    ":core:i18n",
    ":tools:content-compiler",
    ":tools:hax-cli",
)
