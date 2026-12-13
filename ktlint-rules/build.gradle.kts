plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    compileOnly(libs.ktlint.provider)
    compileOnly(libs.ktlint.engine)
    testImplementation(libs.ktlint.provider)
    testImplementation(libs.ktlint.test)
    // The test helper already supplies the engine at runtime; use its API to check unconfigured defaults.
    testCompileOnly(libs.ktlint.execution)
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testRuntimeOnly("org.slf4j:slf4j-simple:2.0.20")
}

tasks.test {
    useJUnitPlatform()
}
