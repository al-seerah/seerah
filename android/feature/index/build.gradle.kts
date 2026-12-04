plugins {
    alias(libs.plugins.seerah.android.library)
    alias(libs.plugins.seerah.android.library.compose)
    alias(libs.plugins.seerah.hilt)
    alias(libs.plugins.seerah.android.roborazzi)
}

android {
    namespace = "app.seerah.index"
}

dependencies {
    api(project(":core:model"))
    api(project(":core:session"))
    api(project(":core:userdata"))
    api(libs.androidx.compose.runtime)
    api(libs.androidx.compose.ui)
    api(libs.kotlinx.coroutines.core)

    implementation(project(":core:designsystem"))
    implementation(project(":core:domain"))
    implementation(project(":core:ui"))
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.foundation.layout)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.runtime.annotation)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.text)
    implementation(libs.androidx.compose.ui.unit)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.common)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    testImplementation(project(":core:testing"))
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
}
