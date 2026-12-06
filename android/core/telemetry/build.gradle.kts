plugins {
    alias(libs.plugins.seerah.android.library)
    alias(libs.plugins.seerah.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.seerah.telemetry"
    defaultConfig {
        consumerProguardFiles("consumer-rules.pro")
    }
}

dependencies {
    api(project(":core:analytics"))
    api(libs.androidx.datastore.core)
    api(libs.androidx.lifecycle.common)
    api(libs.kotlinx.coroutines.core)
    api(libs.okhttp.client)
    implementation(libs.androidx.annotation)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)
    runtimeOnly(libs.kotlinx.coroutines.android)

    testImplementation(libs.androidx.lifecycle.runtime)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
    testImplementation(libs.okio)
    testImplementation(libs.robolectric)
}
