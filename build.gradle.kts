import org.jetbrains.changelog.Changelog
import org.jetbrains.intellij.platform.gradle.IntelliJPlatformType
import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.intellij.platform.gradle.tasks.VerifyPluginTask.FailureLevel
import org.jetbrains.kotlin.gradle.dsl.JvmDefaultMode
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    id("org.jetbrains.kotlin.jvm") version "2.4.10"
    id("org.jetbrains.intellij.platform") version "2.20.1"
    id("org.jetbrains.changelog") version "2.5.0"
    id("org.jetbrains.kotlinx.kover") version "0.9.11"
    id("org.jlleitschuh.gradle.ktlint") version "14.2.0"
    id("dev.detekt") version "2.0.0-alpha.6"
    id("info.solidsoft.pitest") version "1.19.0"
}

group = "br.dev.ddr.windowtabs"
version = providers.gradleProperty("pluginVersion").get()

// Bytecode for Java 21, built by whatever JDK runs Gradle, so the IDE's bundled JBR is enough on a machine without a JDK.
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
        // The plugin runs on the Kotlin stdlib bundled with the IDE; 2024.3, the oldest supported, ships 2.0.
        apiVersion = KotlinVersion.KOTLIN_2_0
        // Kotlin 2.4 warns that API 2.0 is deprecated; that version is the point, so keep the warning out of -Werror.
        freeCompilerArgs.add("-Xsuppress-version-warnings")
        allWarningsAsErrors = true
        jvmDefault = JvmDefaultMode.NO_COMPATIBILITY
    }
}

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

val mockitoAgent = configurations.create("mockitoAgent")

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.mockito:mockito-core:5.24.0")
    mockitoAgent("org.mockito:mockito-core:5.24.0") { isTransitive = false }

    intellijPlatform {
        intellijIdea(providers.gradleProperty("platformVersion"))
        testFramework(TestFrameworkType.Platform)
    }

    // The filter's coverage counts toward the same 100% rule, and PIT runs with the filter on its own classpath.
    kover(project(":mutation-filter"))
    pitest(project(":mutation-filter"))
}

changelog {
    version = providers.gradleProperty("pluginVersion")
    repositoryUrl = "https://gitlab.com/danie1net0/window-tabs"
}

val pluginVersion = providers.gradleProperty("pluginVersion").get()

intellijPlatform {
    pluginConfiguration {
        version = providers.gradleProperty("pluginVersion")
        ideaVersion {
            sinceBuild = providers.gradleProperty("pluginSinceBuild")
            untilBuild = provider { null }
        }

        // The Marketplace shows these notes on the version's page; they come from this version's CHANGELOG.md section.
        changeNotes =
            with(changelog) {
                renderItem(getOrNull(pluginVersion) ?: getUnreleased(), Changelog.OutputType.HTML)
            }
    }

    // Only the release pipeline has these variables; locally and on branches the plugin builds unsigned.
    signing {
        certificateChainFile = layout.projectDirectory.file(providers.environmentVariable("CERTIFICATE_CHAIN_FILE"))
        privateKeyFile = layout.projectDirectory.file(providers.environmentVariable("PRIVATE_KEY_FILE"))
        password = providers.environmentVariable("PRIVATE_KEY_PASSWORD")
    }

    publishing {
        token = providers.environmentVariable("PUBLISH_TOKEN")
    }

    pluginVerification {
        // JetBrains Marketplace turns down an update that calls internal platform API: such a call fails here first.
        failureLevel =
            listOf(
                FailureLevel.COMPATIBILITY_PROBLEMS,
                FailureLevel.INVALID_PLUGIN,
                FailureLevel.MISSING_DEPENDENCIES,
                FailureLevel.INTERNAL_API_USAGES,
            )
        ides {
            // "IU-2024.3.6,PS-2026.3,...": the oldest supported platform plus the newest of each IDE family.
            providers
                .gradleProperty("verifyIdes")
                .get()
                .split(",")
                .map { entry: String -> entry.trim().split("-", limit = 2) }
                .forEach { (code: String, version: String) ->
                    // Rider only resolves from its Maven artifacts; the installer route is unsupported for it.
                    val type: IntelliJPlatformType = IntelliJPlatformType.fromCode(code)
                    create(type, version) { useInstaller = type != IntelliJPlatformType.Rider }
                }
        }
    }
}

tasks.verifyPluginSignature {
    dependsOn(tasks.signPlugin)
}

tasks.test {
    // Mockito mocks Swing frames through its inline agent; loading it up front avoids the dynamic-attach warning.
    jvmArgs("-javaagent:${mockitoAgent.asPath}")
}

ktlint {
    version = "1.8.0"
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(file("config/detekt.yml"))
}

kover {
    reports {
        verify {
            rule("All plugin code is covered") {
                bound {
                    coverageUnits = kotlinx.kover.gradle.plugin.dsl.CoverageUnit.LINE
                    minValue = 100
                }
                bound {
                    coverageUnits = kotlinx.kover.gradle.plugin.dsl.CoverageUnit.BRANCH
                    minValue = 100
                }
            }
        }
    }
}

tasks.check {
    dependsOn(tasks.koverVerify)
}

pitest {
    pitestVersion = providers.gradleProperty("pitestVersion")
    // -PmutationClasses=a.b.C*,a.b.D* narrows the run to what a branch changed; scripts/check-mutations.sh does that.
    targetClasses =
        providers
            .gradleProperty("mutationClasses")
            .map { classes: String -> classes.split(",") }
            .orElse(listOf("$group.*"))
    targetTests = listOf("$group.*")
    // Each thread is a JVM with a light IDE in it, so the default stays small.
    threads = providers.gradleProperty("mutationThreads").map { threads: String -> threads.toInt() }.orElse(2)
    outputFormats = listOf("XML", "HTML")
    timestampedReports = false
    mutationThreshold = 100
    // The null checks Kotlin writes around values that come from Java are not code of the plugin: no mutant in them.
    avoidCallsTo = listOf("kotlin.jvm.internal")
    // Each mutated class gets a fresh JVM, and its first mutant boots the light IDE inside the timed test run: about
    // 30 seconds on a CI runner. A shorter limit times that mutant out, PIT restarts the JVM and the next mutant boots
    // the IDE again, so a whole class would count as killed without any assertion. Only a mutant that never ends should
    // time out.
    timeoutConstInMillis = 60000
}

// The Kover agent would count coverage of its own, and a mutant that allocates without end would leave a heap dump.
val unwantedInMutation = listOf("kover", "HeapDumpOnOutOfMemoryError")

tasks.pitest {
    // The tests only run inside an IDE: PIT's JVMs get the classpath, the sandbox and the JVM arguments of the test
    // task, which itself does not run. Each JVM sizes its garbage collector and compiler for two cores.
    dependsOn(tasks.prepareTestSandbox, tasks.prepareTest, tasks.instrumentTestCode)
    additionalClasspath.setFrom(
        sourceSets.main.map { main: SourceSet -> main.output },
        provider {
            tasks.test
                .get()
                .classpath.files
        },
    )
    childProcessJvmArgs.set(
        provider {
            val inherited = tasks.test.get().allJvmArgs

            val kept =
                inherited.filterNot { argument: String ->
                    unwantedInMutation.any { unwanted: String -> unwanted in argument }
                }

            kept + "-XX:ActiveProcessorCount=2"
        },
    )
    notCompatibleWithConfigurationCache("the IDE's JVM arguments are only known when the test task is configured")
}
