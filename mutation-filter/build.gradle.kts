import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

// A plugin for PIT itself, not part of the IDE plugin: it runs in the JVM that analyses the mutants.
plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlinx.kover")
    id("org.jlleitschuh.gradle.ktlint")
    id("dev.detekt")
    id("info.solidsoft.pitest")
}

group = "br.dev.ddr.windowtabs.mutation"

val pitestVersion = providers.gradleProperty("pitestVersion").get()

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

kotlin {
    explicitApi()
}

tasks.withType<KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_21
        allWarningsAsErrors = true
    }
}

repositories {
    mavenCentral()
}

dependencies {
    // PIT loads the filter next to its own classes, so only the Kotlin stdlib travels with it.
    implementation(kotlin("stdlib"))
    compileOnly("org.pitest:pitest-entry:$pitestVersion")

    testImplementation("org.pitest:pitest-entry:$pitestVersion")
    testImplementation("junit:junit:4.13.2")
}

ktlint {
    version = "1.8.0"
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt.yml"))
}

pitest {
    pitestVersion = providers.gradleProperty("pitestVersion")
    targetClasses = listOf("$group.*")
    targetTests = listOf("$group.*")
    threads = 2
    outputFormats = listOf("XML", "HTML")
    timestampedReports = false
    mutationThreshold = 100
    avoidCallsTo = listOf("kotlin.jvm.internal")
}
