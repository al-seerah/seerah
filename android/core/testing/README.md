# Shared Android test utilities

Add `testImplementation(project(":core:testing"))` for local tests or `androidTestImplementation(project(":core:testing"))` for instrumented tests. The module exposes JUnit 4, coroutine test tools and Turbine. JUnit 4 is EPL-1.0, allowed here only because this module never ships (a build rule keeps it off production classpaths).

- `MainDispatcherRule` installs a `TestDispatcher` for `Dispatchers.Main` and restores Main after each test.
- `FakeContentRepository` exposes a mutable content state and per-ID event and story results that default to `NotFound`.
- `FakePackageStorage` controls each package slot independently and returns a configurable map metadata result.
- `FakePackageStorageMaintenance` counts cleanup calls and returns a configurable cleanup result.
- `FakeUserDataRepository` stores an explore session in memory and injects independent read and write failures.
- `FakeUpdateRepository` records repository calls in order, returns configurable results and exposes a mutable update state.

The `exampleExplorationCorpus`, `exampleInstalledPackageInfo` and `exampleMapMetadata` factories provide synthetic inputs for startup tests. The corpus uses the [content example](../../../content/example/).
