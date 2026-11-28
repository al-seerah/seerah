plugins {
    alias(libs.plugins.seerah.android.library)
    alias(libs.plugins.seerah.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.seerah.update"
    sourceSets.getByName("test").resources.srcDir("../content/src/test/resources")
}

dependencies {
    api(project(":core:content"))
    api(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.datastore.core)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp.client)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
}
