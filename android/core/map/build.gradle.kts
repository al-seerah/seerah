plugins {
    alias(libs.plugins.seerah.android.library)
    alias(libs.plugins.seerah.android.library.compose)
}

android {
    namespace = "app.seerah.map"
}

dependencies {
    api(project(":core:model"))
    api(libs.androidx.compose.runtime)
    api(libs.androidx.compose.ui)
    api(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.compose.ui.unit)
    implementation(libs.androidx.lifecycle.common)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.maplibre.android.geojson)
    implementation(libs.maplibre.android.opengl)
    // Provides Dispatchers.Main on Android; code refers only to kotlinx-coroutines-core.
    runtimeOnly(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.robolectric.annotations)
    testRuntimeOnly(libs.robolectric)
}
