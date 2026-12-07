# :core:analytics

Pure, network-free usage analytics contracts and sealed PRD §9 event definitions (`app.seerah.analytics`), shared safely across `:core:session`, `:feature:event`, `:feature:settings`, and all build types without pulling HTTP clients or permissions into `preview` or benchmark builds ([ADR 0010](../../../docs/adr/0010-feedback-and-analytics.md)).

## Public entry points

- `AnalyticsEvent`: closed 8-type `@Serializable` hierarchy (`session_started`, `session_ended`, `event_opened`, `situation_opened`, `story_started`, `story_step_viewed`, `event_completed`, `text_detail_opened`).
- `AnalyticsTracker`, `AnalyticsConsentRepository`, `AnalyticsSessionHost`, `TelemetryMetadataProvider`, plus no-op implementations for tests and non-telemetry variants.

## Verification

```sh
./gradlew :core:analytics:testDebugUnitTest :core:analytics:lintDebug
```
