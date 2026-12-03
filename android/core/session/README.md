# :core:session

App-scoped live state holder for the Seerah shell ([ADR 0003](../../../docs/adr/0003-v1-architecture-and-modules.md), [app shell spec D15](../../../docs/design/v1-app-shell-spec.md#live-state)).

## Responsibilities

- Owns one `StateFlow<LiveSessionState>` combining active content generation, `ExploreSession` restoration ([user data spec](../../../docs/design/v1-userdata-spec.md)), timeline exploration state, opened panel focus, highlights, and follow-along state (`FollowAlongEngine`).
- Produces unified `ResolvedMapSnapshot` values via `MapSnapshotBuilder` (`forExploration` and `forStoryStep`).
- Emits one-time `MapCameraCommand` events over a buffered `Flow` without persisting camera gestures.
- Debounces continuous timeline scrub writes and commits discrete actions atomically to `UserDataRepository`.
- Re-validates live exploration and story state automatically when a content update swaps the active generation.

## Verification

Run unit tests with:

```sh
./gradlew :core:session:testDebugUnitTest
```
