plugins {
    alias(libs.plugins.seerah.android.library)
    alias(libs.plugins.seerah.hilt)
}

android {
    namespace = "app.seerah.session"
}

dependencies {
    api(project(":core:analytics"))
    api(project(":core:content"))
    api(project(":core:domain"))
    api(project(":core:model"))
    api(project(":core:userdata"))
    api(libs.kotlinx.coroutines.core)

    testImplementation(project(":core:testing"))
    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
}
