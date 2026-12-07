# :core:navigation

Shared `@Serializable` Navigation 3 route keys for the Seerah shell ([ADR 0003](../../../docs/adr/0003-v1-architecture-and-modules.md), [app shell spec](../../../docs/design/v1-app-shell-spec.md#panels-and-navigation)).

## Responsibilities

- Defines `SeerahRouteKey` (`NavKey`) subtypes for all top-level and secondary panel destinations (`IndexKey`, `EventKey`, `SituationKey`, `PlaceKey`, `SourceKey`, `YearKey`, `SettingsKey`, `UpdatesKey`, `SourcesAndEditionsKey`, `PrivacyKey`, `FeedbackKey`, `TextSettingsKey`).
- Provides `SeerahNavigationSerializersModule` for polymorphic `NavKey` / `SeerahRouteKey` state saving across configuration changes and process death.
- Provides `SeerahPanelSceneStrategy` (`SeerahPanelScenes.kt`) for adaptive Navigation 3 panel scenes: non-modal compact bottom sheet (`< 600.dp`), compact full reader (`coversMap = true`), and floating start-edge tablet side pane (`>= 600.dp`, `430.dp`).

## Verification

Run unit tests with:

```sh
./gradlew :core:navigation:testDebugUnitTest
```
