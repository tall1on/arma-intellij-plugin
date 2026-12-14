import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.intellij.platform.gradle.tasks.VerifyPluginTask

plugins {
    id("java-library")
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = "com.kaylerrenslow"
version = "3.0.3"

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

java {
    // IntelliJ Platform 2026.3 (build 263) is compiled for Java 25.
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

// The project predates the conventional Gradle layout: Java sources live in
// src/ and gen/ (Grammar-Kit/JFlex output, committed to the repo), classpath
// resources in resources/, while the SQF command syntax XML (syntax/) and the
// bundled wiki documentation (raw_doc/) are mapped into their package paths
// at build time (mirroring the old DevKit .iml relativeOutputPath settings).
sourceSets {
    main {
        java {
            srcDir("src")
            srcDir("gen")
        }
        resources.srcDir("resources")
    }
    test {
        java.srcDir("tests")
    }
}

val syntaxResourcesDir = layout.buildDirectory.dir("generated-resources/syntax")
val rawDocResourcesDir = layout.buildDirectory.dir("generated-resources/raw_doc")

val copySyntaxResources = tasks.register<Copy>("copySyntaxResources") {
    from("syntax") {
        exclude("**/*.md")
    }
    into(syntaxResourcesDir.map { it.dir("com/kaylerrenslow/armaplugin/lang/sqf/syntax") })
}

val copyRawDocResources = tasks.register<Copy>("copyRawDocResources") {
    from("raw_doc") {
        exclude("**/*.md")
    }
    into(rawDocResourcesDir.map { it.dir("com/kaylerrenslow/armaplugin/lang/sqf/raw_doc") })
}

sourceSets.main {
    resources.srcDir(syntaxResourcesDir)
    resources.srcDir(rawDocResourcesDir)
}

tasks.named<ProcessResources>("processResources") {
    dependsOn(copySyntaxResources, copyRawDocResources)
}

dependencies {
    intellijPlatform {
        // IDEA Community is no longer published separately since 2025.3;
        // the unified IntelliJ IDEA distribution is used instead.
        intellijIdea("2026.3")
        // DOM API (com.intellij.util.xml.*) used by the stringtable support
        bundledPlugin("com.intellij.xml")
        testFramework(TestFrameworkType.Platform)
    }

    // Bundled Arma Dialog Creator (Java 8). Only its header-parser/XML utility
    // classes are used by this plugin; verified to load on JDK 25.
    implementation(files("lib/adc.jar"))

    testImplementation("junit:junit:4.13.2")
}

intellijPlatform {
    pluginConfiguration {
        name = "Arma IntelliJ Plugin"
        version = project.version.toString()
        ideaVersion {
            sinceBuild = "263"
            untilBuild = "263.*"
        }
        changeNotes = """
            <ul>
              <li>Fixed false "No syntax for 'VARIABLE else'" errors and parser errors ("')' or &lt;expression operator&gt; expected, got ';'") on the semicolon after else blocks when a macro call inside a nested condition (e.g. Life_Settings(getNumber, "...")) truncated the enclosing else block during lexing.</li>
              <li>Fixed false syntax errors for empty arrays in unbounded parameters (e.g. setVehiclePosition with [] markers).</li>
              <li>Fixed commands written in non-canonical casing (e.g. HINT, Else) being parsed as variables; unknown/mod commands no longer abort error detection for the rest of the file.</li>
              <li>Variable rename/find usages are now case-insensitive for local variables and scope-aware for for-loop and spawn shadowing.</li>
              <li>Fixed the broken Application Settings page (wrong resource bundle keys) from the 3.0.0 Gradle port.</li>
              <li>Ported to IntelliJ Platform 2026.3 (build 263) and Java 25; migrated from the DevKit project format to Gradle.</li>
              <li>Updated SQF command syntax definitions and bundled documentation from the current Arma 3 wiki (2683 commands).</li>
            </ul>
        """.trimIndent()
    }
    // Settings pages are plain Swing now; searchable options indexing is
    // unnecessary for this plugin and only slows the build down.
    buildSearchableOptions = false
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}

tasks.test {
    // ArmaAddonsIntegrationTests requires test_files/addonTests/addonsProject
    // fixtures that were never committed in that layout (the test_files tree
    // was deleted in cc22e3b), so it is excluded until fixtures are recreated.
    exclude("**/ArmaAddonsIntegrationTests.class")
}

tasks.withType<VerifyPluginTask> {
    // "Arma IntelliJ Plugin" is the long-established Marketplace name; mute
    // only the template-word style check against it.
    freeArgs.add("-mute")
    freeArgs.add("TemplateWordInPluginName")
}
