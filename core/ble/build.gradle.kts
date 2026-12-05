plugins {
    alias(libs.plugins.devicelab.android.library)
    alias(libs.plugins.devicelab.dagger)
}

android {
    namespace = "com.japl.devicelab.ble"
}

// Central-side BLE on the platform APIs only: no BLE library, so the GATT conversation stays visible.
dependencies {
    api(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
}
