# :feature:explore

The main map exploration and follow-along feature ([v1-app-shell-spec](../../../docs/design/v1-app-shell-spec.md#phase-4-follow-along)).

## Contents

- `ExploreRoute` & `ExploreScreen`: persistent full-screen map container, mobile/tablet
  header bar, floating layer-options and reset-north buttons, metric scale bar,
  contextual banners, situation cards, interactive bottom `ExploreTimeBar`, and
  Phase 4 follow-along overlays (`StoryStepPanel`, `StoryPausedBanner`, and
  cold-start `ResumeStorySheet` without auto-play).
- `SnapshotToMapSceneMapper`: converts domain `ResolvedMapSnapshot` and `MapCameraCommand`
  into `:core:map` `MapScene` and `MapCameraRequest` values, including T2/T4 rename and
  appearance detection, numbered route stations with progressive reveal, directed
  movement arrows (along documented routes or direct fallbacks), focus-mode dimming,
  highlighted areas, `FollowRoute` camera framing, and off-map/unknown camera guards.
- `YearChangesResolver`: computes yearly event lists, unlocated events, and map
  transitions (`PlaceRenamed`, `PlaceAppeared`, `AreaChanged`).
- Sub-panels & overlays: `MapOptionsSheet`, `YearSummarySheet`, `YearPickerContent`,
  `YearPageScreen`, `PlaceSheet`, `EventSheet` (including certainty disclosures),
  `VerseAndPlaceDialog`, and `StoryReplaceDialog`.

## Verification

- `./gradlew :feature:explore:testDebugUnitTest :feature:explore:lintDebug --console=plain`
- `./gradlew :feature:explore:verifyRoborazziDebug --console=plain`
