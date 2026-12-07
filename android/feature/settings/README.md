# :feature:settings

Settings, in-app feedback, offline package updates, bibliography sources and editions, privacy disclosure and opt-in analytics toggle, open-source and map notices, and D1/D12 first-launch download setup ([v1-app-shell-spec](../../../docs/design/v1-app-shell-spec.md#phase-5-settings-updates-and-first-launch), [v1-feedback-and-analytics-spec](../../../docs/design/v1-feedback-and-analytics-spec.md)).

## Boundary

`:feature:settings` does **not** depend on `:core:update`, `:core:telemetry`, or `okhttp-client`. Instead, it defines `SettingsUpdateGateway` and `FeedbackGateway` (backed by `:core:analytics`'s `AnalyticsConsentRepository` and local `FeedbackDraftStore` draft persistence under `noBackupFilesDir/feedback/draft.json`), which are bound to live implementations in `:app` (`signed` / `telemetry` source sets) and to no-op/unsupported stubs in isolated build types (`preview` / `noTelemetry`) so local preview and benchmark APKs remain isolated (`tools/android/check_no_content_preview.py`, `tools/android/check_release_channel.py`).

## Verification

Run from `android/`:

```sh
./gradlew :feature:settings:testDebugUnitTest :feature:settings:lintDebug
./gradlew :feature:settings:verifyRoborazziDebug
```
