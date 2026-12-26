plugins {
    application
}

dependencies {
    implementation(project(":core:lang"))
    implementation(project(":core:i18n"))
}

application {
    mainClass.set("codehax.cli.MainKt")
    applicationName = "hax"
}
