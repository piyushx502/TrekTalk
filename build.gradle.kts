plugins {
    alias(libs.plugins.android.application) apply false
    // Also sets the Kotlin version used by the Android plugin's built-in Kotlin support.
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
}
