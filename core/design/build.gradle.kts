plugins {
    id("trektalk.android.compose")
}

android {
    namespace = "com.trektalk.design"
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(libs.maplibre)
}
