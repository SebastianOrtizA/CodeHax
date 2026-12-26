plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ktlint) apply false
    // detekt is off until a release that supports JDK 25 is adopted (1.23.x cannot parse its version string).
}

subprojects {
    apply(plugin = "org.jetbrains.kotlin.jvm")
    apply(plugin = "org.jlleitschuh.gradle.ktlint")

    // Compile for Java 17 bytecode with whatever JDK runs Gradle (no toolchain download needed).
    extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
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
