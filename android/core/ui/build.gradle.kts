plugins {
    alias(libs.plugins.seerah.android.library)
    alias(libs.plugins.seerah.android.library.compose)
}

android {
    namespace = "app.seerah.ui"
}

dependencies {
    api(project(":core:domain"))
    api(project(":core:model"))
    api(libs.androidx.compose.runtime)
    api(libs.androidx.compose.ui)

    implementation(project(":core:designsystem"))
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.foundation.layout)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.text)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.robolectric.annotations)
    testRuntimeOnly(libs.robolectric)
}
