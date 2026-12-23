import com.android.build.api.dsl.LibraryExtension

plugins {
    id("trektalk.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}

private val catalog = extensions.getByType<VersionCatalogsExtension>().named("libs")
private fun library(name: String) = catalog.findLibrary(name).get()

android {
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

// Draws screens without a phone. Every module with screens uses the same helper.
extensions.configure<LibraryExtension> {
    sourceSets.named("test") { kotlin.directories.add("$rootDir/core/design/src/sharedTest/kotlin") }
}

dependencies {
    implementation(platform(library("androidx-compose-bom")))
    implementation(library("androidx-compose-material3"))
    implementation(library("androidx-compose-ui-tooling-preview"))
    implementation(library("androidx-lifecycle-runtime-compose"))
    debugImplementation(library("androidx-compose-ui-tooling"))
    debugImplementation(library("androidx-compose-ui-test-manifest")) // An empty screen for the tests.
    testImplementation(platform(library("androidx-compose-bom")))
    testImplementation(library("androidx-compose-ui-test-junit4"))
    testImplementation(library("junit"))
    testImplementation(library("robolectric"))
}
