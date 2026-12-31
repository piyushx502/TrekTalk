import dev.detekt.gradle.Detekt
import dev.detekt.gradle.extensions.DetektExtension
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.google.services) apply false
}

/** Lets only a few modules test at the same time. */
abstract class TestTurns : BuildService<BuildServiceParameters.None>

// With all modules at once, a PC with many cores is so busy that single tests run out of their one minute.
val testTurns = gradle.sharedServices.registerIfAbsent("testTurns", TestTurns::class) { maxParallelUsages = 4 }
subprojects { tasks.withType<Test>().configureEach { usesService(testTurns) } }

// GitHub saves the libraries that one build job downloads, for all jobs. That job runs no tests, no lint and no
// detekt, so this task downloads their libraries too. Without it, every run asks Maven Central for them again.
val checkLibraries = setOf(
    "debugUnitTestCompileClasspath",
    "debugUnitTestRuntimeClasspath",
    "debugAndroidTestCompileClasspath",
    "debugAndroidTestRuntimeClasspath",
    "androidHostTestCompileClasspath",
    "androidHostTestRuntimeClasspath",
    "androidLintTool",
    "detekt",
    "detektPlugins",
)
subprojects {
    val libraries = files()
    configurations.matching { it.name in checkLibraries }.configureEach {
        libraries.from(incoming.artifactView { componentFilter { it is ModuleComponentIdentifier } }.files)
    }
    tasks.register("downloadCheckLibraries") {
        description = "Downloads the libraries of the tests, lint and detekt, without running them."
        inputs.files(libraries)
        doLast { logger.lifecycle("${inputs.files.files.size} libraries are there.") }
    }
}

// Code checks: ./gradlew detekt. With -PdetektFix it also repairs the formatting.
subprojects {
    // :core only holds other modules.
    if (!file("src").exists()) return@subprojects
    apply(plugin = "dev.detekt")
    extensions.configure<DetektExtension> {
        buildUponDefaultConfig = true
        parallel = true
        autoCorrect = providers.gradleProperty("detektFix").isPresent
        config.setFrom(rootProject.file("config/detekt/detekt.yml"))
        source.setFrom("src", "build.gradle.kts")
    }
    dependencies {
        "detektPlugins"(rootProject.libs.detekt.ktlint)
    }
    tasks.withType<Detekt>().configureEach {
        exclude("**/resources/**", "**/res/**")
    }
}

project(":shared") {
    val common = tasks.register<Detekt>("detektCommon") {
        description = "Checks that the common code uses nothing that only Android has."
        buildUponDefaultConfig = false
        config.setFrom(rootProject.file("config/detekt/common.yml"))
        setSource(files("src/commonMain"))
    }
    tasks.named("detekt") { dependsOn(common) }
}
