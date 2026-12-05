plugins {
    alias(libs.plugins.devicelab.android.library)
    alias(libs.plugins.devicelab.dagger)
}

android {
    namespace = "com.japl.devicelab.data"
}

dependencies {
    api(projects.core.domain)
    implementation(projects.core.ble)
    implementation(projects.protocol)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
