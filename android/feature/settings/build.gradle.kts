plugins {
    alias(libs.plugins.seerah.android.library)
    alias(libs.plugins.seerah.android.library.compose)
    alias(libs.plugins.seerah.hilt)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.seerah.android.roborazzi)
}

android {
    namespace = "app.seerah.settings"
    defaultConfig {
        consumerProguardFiles("consumer-rules.pro")
    }
}

dependencies {
    api(project(":core:analytics"))
    api(project(":core:content"))
    api(project(":core:model"))
    api(project(":core:userdata"))
    api(libs.androidx.compose.foundation)
    api(libs.androidx.compose.runtime)
    api(libs.androidx.compose.ui)
    api(libs.kotlinx.coroutines.core)
    api(libs.kotlinx.serialization.core)

    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))
    implementation(libs.androidx.activity)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.foundation.layout)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.runtime.annotation)
    implementation(libs.androidx.compose.runtime.saveable)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.text)
    implementation(libs.androidx.compose.ui.unit)
    implementation(libs.androidx.core)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.datastore.core)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.common)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(project(":core:testing"))
    testRuntimeOnly(libs.androidx.test.core)
    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
}
