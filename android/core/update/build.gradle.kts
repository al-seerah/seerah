plugins {
    alias(libs.plugins.seerah.android.library)
    alias(libs.plugins.seerah.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.seerah.update"
    defaultConfig {
        consumerProguardFiles("consumer-rules.pro")
        testInstrumentationRunner = "app.seerah.update.UpdateTestRunner"
    }
    sourceSets.getByName("test").resources.srcDir("../content/src/test/resources")
    sourceSets.getByName("androidTest").resources.srcDir("../content/src/test/resources")

    if (providers.gradleProperty("seerah.minifyUpdateAndroidTest").orNull == "true") {
        buildTypes.getByName("debug") {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "r8-smoke-keep.pro")
        }
    }
}

dependencies {
    api(project(":core:content"))
    api(libs.androidx.startup.runtime)
    api(libs.androidx.work.runtime)
    api(libs.kotlinx.coroutines.core)
    api(libs.okhttp.client)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.datastore.core)
    implementation(libs.guava.listenablefuture)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)
    runtimeOnly(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.monitor)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.hilt.android.testing)
    androidTestImplementation(libs.junit4)
    androidTestImplementation(libs.kotlin.test)
    androidTestImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(libs.okhttp.tls)
    androidTestImplementation(libs.okio)
    androidTestImplementation(libs.tink.android)
    kspAndroidTest(libs.hilt.compiler)
}
