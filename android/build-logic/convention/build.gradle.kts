plugins {
    `kotlin-dsl`
}

group = "app.seerah.buildlogic"

dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.compose.gradlePlugin)
    compileOnly(libs.dependencyAnalysis.gradlePlugin)
    compileOnly(libs.hilt.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.ksp.gradlePlugin)
    compileOnly(libs.licensee.gradlePlugin)
    compileOnly(libs.moduleGraphAssert.gradlePlugin)
    compileOnly(libs.roborazzi.gradlePlugin)
    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "seerah.android.application"
            implementationClass = "AndroidApplicationConventionPlugin"
        }
        register("androidApplicationCompose") {
            id = "seerah.android.application.compose"
            implementationClass = "AndroidApplicationComposeConventionPlugin"
        }
        register("androidLibrary") {
            id = "seerah.android.library"
            implementationClass = "AndroidLibraryConventionPlugin"
        }
        register("androidLibraryCompose") {
            id = "seerah.android.library.compose"
            implementationClass = "AndroidLibraryComposeConventionPlugin"
        }
        register("androidRoborazzi") {
            id = "seerah.android.roborazzi"
            implementationClass = "AndroidRoborazziConventionPlugin"
        }
        register("hilt") {
            id = "seerah.hilt"
            implementationClass = "HiltConventionPlugin"
        }
        register("jvmLibrary") {
            id = "seerah.jvm.library"
            implementationClass = "JvmLibraryConventionPlugin"
        }
    }
}
