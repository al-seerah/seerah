# :core:telemetry

Signed-build usage analytics runtime (`app.seerah.telemetry`), linked **only** into `debug` and `release` builds ([ADR 0010](../../../docs/adr/0010-feedback-and-analytics.md)). `DependencyRules.kt` excludes this module from `preview`, `benchmark`, `nonMinifiedRelease`, and `benchmarkRelease`.

## Responsibilities

- Persists opt-in consent (`false` by default), random install UUID, foreground session checkpoint, and bounded event queue (`<= 500` events / `<= 256 KiB`) in `context.noBackupFilesDir/analytics/state.json`.
- Attaches to `StartupCoordinator` lifecycle for monotonic foreground session timing and swipe-kill recovery.
- Uploads batches (`<= 50` events) over HTTPS with `User-Agent: Seerah-Telemetry/1`, Data Saver / background-data checks, `429` + `5xx` exponential backoff, and immediate queue erasure + call cancellation on opt-out.

## Verification

```sh
./gradlew :core:telemetry:testDebugUnitTest :core:telemetry:lintDebug
```
