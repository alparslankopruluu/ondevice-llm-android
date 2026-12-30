import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.getByType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

internal object AndroidConfig {
    const val COMPILE_SDK = 37
    const val COMPILE_SDK_MINOR = 2
    const val MIN_SDK = 26
    const val TARGET_SDK = 37
}

internal fun Project.libs() =
    extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun ApplicationExtension.configureCompileSdk() {
    compileSdk {
        version = release(AndroidConfig.COMPILE_SDK) {
            minorApiLevel = AndroidConfig.COMPILE_SDK_MINOR
        }
    }
}

internal fun LibraryExtension.configureCompileSdk() {
    compileSdk {
        version = release(AndroidConfig.COMPILE_SDK) {
            minorApiLevel = AndroidConfig.COMPILE_SDK_MINOR
        }
    }
}

internal fun Project.configureApplication(extension: ApplicationExtension) {
    extension.configureCompileSdk()
    extension.defaultConfig.minSdk = AndroidConfig.MIN_SDK
    extension.defaultConfig.targetSdk = AndroidConfig.TARGET_SDK
    extension.defaultConfig.applicationId = "dev.ondevice.llm"
    extension.defaultConfig.versionCode = 1
    extension.defaultConfig.versionName = "0.1.0"
    extension.compileOptions.sourceCompatibility = JavaVersion.VERSION_17
    extension.compileOptions.targetCompatibility = JavaVersion.VERSION_17
    extension.lint.abortOnError = true
    extension.lint.checkDependencies = true
    configureKotlinAndroid()
}

internal fun Project.configureLibrary(extension: LibraryExtension) {
    extension.configureCompileSdk()
    extension.defaultConfig.minSdk = AndroidConfig.MIN_SDK
    extension.compileOptions.sourceCompatibility = JavaVersion.VERSION_17
    extension.compileOptions.targetCompatibility = JavaVersion.VERSION_17
    extension.lint.abortOnError = true
    extension.lint.checkDependencies = true
    configureKotlinAndroid()
}

internal fun Project.configureKotlinAndroid() {
    extensions.findByType(KotlinAndroidProjectExtension::class.java)
        ?.compilerOptions
        ?.jvmTarget
        ?.set(JvmTarget.JVM_17)
}
