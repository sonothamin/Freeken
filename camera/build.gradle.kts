plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
    explicitApi()
}

dependencies {
    // FTP is Apache Commons Net's job, not ours.
    implementation(libs.commons.net)

    testImplementation(kotlin("test"))
    testImplementation(libs.junit)
    testImplementation(libs.mockftpserver)
}
