import dev.detekt.gradle.Detekt
import dev.detekt.gradle.extensions.DetektExtension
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
