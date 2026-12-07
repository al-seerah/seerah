pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "seerah"

// Modules are added when their first real code lands (ADR 0003).
// The spike in spike/ is a separate build and is not included here.
include(":app")
include(":benchmarks")
include(":core:analytics")
include(":core:content")
include(":core:designsystem")
include(":core:domain")
include(":core:map")
include(":core:model")
include(":core:navigation")
include(":core:session")
include(":core:telemetry")
include(":core:testing")
include(":core:ui")
include(":core:update")
include(":core:userdata")
include(":feature:explore")
include(":feature:index")
include(":feature:event")
include(":feature:settings")
