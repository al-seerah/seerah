plugins {
    alias(libs.plugins.seerah.android.application)
    alias(libs.plugins.seerah.android.application.compose)
    alias(libs.plugins.seerah.hilt)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.seerah.android.roborazzi)
    alias(libs.plugins.androidx.baselineprofile)
}

// Where each build type reads signed updates (v1 update spec, shell integration). The values are fixed at compile
// time: there is no runtime setting and no Gradle property that could point a release build at another index.
// The local content preview has no update configuration.
val stableUpdateIndexUrl = "https://seerah-updates.pages.dev/v1/stable/"
val testUpdateIndexUrl = "https://seerah-updates.pages.dev/v1/test/"

// Pre-public Cloudflare Workers telemetry base URLs (ADR 0010). Updating the subdomain during
// Cloudflare bootstrap (tools/telemetry/README.md) must also update STABLE_TELEMETRY_URL_MARKER
// and TEST_TELEMETRY_URL_MARKER in tools/android/check_release_channel.py; replace with the custom
// project domain before public Play Store launch.
val stableTelemetryBaseUrl = "https://seerah-telemetry.seerah.workers.dev/v1/stable/"
val testTelemetryBaseUrl = "https://seerah-telemetry.seerah.workers.dev/v1/test/"

android {
    namespace = "app.seerah"

    defaultConfig {
        // Development ID; the owner fixes the final one before the first Play upload (ADR 0003).
        applicationId = "app.seerah"
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        buildConfig = true
    }

    androidResources {
        // Arabic is the only locale; the default resources are Arabic (res/resources.properties).
        generateLocaleConfig = true
    }

    buildTypes {
        release {
            // Debug-signed until the beta, so test builds install without a keystore (ADR 0004).
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles("preview-guard.pro", "telemetry-serialization.pro")
            buildConfigField("String", "UPDATE_INDEX_URL", "\"$stableUpdateIndexUrl\"")
            buildConfigField("String", "UPDATE_CHANNEL", "\"STABLE\"")
            buildConfigField("String", "TELEMETRY_BASE_URL", "\"$stableTelemetryBaseUrl\"")
            buildConfigField("String", "TELEMETRY_CHANNEL", "\"STABLE\"")
        }
        create("preview") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".preview"
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
            isShrinkResources = false
            matchingFallbacks += "debug"
        }
        debug {
            applicationIdSuffix = ".test"
            buildConfigField("String", "UPDATE_INDEX_URL", "\"$testUpdateIndexUrl\"")
            buildConfigField("String", "UPDATE_CHANNEL", "\"TEST\"")
            buildConfigField("String", "TELEMETRY_BASE_URL", "\"$testTelemetryBaseUrl\"")
            buildConfigField("String", "TELEMETRY_CHANNEL", "\"TEST\"")
        }
        named("benchmark") {
            // Benchmark snapshots release before this build script runs.
            proguardFiles("preview-guard.pro")
            buildConfigField("String", "UPDATE_INDEX_URL", "\"$stableUpdateIndexUrl\"")
            buildConfigField("String", "UPDATE_CHANNEL", "\"STABLE\"")
            buildConfigField("String", "TELEMETRY_BASE_URL", "\"\"")
            buildConfigField("String", "TELEMETRY_CHANNEL", "\"DISABLED\"")
        }
    }
    val signedBuildTypes = setOf("debug", "release", "benchmark", "nonMinifiedRelease", "benchmarkRelease")
    val noTelemetryBuildTypes = setOf("preview", "benchmark", "nonMinifiedRelease", "benchmarkRelease")
    sourceSets.configureEach {
        if (name in signedBuildTypes) {
            kotlin.directories += "src/signed/kotlin"
        }
        if (name == "debug") {
            kotlin.directories += "src/telemetry/kotlin"
        }
        if (name in noTelemetryBuildTypes) {
            kotlin.directories += "src/noTelemetry/kotlin"
        }
    }
    for (signedTest in listOf("testDebug", "testBenchmark")) {
        sourceSets.maybeCreate(signedTest).kotlin.directories += "src/testSigned/kotlin"
    }
    sourceSets.maybeCreate("testDebug").kotlin.directories += "src/testTelemetry/kotlin"
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        // Attach release-only telemetry bindings per-variant so Baseline Profile derivatives
        // (nonMinifiedRelease, benchmarkRelease) keep src/noTelemetry/kotlin without inheriting release sources.
        variant.sources.kotlin?.addStaticSourceDirectory("src/telemetry/kotlin")
    }
}

baselineProfile {
    mergeIntoMain = true
    automaticGenerationDuringBuild = false
}

// Release-derived Baseline Profile build types need the signed updater module too, while excluding :core:telemetry.
configurations.configureEach {
    if (name == "nonMinifiedReleaseImplementation" || name == "benchmarkReleaseImplementation") {
        defaultDependencies {
            add(project.dependencies.create(project(":core:update")))
            add(project.dependencies.create(libs.okhttp.client.get()))
        }
    }
    if (name.startsWith("nonMinifiedRelease") || name.startsWith("benchmarkRelease")) {
        exclude(group = "seerah.core", module = "telemetry")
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

    implementation(project(":core:analytics"))
    implementation(project(":core:content"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:model"))
    implementation(project(":core:navigation"))
    implementation(project(":core:session"))
    implementation(project(":core:ui"))
    implementation(project(":feature:explore"))
    implementation(project(":feature:index"))
    implementation(project(":feature:event"))
    implementation(project(":feature:settings"))
    debugImplementation(project(":core:telemetry"))
    releaseImplementation(project(":core:telemetry"))
    // Hilt's generated component names DataStore, which :core:telemetry's providers return.
    debugImplementation(libs.androidx.datastore.core)
    releaseImplementation(libs.androidx.datastore.core)
    debugImplementation(libs.kotlinx.serialization.json)
    releaseImplementation(libs.kotlinx.serialization.json)
    for (signedType in listOf("debug", "release", "benchmark")) {
        add("${signedType}Implementation", project(":core:update"))
        // Hilt's generated component names OkHttpClient, which :core:update's providers return.
        add("${signedType}Implementation", libs.okhttp.client)
    }
    // No code refers to it yet; it supplies the Hilt bindings that the restore step of a later phase injects.
    implementation(project(":core:userdata"))

    implementation(libs.androidx.activity)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.foundation.layout)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.runtime.annotation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.text)
    implementation(libs.androidx.compose.ui.unit)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.common)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.savedstate)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.core)
    runtimeOnly(libs.androidx.profileinstaller)

    // LeakCanary installs itself; no code refers to it.
    debugRuntimeOnly(libs.leakcanary)

    // JUnit, Robolectric and the Roborazzi screenshot tools come from the seerah.android.roborazzi plugin.
    testImplementation(project(":core:map"))
    testImplementation(project(":core:testing"))
    testDebugImplementation(project(":core:telemetry"))
    testDebugImplementation(project(":core:update"))
    testBenchmarkImplementation(project(":core:update"))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testDebugImplementation(libs.okhttp.mockwebserver)
    testDebugImplementation(libs.okhttp.tls)
    testDebugImplementation(libs.okio)
    // Only contributes the test activity to the debug manifest.
    debugRuntimeOnly(libs.androidx.compose.ui.test.manifest)
    add("previewRuntimeOnly", libs.androidx.compose.ui.test.manifest)
    // Compose tests launch ComponentActivity, which this artifact declares; benchmark unit tests need it too.
    benchmarkRuntimeOnly(libs.androidx.compose.ui.test.manifest)
    benchmarkImplementation(project(":core:map"))
    benchmarkImplementation(libs.androidx.core.ktx)
    benchmarkImplementation(libs.kotlinx.coroutines.core)

    baselineProfile(project(":benchmarks"))
}
