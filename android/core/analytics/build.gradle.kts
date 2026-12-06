plugins {
    alias(libs.plugins.seerah.jvm.library)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(libs.androidx.lifecycle.common)
    api(libs.kotlinx.coroutines.core)
    api(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
}
