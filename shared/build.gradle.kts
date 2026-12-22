import java.util.Properties

plugins {
    id("trektalk.kmp.library")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

kotlin {
    android {
        namespace = "com.trektalk.shared"
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.io.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.androidx.room.runtime)
            implementation(libs.supabase.auth)
            implementation(libs.supabase.postgrest)
            implementation(libs.supabase.realtime)
            implementation(libs.ktor.client.core)
            api(libs.androidx.lifecycle.viewmodel)
            api(libs.koin.core)
            implementation(libs.koin.core.viewmodel)
        }
        androidMain.dependencies {
            implementation(libs.androidx.core.ktx)
            implementation(libs.koin.android)
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.ktor.client.okhttp)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.junit)
            implementation(libs.robolectric)
        }
    }
}

dependencies {
    add("kspAndroid", libs.androidx.room.compiler)
}

room {
    schemaDirectory("$projectDir/schemas")
}

// The live tests use the real server, so they run only with -PliveSupabase.
val liveTests = providers.gradleProperty("liveSupabase").isPresent
val localProperties = Properties().apply {
    if (liveTests) load(rootProject.file("local.properties").reader())
}

tasks.withType<Test>().configureEach {
    // The test classes do not depend on each other, so they can run at the same time.
    maxParallelForks = 3
    systemProperty("liveSupabase", liveTests)
    systemProperty("supabaseUrl", localProperties.getProperty("SUPABASE_URL").orEmpty().trim())
    systemProperty("supabaseKey", localProperties.getProperty("SUPABASE_PUBLISHABLE_KEY").orEmpty().trim())
}
