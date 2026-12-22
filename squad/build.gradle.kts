plugins {
    id("trektalk.android.feature")
}

android {
    namespace = "com.trektalk.squad"
}

dependencies {
    implementation(libs.zxing.core)
    implementation(libs.zxing.embedded)
}
