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

dependencies {
    implementation(platform(library("androidx-compose-bom")))
    implementation(library("androidx-compose-material3"))
    implementation(library("androidx-compose-ui-tooling-preview"))
    implementation(library("androidx-lifecycle-runtime-compose"))
    debugImplementation(library("androidx-compose-ui-tooling"))
    testImplementation(library("junit"))
}
