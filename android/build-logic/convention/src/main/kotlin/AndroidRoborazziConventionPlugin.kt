import app.seerah.buildlogic.library
import app.seerah.buildlogic.libs
import com.android.build.api.dsl.CommonExtension
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import io.github.takahirom.roborazzi.RoborazziExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/** Configures host-rendered Compose screenshots and their versioned PNG baselines. */
class AndroidRoborazziConventionPlugin : Plugin<Project> {
    @OptIn(ExperimentalRoborazziApi::class)
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("io.github.takahirom.roborazzi")
            extensions.configure<RoborazziExtension> {
                outputDir.set(layout.projectDirectory.dir("src/test/snapshots"))
                separateOutputDirs.set(true)
            }
            extensions.configure<CommonExtension> {
                testOptions.unitTests.all {
                    it.systemProperty(
                        "roborazzi.record.filePathStrategy",
                        "relativePathFromRoborazziContextOutputDirectory",
                    )
                }
            }
            dependencies {
                add("testImplementation", libs.library("androidx-compose-ui-test"))
                add("testRuntimeOnly", libs.library("androidx-compose-ui-test-manifest"))
                add("testImplementation", libs.library("junit4"))
                add("testImplementation", libs.library("robolectric"))
                add("testImplementation", libs.library("robolectric-annotations"))
                add("testImplementation", libs.library("robolectric-shadows"))
                add("testImplementation", libs.library("roborazzi-core"))
                add("testImplementation", libs.library("roborazzi-capture"))
            }
        }
    }
}
