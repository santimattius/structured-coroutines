pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
            // Keep the stable Detekt build on its validated toolchain as the main build advances.
            version("kotlin", "2.4.0")
            version("detekt", "1.23.8")
            version("kotlinx-coroutines", "1.11.0")
        }
    }
}

rootProject.name = "detekt-legacy"
include(":detekt-rules", ":sample-detekt")
project(":detekt-rules").projectDir = file("../detekt-rules")
project(":sample-detekt").projectDir = file("../sample-detekt")
