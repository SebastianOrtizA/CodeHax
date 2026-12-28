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

// Pure Kotlin/JVM modules first, then the Android ones.
include(
    ":core:lang",
    ":core:analysis",
    ":core:judge",
    ":core:content",
    ":core:i18n",
    ":tools:content-compiler",
    ":tools:hax-cli",
    ":core:designsystem",
    ":core:editor",
    ":core:data",
    ":feature:challenge",
    ":feature:codex",
    ":feature:lesson",
    ":feature:map",
    ":feature:onboarding",
    ":feature:story",
    ":feature:toolkit",
    ":app",
    ":benchmark",
)
