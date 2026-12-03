plugins {
    alias(libs.plugins.seerah.android.library)
    alias(libs.plugins.seerah.android.library.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.seerah.navigation"
}

dependencies {
    constraints {
        implementation(libs.androidx.lifecycle.runtime) {
            because("Older lifecycle releases ship lint checks that this Android Gradle Plugin cannot run.")
        }
    }

    api(libs.androidx.navigation3.runtime)
    api(libs.androidx.navigation3.ui)
    api(libs.androidx.compose.runtime)
    api(libs.androidx.compose.ui)
    api(libs.kotlinx.serialization.core)

    implementation(project(":core:designsystem"))
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.foundation.layout)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.unit)
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.serialization.json)
    testImplementation(libs.androidx.compose.animation)
    testImplementation(libs.androidx.compose.ui.test)
    testImplementation(libs.androidx.compose.ui.text)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.robolectric.annotations)
    testRuntimeOnly(libs.robolectric)
    testRuntimeOnly(libs.androidx.compose.ui.test.manifest)
}
