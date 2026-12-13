rootProject.name = "arma-intellij-plugin"

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

// Auto-provision the JDK 25 toolchain declared in build.gradle.kts when no
// local JDK 25 installation is discoverable.
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
