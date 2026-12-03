plugins {
    alias(libs.plugins.seerah.android.library)
    alias(libs.plugins.seerah.android.library.compose)
    alias(libs.plugins.seerah.hilt)
    alias(libs.plugins.seerah.android.roborazzi)
}

android {
    namespace = "app.seerah.explore"
}

dependencies {
    api(project(":core:content"))
    api(project(":core:designsystem"))
    api(project(":core:domain"))
    api(project(":core:map"))
    api(project(":core:model"))
    api(project(":core:session"))
    api(libs.androidx.compose.runtime)
    api(libs.androidx.compose.ui)
    api(libs.kotlinx.coroutines.core)

    implementation(project(":core:ui"))
    implementation(libs.androidx.core)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.foundation.layout)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.runtime.annotation)
    implementation(libs.androidx.compose.runtime.saveable)
    implementation(libs.androidx.compose.ui.geometry)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.text)
    implementation(libs.androidx.compose.ui.unit)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.common)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    testImplementation(project(":core:testing"))
    testImplementation(project(":core:userdata"))
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
}
