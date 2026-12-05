plugins {
    alias(libs.plugins.devicelab.android.application)
    alias(libs.plugins.devicelab.dagger)
}

android {
    namespace = "com.japl.devicelab"

    defaultConfig {
        applicationId = "com.japl.devicelab"
        versionCode = 1
        versionName = "0.1.0"
    }
}

dependencies {
    // The app module is the composition root: Dagger needs to see every module to build the graph.
    implementation(projects.core.domain)
    implementation(projects.core.ble)
    implementation(projects.core.data)
    implementation(projects.feature.scan)
    implementation(projects.feature.device)

    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.navigation.fragment.ktx)
    implementation(libs.material)
}
