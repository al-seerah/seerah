# Android update checker

`:core:update` checks signed content and map indexes. It verifies Ed25519 signatures over the exact bytes before parsing and compares the signed package versions with the active packages from `:core:content`.

- The host supplies one `UpdateConfig` at build time with an HTTPS index directory and the expected channel. The app shell will supply this when it wires the checker.
- `UpdateRepository.checkIfDue()` is the foreground entry point. It observes the daily check interval and Android's validated network and data restriction signals. `checkNow()` serves an explicit user request.
- The accepted index, its signer, and the last successful check are saved together in channel-specific DataStore state under the app's no-backup directory. An unsuccessful check keeps the previous accepted state. Restoring an offer verifies the signed bytes again.
- The repository checks availability and size. The resumable transfer runners and their device tests are planned for Phase 3.

Run the checker and installer unit tests from `android/`.

```sh
./gradlew :core:update:testDebugUnitTest :core:content:testDebugUnitTest
```

The checker tests use the [host-generated signed fixtures](../../../tools/packages/README.md#android-test-fixtures), real file storage, and an intercepted HTTP client. The [update specification](../../../docs/design/v1-update-spec.md) describes the remaining Android and device gates.
