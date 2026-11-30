package app.seerah.buildlogic

import app.cash.licensee.LicenseeExtension
import com.jraska.module.graph.assertion.GraphRulesExtension
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.kotlin.dsl.configure

/** The only module allowed to depend on MapLibre (ADR 0003). */
private const val MAP_MODULE = ":core:map"
private const val MAPLIBRE_GROUP = "org.maplibre.gl"

/** Configurations that belong to the `benchmark` build type, including its test configurations. */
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
            ":feature:.* -> :core:.*",
            ":core:.* -> :core:.*",
        )
        restricted = arrayOf(
            ":feature:.* -X> :feature:.*",
            ":core:model -X> :.*",
            ":core:designsystem -X> :.*",
            ":core:domain -X> :core:(content|userdata|map|designsystem|ui|navigation|update)",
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
 * Fails the build when `:app` declares a project dependency on `:core:map` in a configuration
 * that does not belong to the `benchmark` build type. A configuration belongs to it when its name
 * starts with `benchmark`, `testBenchmark` or `androidTestBenchmark` (case-insensitive), so the map
 * trial can never reach the release build.
 */
internal fun Project.enforceMapOnlyInBenchmark() {
    configurations.configureEach {
        if (BENCHMARK_CONFIGURATION.containsMatchIn(name)) return@configureEach
        val configurationName = name
        dependencies.configureEach {
            if (this is ProjectDependency && path == MAP_MODULE) {
                throw GradleException(
                    "Configuration $configurationName declares $MAP_MODULE. " +
                        "Only the benchmark build type may depend on it.",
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
private const val UPDATE_MODULE = ":core:update"
private const val BUILD_TYPE_ATTRIBUTE = "com.android.build.api.attributes.BuildTypeAttr"
private const val PREVIEW_VARIANT = "preview"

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
        }
    }
}
