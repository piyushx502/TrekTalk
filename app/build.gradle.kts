import java.util.Properties

plugins {
    id("trektalk.android.library") apply false // Makes AndroidVersions known here.
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.google.services) apply false
}

// The file from Firebase is not on GitHub. Without it the app works, but nothing can wake a closed phone.
if (providers.fileContents(layout.projectDirectory.file("google-services.json")).asText.isPresent) {
    apply(plugin = "com.google.gms.google-services")
}

// The fast version is for real phones. Without the file, a closed phone would hear of no SOS, and nothing would say so.
val hasFirebaseFile = layout.projectDirectory.file("google-services.json").asFile.exists()
tasks.matching { it.name == "preFastBuild" }.configureEach {
    val isThere = hasFirebaseFile
    doFirst {
        check(isThere) { "app/google-services.json is missing. Copy it from the main folder of the project first." }
    }
}

val localProperties = Properties().apply {
    providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText.orNull
        ?.let { load(it.reader()) }
}

android {
    namespace = "com.trektalk.app"
    compileSdk = AndroidVersions.COMPILE_SDK

    defaultConfig {
        applicationId = "com.trektalk.app"
        minSdk = AndroidVersions.MIN_SDK
        targetSdk = AndroidVersions.TARGET_SDK
        versionCode = 8
        versionName = "0.8.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // The address and the public key of the Supabase project. Empty until local.properties has them.
        for (name in listOf("SUPABASE_URL", "SUPABASE_PUBLISHABLE_KEY")) {
            val value = localProperties.getProperty(name).orEmpty().trim()
            val escaped = value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "").replace("\r", "")
            buildConfigField("String", name, "\"$escaped\"")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
        // As fast as the one for the store, but signed like the test version, so that it can be installed over it
        // without losing a trek. Only for trying it on a phone, never for the store.
        create("fast") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            isProfileable = true
            matchingFallbacks += "release"
        }
    }

    compileOptions {
        sourceCompatibility = AndroidVersions.java
        targetCompatibility = AndroidVersions.java
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    // Draws screens without a phone, as in the other modules.
    sourceSets.named("test") { kotlin.directories.add("$rootDir/core/design/src/sharedTest/kotlin") }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(project(":core:design"))
    implementation(project(":shared"))
    implementation(project(":trek"))
    implementation(project(":squad"))
    implementation(project(":sos"))
    implementation(project(":history"))
    implementation(project(":maps"))
    implementation(project(":profile"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.firebase.installations)
    implementation(libs.firebase.messaging)
    implementation(libs.play.services.basement)
    implementation(libs.play.services.tasks)
    implementation(libs.koin.android)
    implementation(libs.koin.compose.viewmodel)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.maplibre)
    implementation(libs.ktor.client.okhttp) // Brings the OkHttp that the offline maps use too.
    implementation(libs.zxing.embedded) // The manifest changes its camera screen.

    debugImplementation(libs.androidx.compose.ui.test.manifest) // An empty screen for the tests.

    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
}
