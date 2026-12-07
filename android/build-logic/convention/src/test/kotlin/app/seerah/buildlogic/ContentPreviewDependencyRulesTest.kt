package app.seerah.buildlogic

import kotlin.test.assertContains
import kotlin.test.assertFailsWith
import org.gradle.api.GradleException
import org.gradle.api.Named
import org.gradle.api.Project
import org.gradle.api.attributes.Attribute
import org.gradle.testfixtures.ProjectBuilder
import org.junit.Test

/** Test stand-in for AGP's named BuildTypeAttr. */
interface TestBuildType : Named

class ContentPreviewDependencyRulesTest {
    private val root = ProjectBuilder.builder().build()
    private val app = child("app", root)
    private val core = child("core", root)
    private val content = child("content", core)
    private val feature = child("feature", root)
    private val update = child("update", core)
    private val telemetry = child("telemetry", core)
    private val buildType = Attribute.of("com.android.build.api.attributes.BuildTypeAttr", String::class.java)

    @Test
    fun `preview selection is allowed only on preview classpaths`() {
        app.enforceContentPreviewOnlyInPreview()
        content.outgoing("preview")
        for (name in listOf("previewCompileClasspath", "previewRuntimeClasspath", "previewUnitTestRuntimeClasspath")) {
            app.consumer(name).dependencies.add(app.projectDependency(content, "preview"))
            app.configurations.getByName(name).resolve()
        }

        val signedClasspaths = listOf(
            "debugCompileClasspath",
            "releaseRuntimeClasspath",
            "benchmarkUnitTestCompileClasspath",
            "stagingRuntimeClasspath",
        )
        for (name in signedClasspaths) {
            app.consumer(name).dependencies.add(app.projectDependency(content, "preview"))
            assertRejected(name, "preview")
        }
    }

    @Test
    fun `a Gradle named build type is read correctly on signed and preview classpaths`() {
        app.enforceContentPreviewOnlyInPreview()
        val namedBuildType = Attribute.of(buildType.name, TestBuildType::class.java)
        content.configurations.create("preview") {
            isCanBeConsumed = true
            isCanBeResolved = false
            attributes.attribute(namedBuildType, content.objects.named(TestBuildType::class.java, "preview"))
        }

        app.consumer("releaseRuntimeClasspath").dependencies.add(app.projectDependency(content, "preview"))
        assertRejected("releaseRuntimeClasspath", "selected [preview]")

        val preview = app.consumer("previewRuntimeClasspath")
        preview.dependencies.add(app.projectDependency(content, "preview"))
        preview.resolve()
    }

    @Test
    fun `a signed classpath rejects a preview dependency behind an intermediate project`() {
        app.enforceContentPreviewOnlyInPreview()
        content.outgoing("preview")
        feature.outgoing("runtime").dependencies.add(feature.projectDependency(content, "preview"))
        app.consumer("releaseRuntimeClasspath").dependencies.add(app.projectDependency(feature, "runtime"))

        assertRejected("releaseRuntimeClasspath", "preview")
    }

    @Test
    fun `preview rejects missing or signed content`() {
        app.enforceContentPreviewOnlyInPreview()
        content.outgoing("debug")
        content.outgoing("preview")

        app.consumer("previewCompileClasspath")
        assertRejected("previewCompileClasspath", "none")

        app.consumer("previewRuntimeClasspath").dependencies.add(app.projectDependency(content, "debug"))
        assertRejected("previewRuntimeClasspath", "debug")

        val preview = app.consumer("previewUnitTestCompileClasspath")
        preview.dependencies.add(app.projectDependency(content, "preview"))
        preview.resolve()
    }

    @Test
    fun `preview runtime excludes transitive update work`() {
        app.enforceContentPreviewOnlyInPreview()
        content.outgoing("preview")
        update.outgoing("debug")
        feature.outgoing("runtime").dependencies.add(feature.projectDependency(update, "debug"))
        val runtime = app.consumer("previewRuntimeClasspath")
        runtime.dependencies.add(app.projectDependency(content, "preview"))
        runtime.dependencies.add(app.projectDependency(feature, "runtime"))

        assertRejected("previewRuntimeClasspath", ":core:update")
    }

    @Test
    fun `no-telemetry build types exclude telemetry module`() {
        app.enforceContentPreviewOnlyInPreview()
        content.outgoing("preview")
        content.outgoing("release")
        telemetry.outgoing("debug")

        val preview = app.consumer("previewRuntimeClasspath")
        preview.dependencies.add(app.projectDependency(content, "preview"))
        preview.dependencies.add(app.projectDependency(telemetry, "debug"))
        assertRejected("previewRuntimeClasspath", ":core:telemetry")

        for (classpath in listOf(
            "benchmarkRuntimeClasspath",
            "nonMinifiedReleaseRuntimeClasspath",
            "benchmarkReleaseRuntimeClasspath",
        )) {
            val consumer = app.consumer(classpath)
            consumer.dependencies.add(app.projectDependency(content, "release"))
            consumer.dependencies.add(app.projectDependency(telemetry, "debug"))
            assertRejected(classpath, ":core:telemetry")
        }
    }

    private fun assertRejected(name: String, detail: String) {
        val error = assertFailsWith<GradleException> { app.configurations.getByName(name).resolve() }
        val messages = generateSequence<Throwable>(error) { it.cause }.mapNotNull { it.message }.joinToString()
        assertContains(messages, name)
        assertContains(messages, detail)
    }

    private fun child(name: String, parent: Project) =
        ProjectBuilder.builder().withName(name).withParent(parent).build()

    private fun Project.outgoing(type: String) = configurations.create(type) {
        isCanBeConsumed = true
        isCanBeResolved = false
        attributes.attribute(buildType, type)
    }

    private fun Project.consumer(name: String) = configurations.create(name) {
        isCanBeConsumed = false
        isCanBeResolved = true
    }

    private fun Project.projectDependency(target: Project, configuration: String) =
        dependencies.project(mapOf("path" to target.path, "configuration" to configuration))
}
