plugins {
    alias(libs.plugins.kotlin.serialization)
}

// Challenge models and bundle loader.
dependencies {
    api(libs.kotlinx.serialization.json)
}
