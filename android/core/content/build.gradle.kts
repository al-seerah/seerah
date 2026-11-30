plugins {
    alias(libs.plugins.seerah.android.library)
    alias(libs.plugins.seerah.hilt)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.room3)
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

val repository = rootProject.layout.projectDirectory.dir("..")
val previewFixture = layout.buildDirectory.dir("generated/preview-test-content")
val compilePreviewTestContent = tasks.register<Exec>("compilePreviewTestContent") {
    val example = repository.dir("content/example")
    val validator = repository.file("tools/validate_content.py")
    val localPython = repository.file(".venv/bin/python").asFile
    val python = if (localPython.canExecute()) localPython.absolutePath else "python3"

    inputs.dir(example)
    inputs.file(validator)
    inputs.dir(repository.dir("content/schema"))
    inputs.dir(repository.dir("tools/content/src"))
    outputs.dir(previewFixture)
    commandLine(
        python,
        validator.asFile.absolutePath,
        example.asFile.absolutePath,
        "--compile",
        previewFixture.get().asFile.absolutePath,
    )
}

android {
    namespace = "app.seerah.content"
    defaultConfig {
        consumerProguardFiles("consumer-rules.pro")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    sourceSets.getByName("androidTest").resources.srcDir("src/test/resources")
    buildTypes.create("preview") { matchingFallbacks += "debug" }
    for (signedType in listOf("debug", "release")) {
        sourceSets.named(signedType) { kotlin.directories += "src/signed/kotlin" }
    }
    testOptions.unitTests.all {
        if (it.name == "testPreviewUnitTest") {
            it.dependsOn(compilePreviewTestContent)
            it.systemProperty("seerah.previewFixture", previewFixture.get().asFile.absolutePath)
        }
    }

    if (providers.gradleProperty("seerah.minifyContentAndroidTest").orNull == "true") {
        buildTypes.getByName("debug") {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "consumer-rules.pro",
                "r8-smoke-keep.pro",
            )
        }
    }
}

androidComponents {
    beforeVariants(selector().withBuildType("preview")) {
        it.hostTests[com.android.build.api.variant.HostTestBuilder.UNIT_TEST_TYPE]?.enable = true
    }
}

dependencies {
    api(project(":core:model"))
    api(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.core)
    implementation(libs.androidx.room3.common)
    implementation(libs.androidx.room3.runtime)
    implementation(libs.androidx.sqlite)
    implementation(libs.androidx.sqlite.framework)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.tink.android)
    ksp(libs.androidx.room3.compiler)

    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testRuntimeOnly(libs.robolectric)

    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.junit4)
    androidTestImplementation(libs.kotlin.test)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestRuntimeOnly(libs.androidx.test.runner)
}
