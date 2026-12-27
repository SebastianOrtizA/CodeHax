plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.roborazzi) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.ktlint) apply false
    // detekt is off until a release that supports JDK 25 is adopted (1.23.x cannot parse its version string).
}

// Pure Kotlin modules. The Android ones configure themselves.
val jvmModules =
    setOf(
        ":core:lang",
        ":core:analysis",
        ":core:judge",
        ":core:content",
        ":core:i18n",
        ":tools:content-compiler",
        ":tools:hax-cli",
    )

subprojects {
    if (path !in jvmModules) return@subprojects
    apply(plugin = "org.jetbrains.kotlin.jvm")
    apply(plugin = "org.jlleitschuh.gradle.ktlint")

    // Compile for Java 17 with whatever JDK runs Gradle (no toolchain download needed).
    extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
            // Stops newer Java methods slipping in: these modules also run on Android.
            freeCompilerArgs.add("-Xjdk-release=17")
        }
    }
    tasks.withType<JavaCompile>().configureEach {
        options.release.set(17)
    }

    dependencies {
        "testImplementation"(kotlin("test"))
        "testImplementation"(rootProject.libs.kotest.runner)
        "testImplementation"(rootProject.libs.kotest.assertions)
        "testImplementation"(rootProject.libs.kotest.property)
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
    }
}
