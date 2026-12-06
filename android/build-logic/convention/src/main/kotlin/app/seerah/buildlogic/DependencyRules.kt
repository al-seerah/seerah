package app.seerah.buildlogic

import app.cash.licensee.LicenseeExtension
import com.android.build.api.dsl.ApplicationExtension
import com.jraska.module.graph.assertion.GraphRulesExtension
import java.io.File
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.kotlin.dsl.configure

/** The only module allowed to depend on MapLibre (ADR 0003). */
private const val MAP_MODULE = ":core:map"
private const val MODEL_MODULE = ":core:model"
private const val MAPLIBRE_GROUP = "org.maplibre.gl"
private const val TRIAL_PACKAGE_PATH = "app/seerah/trial"

/** Configurations and source sets that belong to the `benchmark` build type, including its tests. */
private val BENCHMARK_CONFIGURATION = Regex("^(test|androidTest)?benchmark", RegexOption.IGNORE_CASE)

private const val TESTING_MODULE = ":core:testing"

// Test declarations start with the source-set name. AGP's test classpaths start with the variant.
private val TEST_CONFIGURATION = Regex(
    "(test|androidTest)([A-Z].*)?|[a-z][a-zA-Z0-9]*(AndroidTest|UnitTest|TestFixtures)[A-Z].*",
)

/** Licences a runtime dependency may carry (SPDX identifiers, ADR 0004). */
private val ALLOWED_LICENCES = listOf("Apache-2.0", "MIT", "BSD-2-Clause", "BSD-3-Clause")

/**
 * Module dependency rules from ADR 0003, checked by `assertModuleGraph` (part of `check`).
 * Every dependency between modules must match an `allowed` rule and no `restricted` rule.
 */
internal fun Project.configureModuleGraphRules() {
    extensions.configure<GraphRulesExtension> {
        maxHeight = 6
        allowed = arrayOf(
            ":app -> :(core|feature):.*",
            ":app -> :benchmarks",
            ":feature:.* -> :core:.*",
            ":core:.* -> :core:.*",
        )
        restricted = arrayOf(
            ":feature:.* -X> :feature:.*",
            ":core:model -X> :.*",
            ":core:designsystem -X> :.*",
            ":core:analytics -X> :core:.*",
            ":core:telemetry -X> :core:(content|designsystem|domain|map|navigation|session|ui|update|userdata)",
            ":core:domain -X> :core:(?!model$).*",
            ":core:map -X> :core:(?!model$).*",
            ":core:navigation -X> :core:(analytics|content|domain|map|session|telemetry|update|userdata)",
            ":core:session -X> :core:(designsystem|map|navigation|telemetry|ui|update)",
            ":core:ui -X> :core:(analytics|content|map|navigation|session|telemetry|update|userdata)",
        )
    }
}

/** Fails the build when a module other than `:core:map` declares a MapLibre dependency. */
internal fun Project.enforceMapLibreBoundary() {
    if (path == MAP_MODULE) return
    val modulePath = path
    configurations.configureEach {
        dependencies.configureEach {
            if (group == MAPLIBRE_GROUP) {
                throw GradleException(
                    "$modulePath depends on $group:$name. Only $MAP_MODULE may use MapLibre (ADR 0003).",
                )
            }
        }
    }
}

/**
 * Fails the build when `:core:map` declares a non-test project dependency on anything other than
 * `:core:model` (ADR 0003).
 */
internal fun Project.enforceMapOnlyDependsOnModel() {
    if (path != MAP_MODULE) return
    configurations.configureEach {
        if (TEST_CONFIGURATION.matches(name)) return@configureEach
        val configurationName = name
        dependencies.configureEach {
            if (this is ProjectDependency && path != MODEL_MODULE) {
                throw GradleException(
                    "$MAP_MODULE configuration $configurationName depends on $path. " +
                        "Only $MODEL_MODULE may be a production dependency of $MAP_MODULE (ADR 0003).",
                )
            }
        }
    }
}

/**
 * Replaces the earlier `enforceMapOnlyInBenchmark` rule (app-shell spec D8): `:core:map` ships in
 * the real app, while map-trial code (`app.seerah.trial` and the `benchmark` / `testBenchmark` /
 * `androidTestBenchmark` source sets) must stay strictly in `benchmark` and never reach `release`,
 * `debug`, `preview`, or `main`.
 */
internal fun Project.enforceTrialCodeOnlyInBenchmark() {
    val modulePath = path
    pluginManager.withPlugin("com.android.application") {
        afterEvaluate {
            val android = extensions.getByType(ApplicationExtension::class.java)
            val sourceSets = android.sourceSets.associate { sourceSet ->
                val dirs = sourceSet.kotlin.directories.map(::file) + sourceSet.java.directories.map(::file)
                sourceSet.name to dirs
            }
            validateTrialSourceSets(modulePath, sourceSets)
        }
    }
}

internal fun validateTrialSourceSets(modulePath: String, sourceSets: Map<String, Collection<File>>) {
    for ((sourceSetName, dirs) in sourceSets) {
        if (BENCHMARK_CONFIGURATION.containsMatchIn(sourceSetName)) continue
        for (dir in dirs) {
            val normalizedPath = dir.invariantSeparatorsPath
            if (normalizedPath.endsWith("/src/benchmark") || normalizedPath.contains("/src/benchmark/") ||
                normalizedPath.endsWith("/src/testBenchmark") || normalizedPath.contains("/src/testBenchmark/") ||
                normalizedPath.endsWith("/src/androidTestBenchmark") ||
                normalizedPath.contains("/src/androidTestBenchmark/")
            ) {
                throw GradleException(
                    "$modulePath sourceSet '$sourceSetName' includes benchmark directory $normalizedPath. " +
                        "Only benchmark source sets may include trial code (ADR 0007 D8).",
                )
            }
            if (!dir.isDirectory) continue
            val trialRoot = File(dir, TRIAL_PACKAGE_PATH)
            val hasTrialFiles = trialRoot.isDirectory &&
                trialRoot.walkTopDown().any { it.isFile }
            if (hasTrialFiles) {
                throw GradleException(
                    "$modulePath sourceSet '$sourceSetName' contains trial code under $TRIAL_PACKAGE_PATH in " +
                        "$normalizedPath. Trial code must stay in the benchmark build type only.",
                )
            }
        }
    }
}

/** Fails the build when a runtime dependency has a licence outside the allowed list. */
internal fun Project.configureLicences() {
    extensions.configure<LicenseeExtension> {
        ALLOWED_LICENCES.forEach(::allow)
    }
}

/** Keeps the shared test library off production classpaths. */
internal fun Project.enforceTestingOnlyInTests() {
    val modulePath = path
    configurations.configureEach {
        if (TEST_CONFIGURATION.matches(name)) return@configureEach
        val configurationName = name
        dependencies.configureEach {
            if (this is ProjectDependency && path == TESTING_MODULE) {
                throw GradleException(
                    "$modulePath configuration $configurationName depends on $TESTING_MODULE. " +
                        "Only test configurations may depend on it.",
                )
            }
        }
    }
}

private const val CONTENT_MODULE = ":core:content"
private const val TELEMETRY_MODULE = ":core:telemetry"
private const val UPDATE_MODULE = ":core:update"
private const val BUILD_TYPE_ATTRIBUTE = "com.android.build.api.attributes.BuildTypeAttr"
private const val PREVIEW_VARIANT = "preview"
private val NO_TELEMETRY_BUILD_TYPES = setOf(PREVIEW_VARIANT, "benchmark", "nonMinifiedRelease", "benchmarkRelease")

private val APP_CLASSPATH = Regex(
    "([a-z][a-zA-Z0-9]*?)(AndroidTest|UnitTest|TestFixtures)?(Compile|Runtime)Classpath",
)

/** Checks the variant actually selected for every edge to content, including transitive dependencies. */
internal fun Project.enforceContentPreviewOnlyInPreview() {
    val modulePath = path
    configurations.configureEach {
        val match = APP_CLASSPATH.matchEntire(name) ?: return@configureEach
        val configurationName = name
        val buildType = match.groupValues[1]
        val isTest = match.groupValues[2].isNotEmpty()
        incoming.afterResolve {
            val selections = resolutionResult.allDependencies.filterIsInstance<ResolvedDependencyResult>()
            val contentSelections = selections.filter {
                (it.selected.id as? ProjectComponentIdentifier)?.projectPath == CONTENT_MODULE
            }
            val preview = buildType == PREVIEW_VARIANT
            val allowed = if (preview) setOf(PREVIEW_VARIANT) else setOf("release", "debug")
            val unexpected = contentSelections.map { dependency ->
                val attributes = dependency.resolvedVariant.attributes
                val key = attributes.keySet().firstOrNull { it.name == BUILD_TYPE_ATTRIBUTE }
                key?.let { attributes.getAttribute(it).toString() } ?: "unspecified"
            }.filterNot { it in allowed }.toSet()
            if (unexpected.isNotEmpty() || (preview && !isTest && contentSelections.isEmpty())) {
                throw GradleException(
                    "$modulePath $configurationName must resolve $CONTENT_MODULE to $allowed " +
                        "(selected ${unexpected.ifEmpty { setOf("none") }}).",
                )
            }
            if (preview && !isTest && selections.any {
                    (it.selected.id as? ProjectComponentIdentifier)?.projectPath == UPDATE_MODULE
                }
            ) {
                throw GradleException("$modulePath $configurationName must exclude $UPDATE_MODULE.")
            }
            if (buildType in NO_TELEMETRY_BUILD_TYPES && !isTest && selections.any {
                    (it.selected.id as? ProjectComponentIdentifier)?.projectPath == TELEMETRY_MODULE
                }
            ) {
                throw GradleException("$modulePath $configurationName must exclude $TELEMETRY_MODULE.")
            }
        }
    }
}
