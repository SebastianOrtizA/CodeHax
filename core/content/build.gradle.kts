plugins {
    alias(libs.plugins.kotlin.serialization)
}

// Challenge models and bundle loader.
dependencies {
    api(project(":core:lang"))
    api(libs.kotlinx.serialization.json)
}
