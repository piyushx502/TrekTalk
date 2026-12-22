plugins {
    id("trektalk.android.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

private val catalog = extensions.getByType<VersionCatalogsExtension>().named("libs")
private fun library(name: String) = catalog.findLibrary(name).get()

dependencies {
    implementation(project(":core:design"))
    implementation(project(":shared"))
    implementation(library("androidx-activity-compose"))
    implementation(library("androidx-navigation-compose"))
    implementation(library("kotlinx-serialization-core"))
    implementation(library("koin-compose-viewmodel"))
}
