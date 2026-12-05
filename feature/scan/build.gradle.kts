plugins {
    alias(libs.plugins.devicelab.android.feature)
}

android {
    namespace = "com.japl.devicelab.feature.scan"
}

dependencies {
    // Only for requiredBlePermissions(): the screen asks for them before scanning.
    implementation(projects.core.ble)
}
