plugins {
    alias(libs.plugins.ondevice.android.library)
}

android {
    namespace = "dev.ondevice.llm.feature.chat"
}

dependencies {
    api(project(":core:model"))
    api(project(":core:inference"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
}
