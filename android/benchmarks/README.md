# :benchmarks

Macrobenchmarks and Baseline Profile generation for `:app` ([ADR 0003](../../docs/adr/0003-v1-architecture-and-modules.md), [ADR 0004](../../docs/adr/0004-build-and-quality-tooling.md)).

## What lives here

- `StartupBenchmark` — cold launch `StartupTimingMetric` across `CompilationMode.None()` and `CompilationMode.Partial()`.
- `ExploreMapBenchmark` — explore shell `FrameTimingMetric` across pan gestures.
- `BaselineProfileGenerator` — generates the AOT startup + explore Baseline Profile merged into `:app`.

## Commands

Run from `android/` with a rooted or Android 13+ (API 33+) test device connected over ADB (Galaxy A54, Oppo A55, Huawei MatePad 11.5):

```sh
./gradlew :benchmarks:assembleBenchmarkRelease          # verify benchmark APK compilation in CI/local host
./gradlew :app:generateBaselineProfile                 # generate and copy Baseline Profile into :app
./gradlew :benchmarks:connectedBenchmarkReleaseAndroidTest  # run startup and map frame benchmarks on device
```
