# Android package updates

`:core:update` verifies signed content and map indexes, reports available updates, and downloads the exact package versions approved by the user. `:core:content` installs each verified archive atomically.

- The app shell supplies a build-time `UpdateConfig` with an HTTPS index directory and the expected channel when it wires the updater.
- `checkIfDue()` applies the daily interval and Android's data restrictions on foreground entry. `checkNow()` serves an explicit user request.
- `startDownload(offerId)` and `resumeDownload()` are called from visible user actions. `cancelDownload()` revokes the current attempt. Android 14 and above use JobScheduler's user-initiated jobs. Android 8–13 use a foreground WorkManager worker.
- WorkManager initializes at process startup with job IDs 42000–43999. The user-initiated job uses ID 41008. Android Startup applies this configuration in the isolated test host and in apps that include the updater. See [WorkManager initialization](https://developer.android.com/reference/androidx/work/WorkManager#initialize(android.content.Context,androidx.work.Configuration)).
- The accepted index, authorized transfer and partial archive live in the channel-specific no-backup directory. Resume checks the approved package identities against the latest signed index. The installed slot determines whether a package still needs work after a restart.

## Verification

Run from `android/` with the Android SDK and the pinned dependencies available.

```sh
./gradlew :core:update:testDebugUnitTest :core:content:testDebugUnitTest
./gradlew :core:update:connectedDebugAndroidTest
./gradlew :core:update:connectedDebugAndroidTest -Pseerah.minifyUpdateAndroidTest=true
```

The isolated device test installs synthetic content v1 and uses a test-only HTTPS server to interrupt the v2 transfer, then verifies that the retry requests the remaining bytes and activates v2. The test exercises JobScheduler on Android 14+ and WorkManager on Android 8–13. The production shell wiring and the approved device verification scope are tracked in the [update specification](../../../docs/design/v1-update-spec.md). The [host fixture generator](../../../tools/packages/README.md#android-test-fixtures) provides the signed archives.

The minification flag exercises R8 on the debuggable test target. Android Gradle Plugin disables optimization and obfuscation for that target. The smoke build keeps the Hilt module classes and provider methods referenced by the separately compiled test component.
