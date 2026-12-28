import java.util.Properties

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
    // The upload key stays out of the repository. Without it, release builds come out unsigned.
    val keystore = rootProject.file("keystore.properties")
    if (keystore.exists()) {
        val values = Properties().apply { keystore.reader().use { load(it) } }

        fun value(name: String) = requireNotNull(values.getProperty(name)) { "keystore.properties has no $name" }
        signingConfigs.create("upload") {
            storeFile = rootProject.file(value("storeFile"))
            storePassword = value("storePassword")
            keyAlias = value("keyAlias")
            keyPassword = value("keyPassword")
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("upload")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
        // What :benchmark measures: the release build, installed beside the player's app so saves are safe.
        create("benchmark") {
            initWith(getByName("release"))
            applicationIdSuffix = ".benchmark"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }
    buildFeatures { compose = true }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

val bundleChallenges =
    tasks.register<BundleChallengesTask>("bundleChallenges") {
        contentDir.set(rootProject.layout.projectDirectory.dir("content/challenges"))
        lessonDir.set(rootProject.layout.projectDirectory.dir("content/lessons"))
        storyFile.set(rootProject.layout.projectDirectory.file("content/story.json"))
        codexFile.set(rootProject.layout.projectDirectory.file("content/codex.json"))
        onboardingDir.set(rootProject.layout.projectDirectory.dir("content/onboarding"))
        outputDir.set(layout.buildDirectory.dir("generated/challengeAssets"))
    }

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(bundleChallenges, BundleChallengesTask::outputDir)
    }
}

dependencies {
    implementation(project(":feature:codex"))
    implementation(project(":feature:map"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:story"))
    implementation(project(":feature:toolkit"))
    implementation(project(":feature:lesson"))
    implementation(project(":feature:challenge"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    "benchmarkImplementation"(project(":core:editor"))
}
