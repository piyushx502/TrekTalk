plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
}

kotlin {
    android {
        compileSdk = AndroidVersions.COMPILE_SDK
        minSdk = AndroidVersions.MIN_SDK

        compilerOptions {
            jvmTarget.set(AndroidVersions.jvmTarget)
        }

        withHostTest {
            isIncludeAndroidResources = true
        }
    }
}
