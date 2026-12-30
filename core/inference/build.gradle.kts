plugins {
    alias(libs.plugins.ondevice.jvm.library)
}

dependencies {
    api(project(":core:model"))
}
