plugins {
    application
}

dependencies {
    implementation(project(":core:analysis"))
    implementation(project(":core:content"))
    implementation(project(":core:judge"))
    implementation(project(":core:i18n"))
}

application {
    mainClass.set("codehax.tools.ContentCompilerKt")
}

// CI gate: fails the build when any challenge in /content is invalid.
tasks.register<JavaExec>("validateContent") {
    group = "verification"
    description = "Validates every challenge under /content."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("codehax.tools.ContentCompilerKt")
    val contentDir = rootProject.layout.projectDirectory.dir("content")
    args("validate", contentDir.asFile.absolutePath)
}
