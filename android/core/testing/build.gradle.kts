plugins {
    alias(libs.plugins.seerah.android.library)
}

android {
    namespace = "app.seerah.testing"
}

licensee {
    // JUnit 4 is EPL-1.0. This module is never shipped: enforceTestingOnlyInTests keeps it off
    // every production classpath, so the shipped-code licence allowlist does not apply to it.
    allowDependency(libs.junit4) {
        because("test-only module, never packaged in an app")
    }
}

dependencies {
    api(project(":core:analytics"))
    api(project(":core:content"))
    api(project(":core:model"))
    api(project(":core:update"))
    api(project(":core:userdata"))
    api(libs.androidx.lifecycle.common)
    api(libs.junit4)
    api(libs.kotlinx.coroutines.core)
    api(libs.kotlinx.coroutines.test)
    api(libs.turbine)

    testImplementation(libs.kotlin.test)
}
