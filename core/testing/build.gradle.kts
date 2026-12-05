plugins {
    alias(libs.plugins.devicelab.jvm.library)
}

// Test doubles shared by the feature modules' unit tests.
dependencies {
    api(projects.core.domain)
    api(libs.junit)
    api(libs.kotlinx.coroutines.test)
}
