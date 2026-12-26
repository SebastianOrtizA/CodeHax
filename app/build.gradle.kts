plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ktlint)
}

android {
    namespace = "codehax.app"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.sebastianortiz.codehax" // permanent once published on Play
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

val bundleChallenge =
    tasks.register<BundleChallengeTask>("bundleChallenge") {
        // Until there is a map to pick from, `-Pchallenge=act2_objects/battery_cell` opens another one.
        val challenge = providers.gradleProperty("challenge").getOrElse("act1_basics/sum_to")
        challengeDir.set(rootProject.layout.projectDirectory.dir("content/challenges/$challenge"))
        outputDir.set(layout.buildDirectory.dir("generated/challengeAssets"))
    }

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(bundleChallenge, BundleChallengeTask::outputDir)
    }
}

dependencies {
    implementation(project(":feature:challenge"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
}
