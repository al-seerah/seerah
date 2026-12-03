plugins {
    alias(libs.plugins.seerah.android.library)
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
    api(libs.kotlinx.serialization.core)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.serialization.json)
}
