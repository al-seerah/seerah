# :core:navigation

Shared `@Serializable` Navigation 3 route keys for the Seerah shell ([ADR 0003](../../../docs/adr/0003-v1-architecture-and-modules.md), [app shell spec](../../../docs/design/v1-app-shell-spec.md#panels-and-navigation)).

## Responsibilities

- Defines `SeerahRouteKey` (`NavKey`) subtypes for all top-level and secondary panel destinations (`IndexKey`, `EventKey`, `SituationKey`, `PlaceKey`, `SourceKey`, `YearKey`, `SettingsKey`, `UpdatesKey`, `SourcesAndEditionsKey`, `PrivacyKey`, `TextSettingsKey`).
- Provides `SeerahNavigationSerializersModule` for polymorphic `NavKey` / `SeerahRouteKey` state saving across configuration changes and process death.

## Verification

Run unit tests with:

```sh
./gradlew :core:navigation:testDebugUnitTest
```
