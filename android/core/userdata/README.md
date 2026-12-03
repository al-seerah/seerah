# :core:userdata

Local storage for the explore session, display settings, and reading progress. See the [v1 user data spec](../../../docs/design/v1-userdata-spec.md) and [app shell spec](../../../docs/design/v1-app-shell-spec.md).

- `UserDataRepository`: saves time, focus, and follow-along bookmark at `filesDir/datastore/explore-session.json`.
- `DisplaySettingsRepository`: saves reader text size (`ReaderTextSize`) separately at `filesDir/datastore/display-settings.json`.
- `ReadingProgressRepository` & `ReadingProgressCalculator`: tracks opened events/situations and skipped `skippable` phases (D3) at `filesDir/datastore/reading-progress.json`.
- Every store uses atomic DataStore transactions, rejects unknown fields cleanly, and preserves unreadable or newer-version files untouched.

## Test

Run from `android/`.

```sh
./gradlew :core:userdata:testDebugUnitTest
./gradlew :core:userdata:connectedDebugAndroidTest
```
