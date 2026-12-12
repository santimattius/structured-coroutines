plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.maven.publish.vanniktech)
}

dependencies {
    // Detekt API - compileOnly to avoid runtime conflicts
    compileOnly(libs.detekt.api)
    
    // Testing
    testImplementation(libs.detekt.api)
    testImplementation(libs.detekt.test)
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    // Gradle 9 no longer auto-loads the JUnit Platform launcher
    testRuntimeOnly(libs.junit.platform.launcher)
}

kotlin {
    jvmToolchain(17)
}

tasks.withType<Test> {
    useJUnitPlatform()
}

mavenPublishing {
    // The plugin checks Gradle properties, not the inherited publication defaults.
    // Configure those defaults explicitly without duplicating an explicit plugin opt-in.
    if (!providers.gradleProperty("mavenCentralPublishing").isPresent &&
        !providers.gradleProperty("SONATYPE_HOST").isPresent &&
        property("mavenCentralPublishing").toString().toBoolean()
    ) {
        publishToMavenCentral()
    }
    if (!providers.gradleProperty("signAllPublications").isPresent &&
        !providers.gradleProperty("RELEASE_SIGNING_ENABLED").isPresent &&
        property("signAllPublications").toString().toBoolean()
    ) {
        signAllPublications()
    }
    coordinates(
        groupId = project.group.toString(),
        artifactId = "structured-coroutines-detekt-rules",
        version = project.version.toString()
    )
}
