plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ktlint)
}

android {
    namespace = "codehax.design"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    testOptions { unitTests { isIncludeAndroidResources = true } }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

val generateTokens =
    tasks.register<GenerateTokensTask>("generateTokens") {
        tokensFile.set(rootProject.layout.projectDirectory.file("design/tokens/tokens.json"))
        outputDir.set(layout.buildDirectory.dir("generated/tokens"))
        resDir.set(layout.buildDirectory.dir("generated/tokenRes"))
    }

androidComponents {
    onVariants { variant ->
        variant.sources.kotlin?.addGeneratedSourceDirectory(generateTokens, GenerateTokensTask::outputDir)
        variant.sources.res?.addGeneratedSourceDirectory(generateTokens, GenerateTokensTask::resDir)
    }
}

dependencies {
    api(platform(libs.compose.bom))
    api(libs.compose.ui)
    api(libs.compose.foundation)
    api(libs.compose.material3)
    implementation(libs.androidx.activity.compose)
    testImplementation(libs.junit)
}
