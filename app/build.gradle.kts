plugins {
    alias(libs.plugins.ondevice.android.application.compose)
}

android {
    namespace = "dev.ondevice.llm"
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:inference"))
    implementation(project(":feature:chat"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
}
