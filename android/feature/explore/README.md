# :feature:explore

The main map exploration feature ([v1-app-shell-spec](../../../docs/design/v1-app-shell-spec.md#phase-2-the-map-and-time)).

## Contents

- `ExploreRoute` & `ExploreScreen`: persistent full-screen map container, mobile/tablet
  header bar, floating layer-options and reset-north buttons, metric scale bar,
  contextual banners, situation cards, and interactive bottom `ExploreTimeBar`.
- `SnapshotToMapSceneMapper`: converts domain `ResolvedMapSnapshot` and `MapCameraCommand`
  into `:core:map` `MapScene` and `MapCameraRequest` values, including T2/T4 rename and
  appearance detection and off-map/unknown camera guards.
- `YearChangesResolver`: computes yearly event lists, unlocated events, and map
  transitions (`PlaceRenamed`, `PlaceAppeared`, `AreaChanged`).
- Sub-panels & overlays: `MapOptionsSheet`, `YearSummarySheet`, `YearPickerContent`,
  `YearPageScreen`, `PlaceSheet`, `EventSheet` (including certainty disclosures),
  `VerseAndPlaceDialog`, and `StoryReplaceDialog`.

## Verification

- `./gradlew :feature:explore:testDebugUnitTest :feature:explore:lintDebug --console=plain`
- `./gradlew :feature:explore:verifyRoborazziDebug --console=plain`
