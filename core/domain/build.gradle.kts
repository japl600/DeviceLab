plugins {
    alias(libs.plugins.devicelab.jvm.library)
    alias(libs.plugins.devicelab.dagger)
}

// Pure Kotlin module: it must not import anything from android.*.
dependencies {
    api(libs.kotlinx.coroutines.core)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
