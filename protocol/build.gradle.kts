plugins {
    alias(libs.plugins.devicelab.jvm.library)
}

// The GATT contract shared by the simulator and DeviceLab. Pure Kotlin, so a firmware peripheral can mirror it.
dependencies {
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
}
