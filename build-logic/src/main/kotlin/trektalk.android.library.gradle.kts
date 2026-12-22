plugins {
    id("com.android.library")
}

android {
    compileSdk = AndroidVersions.COMPILE_SDK

    defaultConfig {
        minSdk = AndroidVersions.MIN_SDK
    }

    compileOptions {
        sourceCompatibility = AndroidVersions.java
        targetCompatibility = AndroidVersions.java
    }
}
