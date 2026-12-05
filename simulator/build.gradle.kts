plugins {
    alias(libs.plugins.devicelab.android.application)
}

android {
    namespace = "com.japl.devicelab.simulator"

    defaultConfig {
        applicationId = "com.japl.devicelab.simulator"
        versionCode = 1
        versionName = "0.1.0"
    }
}

// A test tool, so it uses manual dependency injection; Dagger 2 is shown in the DeviceLab app.
dependencies {
    implementation(projects.protocol)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.material)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
}
