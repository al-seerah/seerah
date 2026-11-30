plugins {
    alias(libs.plugins.seerah.android.application)
    alias(libs.plugins.seerah.android.application.compose)
    alias(libs.plugins.seerah.hilt)
    alias(libs.plugins.seerah.android.roborazzi)
}

// Where each build type reads signed updates (v1 update spec, shell integration). The values are fixed at compile
// time: there is no runtime setting and no Gradle property that could point a release build at another index.
// A build type that sets no values of its own, such as `benchmark`, reads the stable channel.
val stableUpdateIndexUrl = "https://seerah-updates.pages.dev/v1/stable/"
val testUpdateIndexUrl = "https://seerah-updates.pages.dev/v1/test/"

android {
    namespace = "app.seerah"

    defaultConfig {
        // Development ID; the owner fixes the final one before the first Play upload (ADR 0003).
        applicationId = "app.seerah"
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("String", "UPDATE_INDEX_URL", "\"$stableUpdateIndexUrl\"")
        buildConfigField("String", "UPDATE_CHANNEL", "\"STABLE\"")
    }

    buildFeatures {
        buildConfig = true
    }

    androidResources {
        // Arabic is the only locale; the default resources are Arabic (res/resources.properties).
        generateLocaleConfig = true
    }

    buildTypes {
        debug {
            buildConfigField("String", "UPDATE_INDEX_URL", "\"$testUpdateIndexUrl\"")
            buildConfigField("String", "UPDATE_CHANNEL", "\"TEST\"")
        }
        release {
            // Debug-signed until the beta, so test builds install without a keystore (ADR 0004).
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}

dependencies {
    constraints {
        implementation(libs.androidx.lifecycle.runtime) {
            because("Older lifecycle releases ship lint checks that this Android Gradle Plugin cannot run.")
        }
        testImplementation(libs.androidx.test.espresso.core) {
            because("Compose UI tests pull in Espresso 3.5, which calls an API that Android 17 removed.")
        }
    }

    implementation(project(":core:content"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:model"))
    implementation(project(":core:update"))
    // Hilt's generated component names OkHttpClient, which :core:update's providers return.
    implementation(libs.okhttp.client)
    // No code refers to it yet; it supplies the Hilt bindings that the restore step of a later phase injects.
    implementation(project(":core:userdata"))

    implementation(libs.androidx.activity)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.foundation.layout)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.text)
    implementation(libs.androidx.compose.ui.unit)
    implementation(libs.androidx.lifecycle.common)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.core)

    // LeakCanary installs itself; no code refers to it.
    debugRuntimeOnly(libs.leakcanary)

    // JUnit, Robolectric and the Roborazzi screenshot tools come from the seerah.android.roborazzi plugin.
    testImplementation(project(":core:testing"))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    // Only contributes the test activity to the debug manifest.
    debugRuntimeOnly(libs.androidx.compose.ui.test.manifest)
    // Compose tests launch ComponentActivity, which this artifact declares; benchmark unit tests need it too.
    benchmarkRuntimeOnly(libs.androidx.compose.ui.test.manifest)
    benchmarkImplementation(project(":core:map"))
    benchmarkImplementation(libs.androidx.core.ktx)
    benchmarkImplementation(libs.kotlinx.coroutines.core)
    testBenchmarkImplementation(project(":core:map"))
}
