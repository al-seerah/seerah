# android

The Android project for the v1 app, built to [ADR 0003](../docs/adr/0003-v1-architecture-and-modules.md) (architecture and modules) and [ADR 0004](../docs/adr/0004-build-and-quality-tooling.md) (build and quality tooling). Standards: [docs/engineering.md](../docs/engineering.md).

## Layout

```text
android/
  build-logic/   convention plugins: the shared Gradle setup every module applies
  gradle/        version catalog (libs.versions.toml) and the Gradle wrapper
  app/           :app, the application module
  benchmarks/    :benchmarks, Macrobenchmarks and Baseline Profile generation for :app (see its README)
  core/analytics/ :core:analytics, pure-JVM opt-in telemetry contracts and 8 @SerialName events (see its README)
  core/content/  :core:content, offline package verification, PMTiles inspection, atomic storage, disposable Room 3 DB and ContentRepository (see its README)
  core/designsystem/ :core:designsystem, Penpot theme tokens, Arabic fonts and screenshot baselines (see its README)
  core/domain/   :core:domain, pure-JVM time resolution, certainty notes and follow-along engine (see its README)
  core/map/      :core:map, the map module: the only one that touches MapLibre (see its README)
  core/model/    :core:model, pure-JVM shared domain and map metadata models (see its README)
  core/navigation/ :core:navigation, shared @Serializable Navigation 3 route keys and adaptive panel scenes (see its README)
  core/session/  :core:session, app-scoped live exploration and follow-along state holder (see its README)
  core/telemetry/ :core:telemetry, opt-in usage analytics DataStore, lifecycle tracking, and Data Saver-aware OkHttp uploader (see its README)
  core/testing/  :core:testing, shared fakes and dispatcher rule for Android tests (see its README)
  core/ui/       :core:ui, Arabic-Indic numerals, Hijri dates, certainty-note strings and citations (see its README)
  core/update/   :core:update, signed index verification and resumable package transfers (see its README)
  core/userdata/ :core:userdata, local persistence for explore session, follow-along bookmark, display settings and reading progress (see its README)
  feature/event/   :feature:event, full event and situation reader, original texts, source sheets, copy/share and text size settings (see its README)
  feature/explore/ :feature:explore, persistent map shell, interactive timeline, year/place/event panels (see its README)
  feature/index/   :feature:index, phases and events chronological index, resume card, places directory and reading progress (see its README)
  feature/settings/ :feature:settings, settings, in-app feedback, package updates, sources and editions, privacy opt-in and notice, and D1/D12 first-launch download flow (see its README)
  spike/         the finished technical spike, a separate build (reference only)
```

Other modules from ADR 0003 (`core/*`, `feature/*`) are added as their first real code lands; until then they don't exist.

## Requirements

- JDK 21 and Python 3.11 or newer (for design token generation).
- Android SDK with platform 37.2 (Android 17). Point Gradle at it with `local.properties` (`sdk.dir=…`, not committed) or `ANDROID_HOME`.

The Android `check` task compiles a synthetic fixture for `:core:content:testPreviewUnitTest`. Install the content compiler dependencies (`jsonschema` and `ruamel.yaml`) from the repository root:

```sh
python3 -m pip install -r tools/content/requirements.in
```

When `.venv/bin/python` exists and is executable, Gradle selects it. Use that interpreter in the install command if you have a repository virtual environment.

## Commands

Run from `android/`:

```sh
./gradlew assembleDebug        # build a debug APK
./gradlew spotlessApply        # format Kotlin and Gradle files
./gradlew check                # lint (warnings fail), unit tests, module rules, licences
./gradlew :core:designsystem:verifyRoborazziDebug # verify the Day and Night theme screenshots
./gradlew :feature:explore:verifyRoborazziDebug # verify the explore shell and panels screenshots
./gradlew :feature:index:verifyRoborazziDebug   # verify the phases, places and progress index screenshots
./gradlew :feature:event:verifyRoborazziDebug   # verify the reader, source and text-settings screenshots
./gradlew :feature:settings:verifyRoborazziDebug # verify the settings, feedback, updates, sources, privacy and onboarding screenshots
./gradlew :app:verifyRoborazziDebug :app:verifyRoborazziPreview # verify startup and preview screens
./gradlew :benchmarks:assembleBenchmarkRelease # verify the Macrobenchmark and Baseline Profile module
./gradlew buildHealth          # unused or wrongly declared dependencies
./gradlew assembleRelease      # R8-shrunk release APK (debug-signed until the beta)
python3 ../tools/android/check_page_alignment.py app/build/outputs/apk/release/app-release.apk
python3 ../tools/android/check_no_trial_code.py app/build/outputs/apk/release/app-release.apk
python3 ../tools/android/check_no_content_preview.py app/build/outputs/apk/release/app-release.apk
python3 ../tools/android/check_release_channel.py app/build/outputs/apk/release/app-release.apk
python3 ../tools/android/check_trusted_keys.py --source-dir .. --apk app/build/outputs/apk/release/app-release.apk
python3 -m unittest discover -s ../tools/android/tests   # the release guards' own tests
./gradlew assembleBenchmark    # the benchmark APK, for measuring on devices
./gradlew assemblePreview      # the local content preview APK
```

## Build types

| Build type | Used for |
| --- | --- |
| `debug` | Development & test-channel verification (`app.seerah.test`, uploaded as `seerah-app-test` in CI): LeakCanary, no shrinking. Reads signed updates from the `test` channel (`https://seerah-updates.pages.dev/v1/test/`) and sends opt-in analytics/feedback to the `test` telemetry channel (`https://seerah-telemetry.seerah.workers.dev/v1/test/`). |
| `release` | The shipped app: R8-shrunk, debug-signed until the beta. Reads the `stable` channel (`https://seerah-updates.pages.dev/v1/stable/`) and sends opt-in analytics/feedback to the `stable` telemetry channel (`https://seerah-telemetry.seerah.workers.dev/v1/stable/`). Contains no map-trial code (`tools/android/check_no_trial_code.py` fails when its manifest names an `app.seerah.trial` component, ADR 0007 decision 10) and no RFC 8032 / test trusted package keys (`tools/android/check_trusted_keys.py` inspects both source resources and the release APK). |
| `benchmark` | Release-like build for measuring on devices (`:app:assembleBenchmark`, application ID `app.seerah.benchmark`). Never published. Reads the `stable` channel, like `release`, while binding `noTelemetry` stubs with zero telemetry code or endpoints. Runs on its own `TrialApplication` and hosts `TrialActivity` exclusively; its unit tests run with `check` (`:app:testBenchmarkUnitTest`). |
| `preview` | Local content authoring (`:app:assemblePreview`, `app.seerah.preview`). Debug-signed and debuggable, with no shrinking, update channel, telemetry code (`noTelemetry` stubs), `android.permission.INTERNET` permission, or artifact upload. |

The update index URL/channel and telemetry base URL/channel are `BuildConfig` fields set per build type in `app/build.gradle.kts`, so they are fixed at compile time. Telemetry builds (`debug` and `release`) include `:core:telemetry` and `OkHttpFeedbackGateway`, while `noTelemetry` builds (`preview`, `benchmark`, `nonMinifiedRelease`, and `benchmarkRelease`) bind no-op stubs and exclude `:core:telemetry`. The `preview` build omits the updater, strips `android.permission.INTERNET`, and leaves update fields unset. No runtime setting and no Gradle property can change them. The `benchmark` manifest removes `:core:update`'s WorkManager start-up initializer, so the map trial's measurements are unchanged.

CI (`.github/workflows/android.yml`) runs all of these on every push and pull request that touches `android/` (except the spike), verifies `build-logic` rules (`./gradlew -p build-logic check`), verifies the design system, feature, and app screenshots, tests token generation, runs the release guards and their tests, checks all four APKs for content test keys, checks preview isolation (manifest, resources, `INTERNET` permission, telemetry/update classes, and host strings) with `check_no_content_preview.py`, checks release/benchmark/test update and telemetry channel isolation with `check_release_channel.py`, checks 16 KB page alignment on the release and benchmark APKs, and attaches the release APK as `seerah-app`, the `test` build (`app.seerah.test`) as `seerah-app-test`, and the benchmark APK as `seerah-app-benchmark`.

The preview guard reads packaged resource names and DEX. For standard release and benchmark APK paths it also verifies the keep rules in `app/build/outputs/mapping/<variant>/configuration.txt`. Use `--r8-configuration` with the matching configuration file when checking a copied or renamed minified APK.

## Running the content preview

1. Build and install on a device or emulator with ADB enabled.

   ```sh
   cd android
   ./gradlew :app:assemblePreview
   adb install -r app/build/outputs/apk/preview/app-preview.apk
   cd ..
   ```

2. From the repository root, run the writer tool with the existing [content tool environment](../tools/content/README.md). Start with the synthetic example.

   ```sh
   .venv/bin/python tools/android/push_preview_content.py content/example
   ```

3. Open the **Seerah preview** launcher in Arabic. The app imports the current batch at startup. After transferring another batch, tap **Reload preview**. On a failed reload, the last good content remains available in the running app.

Give the tool a local authoring checkout for private drafts. Use `--serial` when more than one device is connected. The transfer uses `run-as` and the preview app's private no-backup directory. The app needs no storage permission. Old transferred batches remain local until preview app data is cleared. CI uses only the synthetic example.

## Running the map trial

The benchmark APK carries the map trial screen, launched from its own launcher icon "Map trial".

1. Download the artifact `seerah-app-benchmark` from the `Android` workflow run (or build it with `./gradlew assembleBenchmark`; the APK is in `app/build/outputs/apk/benchmark/`).
2. Install it. Its application ID is `app.seerah.benchmark`, so it installs beside the normal app without replacing it: `adb install app-benchmark.apk`.
3. Push each variant folder (a folder produced by the map pipeline) into the app's external files folder. Each one must land as `trial/<folder>/`, because the `<folder>/<view id>` selection value uses that folder name. Create the parent first, then push, for example:

   ```sh
   adb shell mkdir -p /sdcard/Android/data/app.seerah.benchmark/files/trial
   adb push zoom12 /sdcard/Android/data/app.seerah.benchmark/files/trial/zoom12
   ```

4. Open "Map trial" and pick the folder and view.

Two rules for the runs:

- **Runs that measure open time** (checklist item 11) must launch with the `app.seerah.trial.VIEW` intent extra set to `<folder>/<view id>` (for example `adb shell am start -S -W -n app.seerah.benchmark/app.seerah.trial.TrialActivity --es app.seerah.trial.VIEW <folder>/zoom12`), or with a valid last-used view already stored. Otherwise the view picker appears first and its waiting time is counted as open time. Force-stop the app before each open-time run (`-S` does this): open time is measured once per process, so a map opened in a process that was already running shows the earlier value or counts the time the process sat idle; the overlay marks such a reading "(from warm process)".
- **Do not rotate the device during a camera-path run.** Rotation recreates the screen and loses that run's results.

## Convention plugins

| Plugin | What it sets up |
| --- | --- |
| `seerah.android.application` | SDK levels (min 26, compile 37.2, target 37), Java 17 bytecode, lint with warnings as errors, Kotlin warnings as errors, R8 for release, the licence check, the module dependency rules, the MapLibre boundary, the `benchmark` build type and trial-code source-set isolation (app-shell spec D8) |
| `seerah.android.application.compose` | Compose compiler, Compose BOM and preview tooling |
| `seerah.android.library` | Like the application plugin for a library module: SDK levels, lint, Kotlin settings, the licence check, the MapLibre boundary and the `:core:map` → `:core:model` dependency rule (the module dependency rules run from `:app`) |
| `seerah.android.library.compose` | Compose compiler and Compose BOM for a library module, without preview tooling |
| `seerah.android.roborazzi` | Robolectric, Compose screenshot tests and per-variant Roborazzi baseline directories |
| `seerah.hilt` | Hilt with KSP (`api` for Android libraries so generated `@InstallIn` wrappers stay visible, `implementation` for `:app`) |
| `seerah.jvm.library` | Pure-JVM library module: Java 17 bytecode, Kotlin warnings as errors, the licence check, the MapLibre boundary and dependency analysis |

Feature conventions are added with the first module that needs them.

## Rules the build enforces

- **Module graph** (`assertModuleGraph`, part of `check`): features never depend on features; `core:model`, `core:designsystem`, and `core:analytics` depend on no internal module; `core:domain` and `core:map` depend only on `core:model` (where applicable); `core:telemetry` depends only on `core:analytics` and stays excluded from `preview`, `benchmark`, `nonMinifiedRelease`, and `benchmarkRelease` (`enforceContentPreviewOnlyInPreview`); `core:session` and `core:navigation` follow their ADR 0003 and ADR 0010 boundaries.
- **MapLibre boundary:** only `:core:map` may declare a MapLibre dependency, and `:core:map` may depend only on `:core:model`.
- **Content preview only in `preview`:** the app checks the resolved content library variant on compile and runtime classpaths. CI also checks the built APKs.
- **Trial code only in `benchmark`:** `enforceTrialCodeOnlyInBenchmark` keeps `app.seerah.trial` and `src/*Benchmark` source sets out of `main`, `release`, `debug`, and `preview`, and `tools/android/check_no_trial_code.py` verifies both manifest components and `<application android:name>` on the built release APK.
- **Test utilities:** only test configurations may depend on `:core:testing`.
- **Licences** (Licensee): runtime dependencies must be Apache-2.0, MIT, BSD-2-Clause or BSD-3-Clause.
- **Dependency health** (`buildHealth`): unused or misdeclared dependencies fail. The convention plugins apply the Dependency Analysis plugin to every module; the root build only configures it (ADR 0004).
- **Formatting** (Spotless with ktlint and Compose Rules, configured in the root `.editorconfig`).

## The app today

A single activity, laid out right to left whatever the device language, that shows the startup state of the installed packages. The map and the rest of the shell come in later phases ([app shell spec](../docs/design/v1-app-shell-spec.md)). In place:

- **Startup screens** (`app.seerah.startup`). `StartupViewModel` combines `ContentRepository.observeContentState()` with the installed map package (`PackageStorage.observeInstalled(MAP)`, and `readActiveMapMetadata` for an installed map; a read failure means the map is broken) into one `StartupUiState`. `StartupScreen` draws it with `:core:designsystem` and `StartupRoute` connects the two.

  | Content | Map | Shown |
  | --- | --- | --- |
  | Not installed | Any | Guided D1/D12 first-launch setup (`FirstLaunchRoute`: Welcome with D2a analytics opt-in toggle -> `checkNow()` -> combined content+map download -> verifying/install) in signed builds; local reload screen in `preview` |
  | Loading | Any | Loading |
  | Ready | Ready | `SeerahShell` hosting one persistent `ExploreRoute` (`:feature:explore`) with live map layers, Arabic labels, interactive bottom timeline, guided follow-along mode (`StoryStepPanel`, `StoryPausedBanner`, cold-start `ResumeStorySheet`, `Follow` routes/movements/time-lapse), and adaptive Navigation 3 panels (bottom sheets, compact full reader with docked `ReaderStoryBar` hiding map from accessibility, or `430.dp` tablet side pane) |
  | Ready | Not installed or broken | `SeerahShell` with a non-blocking "map not available" banner, chronological time browsing, guided follow-along reading and bookmark resume, and full `:feature:index` + `:feature:event` reading panels |
  | Ready | Still being read | Loading, so the notice does not flash on a healthy start. A slow map read never holds back the other rows |
  | Error | Any | The failure screen: needs a newer app, build defect (no trusted keys), not enough space (with the size when known, plus retry action), or content needs repair (with retry action) |

- **Start-up work** (`StartupCoordinator` and `SeerahSessionController`, started once per process by `MainActivity`; `benchmark` uses its own `TrialApplication` and omits `MainActivity`, so it gets none of this work): sweeps orphaned package files off the main thread (`PackageStorageMaintenance.cleanupOrphanedFiles()`), creates the update platform to reconcile pending downloads, restores saved time/focus/bookmark from DataStore via `:core:session`, attaches `:core:telemetry`'s `SessionLifecycleTracker` in `telemetry` builds, and on each start of `ProcessLifecycleOwner`, once the content is ready and the update platform exists, calls `UpdateRepository.checkIfDue()`.
- **Update & telemetry sources:** `UpdateConfig` is bound in `app.seerah.di.UpdateConfigModule` from the build type's `BuildConfig` fields, and `TelemetryEndpointConfig` / `AnalyticsTracker` / `AnalyticsConsentRepository` / `FeedbackGateway` are bound via `src/telemetry/kotlin` vs `src/noTelemetry/kotlin` (see Build types).
- Hilt, edge-to-edge, `configChanges` on `MainActivity` to preserve the MapLibre surface across rotation and multi-window resizes, Arabic as the only locale (`res/resources.properties`, generated locale config).
- Backup rules that exclude the content folder (`files/content/`, which also holds the map package); user-data backup awaits its open decision.
- Debug builds: StrictMode (logs main-thread disk and network use) and LeakCanary.
- Screenshot tests of every startup, explore, index, reader, settings, feedback, privacy, and onboarding screen (Day and Night, phone and tablet, font scales 1.0 and 2.0), verified in CI with Roborazzi (`:core:designsystem`, `:feature:explore`, `:feature:index`, `:feature:event`, `:feature:settings`, `:app`).
- A placeholder launcher icon until the logo is designed.

## Set up when first needed

Kept out until needed in later phases: Kover coverage (beyond unit-test modules) and Gradle Managed Devices for automated emulator runs; `:benchmarks` with Macrobenchmarks and Baseline Profiles is active in [`android/benchmarks/`](benchmarks/README.md).
