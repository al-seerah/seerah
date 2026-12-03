package app.seerah.buildlogic

import java.io.File
import kotlin.test.assertContains
import kotlin.test.assertFailsWith
import org.gradle.api.GradleException
import org.gradle.testfixtures.ProjectBuilder
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DependencyRulesTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val root = ProjectBuilder.builder().build()
    private val app = ProjectBuilder.builder().withName("app").withParent(root).build()
    private val core = ProjectBuilder.builder().withName("core").withParent(root).build()
    private val map = ProjectBuilder.builder().withName("map").withParent(core).build()
    private val model = ProjectBuilder.builder().withName("model").withParent(core).build()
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

    @Test
    fun `map module may depend only on model in production configurations`() {
        map.enforceMapOnlyDependsOnModel()
        val domain = ProjectBuilder.builder().withName("domain").withParent(core).build()

        map.configurations.create("api")
        map.dependencies.add("api", map.dependencies.project(mapOf("path" to model.path)))

        map.configurations.create("testImplementation")
        map.dependencies.add("testImplementation", map.dependencies.project(mapOf("path" to testing.path)))

        map.configurations.create("implementation")
        val failure = assertFailsWith<GradleException> {
            map.dependencies.add("implementation", map.dependencies.project(mapOf("path" to domain.path)))
        }
        assertContains(failure.message.orEmpty(), ":core:map")
        assertContains(failure.message.orEmpty(), ":core:domain")
    }

    @Test
    fun `trial source validation allows trial files only in benchmark source sets`() {
        val projectRoot = tempFolder.newFolder("app")
        val benchmarkDir = File(projectRoot, "src/benchmark/kotlin").apply { mkdirs() }
        val trialDir = File(benchmarkDir, "app/seerah/trial").apply { mkdirs() }
        File(trialDir, "TrialActivity.kt").writeText("package app.seerah.trial\n")
        val mainDir = File(projectRoot, "src/main/kotlin").apply { mkdirs() }

        validateTrialSourceSets(
            modulePath = ":app",
            sourceSets = mapOf(
                "main" to listOf(mainDir),
                "benchmark" to listOf(benchmarkDir),
                "testBenchmark" to listOf(File(projectRoot, "src/testBenchmark/kotlin")),
            ),
        )

        val leakedDir = File(projectRoot, "src/release/kotlin/app/seerah/trial").apply { mkdirs() }
        File(leakedDir, "Leak.kt").writeText("package app.seerah.trial\n")
        val leakedSrcFailure = assertFailsWith<GradleException> {
            validateTrialSourceSets(
                modulePath = ":app",
                sourceSets = mapOf("release" to listOf(File(projectRoot, "src/release/kotlin"))),
            )
        }
        assertContains(leakedSrcFailure.message.orEmpty(), "release")
        assertContains(leakedSrcFailure.message.orEmpty(), "app/seerah/trial")

        val sharedDirFailure = assertFailsWith<GradleException> {
            validateTrialSourceSets(
                modulePath = ":app",
                sourceSets = mapOf("debug" to listOf(benchmarkDir)),
            )
        }
        assertContains(sharedDirFailure.message.orEmpty(), "debug")
        assertContains(sharedDirFailure.message.orEmpty(), "src/benchmark")
    }
}
