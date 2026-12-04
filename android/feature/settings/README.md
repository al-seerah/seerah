# :feature:settings

Settings, offline package updates, bibliography sources and editions, privacy disclosure, open-source and map notices, and D1/D12 first-launch download setup ([v1-app-shell-spec](../../../docs/design/v1-app-shell-spec.md#phase-5-settings-updates-and-first-launch)).

## Boundary

`:feature:settings` does **not** depend on `:core:update`. Instead, it defines `SettingsUpdateGateway`, which is implemented by `SignedSettingsUpdateGateway` in `:app` (`signed` build types) and by a no-op stub in `preview` so local preview APKs remain isolated from updater code (`tools/android/check_no_content_preview.py`).

## Verification

Run from `android/`:

```sh
./gradlew :feature:settings:testDebugUnitTest :feature:settings:lintDebug
./gradlew :feature:settings:verifyRoborazziDebug
```
