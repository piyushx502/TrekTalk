import org.gradle.api.JavaVersion
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

/** The same for every module. */
object AndroidVersions {
    const val COMPILE_SDK = 37
    const val MIN_SDK = 29 // Built-in Opus encoder
    const val TARGET_SDK = 36 // Google Play's requirement since 31 August 2026
    val java = JavaVersion.VERSION_17
    val jvmTarget = JvmTarget.JVM_17
}
