# :core:session

App-scoped live state holder for the Seerah shell ([ADR 0003](../../../docs/adr/0003-v1-architecture-and-modules.md), [app shell spec D15](../../../docs/design/v1-app-shell-spec.md#live-state)).

## Responsibilities

- Owns one `StateFlow<LiveSessionState>` combining active content generation, `ExploreSession` restoration ([user data spec](../../../docs/design/v1-userdata-spec.md)), timeline exploration state, opened panel focus, highlights, and follow-along state (`FollowAlongEngine`).
- Produces unified `ResolvedMapSnapshot` values via `MapSnapshotBuilder` (`forExploration` and `forStoryStep`).
- Emits one-time `MapCameraCommand` events (`FrameWholeMap`, `FrameTargets`, `FollowRoute`) over a buffered `Flow` without persisting camera gestures.
- Drives `StepTime.TimeLapse` chronological playback year-by-year (cutting directly to the target endpoint when reduced motion is enabled, and cancelling cleanly on any user action, exit, or content-generation swap).
- Persists active follow-along bookmarks, supports replace-bookmark confirmation (D11), pauses for free exploration, and restores cold-start bookmarks as `Suspended(offerResume = true)` without auto-starting.
- Debounces continuous timeline scrub writes and commits discrete actions atomically to `UserDataRepository`.
- Re-validates live exploration and story state automatically when a content update swaps the active generation.

## Verification

Run unit tests with:

```sh
./gradlew :core:session:testDebugUnitTest
```
