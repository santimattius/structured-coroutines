import java.util.Properties

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.maven.publish.vanniktech) apply false
}

// The included build does not inherit the main build's Gradle properties.
// Import only publication conventions; explicit Gradle properties take precedence.
val canonicalProperties = Properties().apply {
    rootProject.file("../gradle.properties").inputStream().use { load(it) }
}
val publicationKeys = listOf(
    "PROJECT_GROUP", "PROJECT_VERSION", "mavenCentralPublishing", "signAllPublications",
    "POM_NAME", "POM_DESCRIPTION", "POM_URL", "POM_SCM_URL", "POM_SCM_CONNECTION",
    "POM_SCM_DEV_CONNECTION", "POM_LICENSE_NAME", "POM_LICENSE_URL", "POM_LICENSE_DIST",
    "POM_DEVELOPER_ID", "POM_DEVELOPER_NAME", "POM_DEVELOPER_URL",
)

allprojects {
    publicationKeys.forEach { key ->
        extensions.extraProperties[key] = providers.gradleProperty(key).orNull
            ?: requireNotNull(canonicalProperties.getProperty(key))
    }
    group = findProperty("PROJECT_GROUP").toString()
    version = providers.gradleProperty("releaseVersion.$name").orNull
        ?: findProperty("PROJECT_VERSION").toString()

    repositories {
        mavenCentral()
        google()
    }

    afterEvaluate {
        tasks.matching { it.name.startsWith("sign") }.configureEach {
            enabled = project.findProperty("signingInMemoryKey") != null
        }
    }
}
