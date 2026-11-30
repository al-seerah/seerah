package app.seerah.buildlogic

import kotlin.test.assertContains
import kotlin.test.assertFailsWith
import org.gradle.api.GradleException
import org.gradle.testfixtures.ProjectBuilder
import org.junit.Test

class DependencyRulesTest {
    private val root = ProjectBuilder.builder().build()
    private val app = ProjectBuilder.builder().withName("app").withParent(root).build()
    private val core = ProjectBuilder.builder().withName("core").withParent(root).build()
    private val testing = ProjectBuilder.builder().withName("testing").withParent(core).build()

    @Test
    fun `testing dependencies are allowed in test configurations`() {
        app.enforceTestingOnlyInTests()

        val testConfigurations = listOf(
            "testImplementation",
            "testBenchmarkRuntimeOnly",
            "androidTestDebugImplementation",
            "debugAndroidTestCompileClasspath",
            "benchmarkUnitTestRuntimeClasspath",
        )
        for (name in testConfigurations) {
            app.configurations.create(name)
            app.dependencies.add(name, app.dependencies.project(mapOf("path" to testing.path)))
        }
    }

    @Test
    fun `testing dependencies are rejected in production configurations`() {
        app.enforceTestingOnlyInTests()

        for (name in listOf(
            "implementation",
            "debugImplementation",
            "releaseRuntimeOnly",
            "benchmarkApi",
            "testingImplementation",
        )) {
            app.configurations.create(name)

            val failure = assertFailsWith<GradleException> {
                app.dependencies.add(name, app.dependencies.project(mapOf("path" to testing.path)))
            }
            assertContains(failure.message.orEmpty(), ":app")
            assertContains(failure.message.orEmpty(), name)
            assertContains(failure.message.orEmpty(), testing.path)
        }
    }

    @Test
    fun `other production project dependencies remain allowed`() {
        app.enforceTestingOnlyInTests()
        app.configurations.create("implementation")

        app.dependencies.add("implementation", app.dependencies.project(mapOf("path" to core.path)))
    }
}
