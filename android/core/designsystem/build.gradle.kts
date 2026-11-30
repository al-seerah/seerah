import javax.inject.Inject
import org.gradle.process.ExecOperations

plugins {
    alias(libs.plugins.seerah.android.library)
    alias(libs.plugins.seerah.android.library.compose)
    alias(libs.plugins.seerah.android.roborazzi)
}

android {
    namespace = "app.seerah.designsystem"
}

dependencies {
    api(libs.androidx.compose.foundation)
    api(libs.androidx.compose.runtime)
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.ui.graphics)
    api(libs.androidx.compose.ui.text)
    api(libs.androidx.compose.ui.unit)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.foundation.layout)
    implementation(libs.androidx.compose.runtime.annotation)
    implementation(libs.androidx.compose.ui.geometry)
    implementation(libs.androidx.compose.material3)
}

val generateSeerahTokens = tasks.register<GenerateSeerahTokens>("generateSeerahTokens") {
    generator.set(rootProject.layout.projectDirectory.file("../tools/design/generate_tokens.py"))
    tokenExport.set(layout.projectDirectory.file("tokens/penpot-tokens.json"))
    outputDirectory.set(layout.buildDirectory.dir("generated/designTokens/kotlin"))
}

androidComponents.onVariants { variant ->
    variant.sources.kotlin?.addGeneratedSourceDirectory(generateSeerahTokens, GenerateSeerahTokens::outputDirectory)
}

/** Compiles the approved Penpot export with the standard-library-only Python generator. */
@CacheableTask
abstract class GenerateSeerahTokens : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val generator: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val tokenExport: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @get:Inject
    abstract val execOperations: ExecOperations

    @TaskAction
    fun generate() {
        execOperations.exec {
            commandLine(
                "python3",
                generator.get().asFile,
                tokenExport.get().asFile,
                outputDirectory.file("app/seerah/designsystem/SeerahTokens.kt").get().asFile,
            )
        }
    }
}
