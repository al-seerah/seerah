# 0010. Feedback and analytics for v1

**Status:** Proposed (owner approved direction D1a–D7a on 2026-12-04; pending review of this ADR and [its specification](../design/v1-feedback-and-analytics-spec.md)).

## Context

The [PRD](../prd/PRD-v0.2.ar.md) (§8–9) and [v1 requirements](../requirements.md) require two user-facing capabilities for closed beta and public release that App Shell Phase 5 left for a follow-up milestone ([v1 app shell specification](../design/v1-app-shell-spec.md) D5):

1. **Free-text feedback from inside the app (PRD §8):** a user can report an issue or send a suggestion without creating an account and without linking the report structurally to a content item or reading state.
2. **Scoped usage analytics (PRD §9):** sessions and active time, free exploration vs. story mode, events and situations opened, progress and drop-off points, and explanation or full narration opened.

Strict constraints govern both features:

- **Explicit exclusions (PRD §8–9):** no user accounts, no screen recording, no free-text feedback inside analytics, no automatic crash reporting, no location tracking, and no hardware or Android advertising IDs.
- **Zero cost until first public release (owner, [ADR 0008](0008-update-hosting-and-index.md)):** hosting and storage must stay within free tiers during closed beta and before public launch, with no server or VPS to maintain.
- **No Google Play Services dependency ([ADR 0002](0002-proposed-stack.md), [roadmap](../roadmap.md)):** Huawei MatePad 11.5 (one of the three approved test devices) ships without Google Play Services, and every screen and core flow must behave identically across all three test devices.
- **Offline first and Data Saver respect ([engineering standards](../engineering.md), ADR 0008):** reading, map browsing, and follow-along happen offline, so analytics must survive offline sessions and respect metered/restricted background network settings on Android.
- **Design and module boundaries ([ADR 0003](0003-v1-architecture-and-modules.md)):** the Penpot boards approved on 2026-11-22 define the exact `Feedback` (`Empty`, `Ready to send`, `Sending`, `Sent`, `Failed`) and `Settings / Privacy and analytics` states. Code uses `:core:analytics` and `:feature:feedback` with strict `DependencyRules.kt` enforcement and zero telemetry in `preview` or `benchmark` builds.

## Options compared

### 1. Analytics backend and Android client

| Option | For | Against |
| --- | --- | --- |
| **Cloudflare Worker + D1 + thin OkHttp client in `:core:analytics` (D1a, chosen)** | Same Cloudflare account already used by [ADR 0008](0008-update-hosting-and-index.md); free tier gives `100,000` Worker requests/day, `10 ms` CPU/invocation, D1 `5,000,000` rows read/day, `100,000` rows written/day, `5 GB` storage (`500 MB` per DB); zero third-party SDK, zero Google Play Services, zero native libraries; full control to never persist client IPs | Owner queries reports via a small `tools/telemetry/` script or D1 SQL instead of a hosted UI |
| PostHog Cloud (EU) via custom OkHttp batch client (D1b) | `1,000,000` free events/month, built-in beta funnels and retention charts, no Google Play Services when called over HTTPS directly | Adds a third-party data processor; event quota depends on an external SaaS free tier |
| TelemetryDeck (D1c) | Privacy-first positioning, `100,000` free signals/month | Adds another vendor account and dashboard outside Cloudflare |
| Firebase Analytics (ruled out) | Zero server code | Requires Google Play Services (unreliable or absent on Huawei MatePad 11.5) and pulls closed-source SDK device metadata |

**Choice (owner, 2026-12-04):** Cloudflare Worker + D1 + a thin OkHttp batch client in `:core:analytics`. Reusing `okhttp-client` avoids adding any runtime SDK, licence, or native-library risk.

### 2. Consent and default state

| Option | For | Against |
| --- | --- | --- |
| **Opt-in (`OFF` by default) asked once at first launch and toggleable in Settings (D2a, chosen)** | Strongest user trust and clear consent before any usage event ever leaves the device | Smaller sample size if most beta testers leave it off |
| `ON` by default with disclosure at setup and opt-out in Settings (D2b) | Higher beta sample rate | Sends telemetry without explicit opt-in first |
| `OFF` by default, hidden inside Settings only (D2c) | Touches zero onboarding screens | Easy for testers to miss during closed beta |

**Choice (owner, 2026-12-04):** Opt-in (`OFF` by default), with a clear non-blocking toggle added to `FirstLaunchScreen` and the matching toggle on `Settings / Privacy and analytics`. Turning analytics off immediately clears any buffered events on the device.

### 3. Anonymous identifier and retention

| Option | For | Against |
| --- | --- | --- |
| **App-generated random install UUID (`install_id`) + `90`-day raw event retention (D3a, chosen)** | Enables multi-session counts, progress, and drop-off analysis required by PRD §9 without accounts or hardware IDs; wiped and regenerated on opt-out | Repeated sessions from one opt-in install are linkable within the `90`-day window |
| Session-only random UUID (D3b) | Stronger unlinkability across launches | Cannot measure multi-session completion or drop-off points |

**Choice (owner, 2026-12-04):** App-generated random install UUID (UUID v4) stored locally in `:core:analytics`, never shared with feedback submissions, deleted/rotated when consent turns off, and automatically pruned from D1 after `90` days via a daily Cron Trigger.

### 4. Offline analytics buffering

| Option | For | Against |
| --- | --- | --- |
| **Bounded local ring buffer (`500` events / `256 KiB`, FIFO eviction) flushed in batches when online (D4a, chosen)** | Captures offline sessions and reading accurately within bounded disk space while respecting Data Saver and restricted background data | Slightly more client storage and retry code |
| Online-only immediate send (D4b) | Simpler client | Drops almost all offline usage in an offline-first app |

**Choice (owner, 2026-12-04):** Bounded local ring buffer with batched HTTPS upload and Data Saver checks aligned to ADR 0008.

### 5. Feedback delivery, fields, and offline behavior

| Area | Chosen (D5a1 / D6 / D7a) | Alternatives and trade-off |
| --- | --- | --- |
| **Delivery backend** | **Cloudflare Worker writing to D1 safety log + creating an issue in one private GitHub repository** via a scoped fine-grained token (`issues: write` only), with daily Cron retry for any unforwarded row | Email-only relay needs third-party SMTP/mail-send credentials; Formspree/Tally adds an external processor; `mailto:` leaves the app and breaks the 5-state Penpot flow |
| **Form fields & disclosure** | **Penpot-aligned inputs (`category`: optional `"issue"` or `"suggestion"`, free-text `message`) + disclosed build metadata** (`app_version`, `app_version_code`, `content_version`, `map_version`), text-only | Adding an optional contact input (`D6a`) or screenshot attachment diverges from the approved Penpot boards (`Feedback / Empty`..`Failed`) and is highlighted in [the specification](../design/v1-feedback-and-analytics-spec.md#owner-decisions) for confirmation |
| **Offline behavior** | **Online send with local draft persistence (`FeedbackDraftStore`) across retries and process death** | A WorkManager background outbox requires an extra "Queued" UI state not present in the approved Penpot `Sending` / `Sent` / `Failed` flow |

## Decision

```mermaid
flowchart LR
  App[":app (signed debug/release)<br/>OkHttp HTTPS + compile-time URL"] --> Worker["Cloudflare Worker<br/>Rate limits + strict schema validation"]
  Worker -- "Analytics batch (if opted in)" --> D1[("Cloudflare D1<br/>analytics_events · 90-day TTL")]
  Worker -- "Feedback safety row" --> D1F[("Cloudflare D1<br/>feedback_submissions")]
  Worker -- "Create issue (fine-grained PAT)" --> GH["Private GitHub Repo Issues"]
  Cron["Daily Cron Trigger (UTC)"] -- "Prune >90d & retry unforwarded" --> D1
```

1. **Dedicated Cloudflare Worker + D1 (`tools/telemetry/`):**
   - One Worker handles both `POST /v1/<channel>/analytics` and `POST /v1/<channel>/feedback`, separated cleanly from the Cloudflare Pages static update index ([ADR 0008](0008-update-hosting-and-index.md)).
   - **Hosting addresses:** pre-public `debug` builds target `https://seerah-telemetry.workers.dev/v1/test/`; `release` builds target `https://seerah-telemetry.workers.dev/v1/stable/` until the owner resolves the project custom-domain [open decision](../open-decisions.md).
   - Worker observability (`observability.enabled` and `observability.traces.enabled`) emits structured JSON status/error codes only and **never** logs request IP addresses, headers containing IPs, analytics payloads, or feedback message text.
2. **Zero IP storage and edge rate limiting:**
   - The Worker computes a short-lived HMAC/SHA-256 hash of `CF-Connecting-IP` with a secret salt (`IP_HASH_SALT`) strictly in memory as the key passed to Cloudflare's native `ratelimits` bindings (`ANALYTICS_LIMITER` and `FEEDBACK_LIMITER`, `10 s` / `60 s` edge windows). Neither the raw IP nor its hash is stored in D1, Worker logs, or GitHub Issues.
   - Because any HTTPS connection lets Cloudflare's edge see the connecting IP and timestamp at the moment of the request, `Settings / Privacy and analytics` states that explicitly alongside the ADR 0008 update-check disclosure.
3. **Private GitHub feedback inbox (`D5a1`):**
   - On `POST /v1/<channel>/feedback`, the Worker writes the validated submission into D1 `feedback_submissions` (keyed by client `submission_id` UUID for idempotent retries) and creates an Issue in one private repository configured by `FEEDBACK_GITHUB_REPO` using the secret `GITHUB_FEEDBACK_TOKEN`.
   - If GitHub's API temporarily fails or rate-limits after D1 insertion, the Worker still returns `503` only if the D1 insert fails; otherwise, once persisted in D1, the client sees `Sent` and the daily Cron Trigger retries forwarding (`github_issue_number IS NULL`), avoiding duplicate user resubmissions.
4. **D1 `90`-day retention and local reporting (`D3a`):**
   - A daily Cron Trigger (`0 3 * * *` UTC) deletes `analytics_events` rows older than `90` days and forwarded `feedback_submissions` metadata older than `90` days, keeping the database well under D1's `500 MB` per-database limit.
   - A small host CLI (`tools/telemetry/report.py`) runs parameterized read queries through Wrangler against D1 to summarize the five PRD §9 metrics (sessions/active duration, mode split, opened events/situations, follow-along progress/drop-offs, and explanation/full-narration opens).
5. **Android modules (`:core:analytics` and `:feature:feedback`):**
   - `:core:analytics` (`app.seerah.analytics`, `seerah.android.library`, `seerah.hilt`) owns the opt-in consent store, local `install_id`, `AnalyticsRingBuffer`, `SessionLifecycleTracker`, strict sealed `AnalyticsEvent` models matching PRD §9, and `OkHttpAnalyticsUploader`. No screen or domain class imports HTTP or JSON types for analytics.
   - `:feature:feedback` (`app.seerah.feedback`, `seerah.android.library`, `seerah.android.library.compose`, `seerah.hilt`, `seerah.android.roborazzi`) owns the 5-state Feedback UI, `FeedbackViewModel`, `FeedbackDraftStore` (DataStore), and a `FeedbackGateway` interface so `preview` compiles without HTTP/telemetry wiring (same isolation pattern as `:feature:settings` and `SettingsUpdateGateway`).
   - `:core:navigation` adds `FeedbackKey` (`@Serializable data object`), `:core:session` emits session/explore/story/completion analytics events, and `:feature:event` emits `text_detail_opened` (`explanation` / `full_narration`) without creating cross-feature dependencies.
6. **Module dependency rules (`DependencyRules.kt`):**
   - `:core:analytics` may depend only on `:core:model` (if needed, otherwise standalone) and `:core:userdata`? Better yet, `:core:analytics` owns its own local DataStore/file storage for consent, `install_id`, and ring buffer so `:core:analytics -X> :core:(content|designsystem|domain|map|navigation|session|ui|update|userdata)` stays clean and acyclic (`:core:session` can then depend on `:core:analytics`).
   - `:feature:feedback` follows existing feature isolation (`:feature:.* -X> :feature:.*`) and must not depend on `:core:update` or `:core:map`.
7. **Build-type isolation and APK release guards:**
   - `preview` and `benchmark` builds provide no-op analytics and feedback stubs and have **zero** telemetry URLs, so writer previews and macrobenchmark/trial measurements stay isolated and offline.
   - `debug` builds (`app.seerah.test`) target the `test` channel; `release` builds (`app.seerah`) lock at compile time to the `stable` channel over HTTPS. Both are verified by extending `tools/android/check_release_channel.py` and `tools/android/check_no_content_preview.py`.
8. **Amendment to ADR 0003 and ADR 0008 network policy:**
   - [ADR 0003](0003-v1-architecture-and-modules.md) and [ADR 0008](0008-update-hosting-and-index.md) restricted network calls to update checks and user-started downloads. With this ADR accepted, the app's allowed HTTPS-only network uses expand to four bounded purposes:
     1. Automatic daily update-index check (`core:update`, ADR 0008).
     2. User-started content and map package downloads (`core:update`, ADR 0008).
     3. Opt-in batched usage analytics upload respecting Data Saver (`core:analytics`, this ADR).
     4. User-submitted feedback (`feature:feedback`, this ADR).

## Consequences

- **No extra Play Services or native `.so` risk:** works uniformly on Galaxy A54, Huawei MatePad 11.5 (without GMS), and Oppo A55 (Android 13), and keeps `16 KB` native page-size checks unaffected.
- **No accidental telemetry leakage:** opt-in is `OFF` by default, `:core:analytics` checks consent before both enqueueing and uploading, and clearing consent wipes queued local events immediately.
- **Prerequisites before live closed-beta deployment:** the owner configures one Cloudflare D1 database (`TELEMETRY_DB`), one private GitHub repository + fine-grained `GITHUB_FEEDBACK_TOKEN` secret, and `IP_HASH_SALT` in Wrangler secrets (kept off git, matching ADR 0008).
- **Public domain decision remains shared with ADR 0008:** moving from `*.workers.dev` to the future project domain happens once that [open decision](../open-decisions.md) is settled before public release.
- **Documentation updates:** `docs/engineering.md`, `ADR 0003` / `ADR 0008` notes, and module READMEs will be updated during implementation phases per [the specification](../design/v1-feedback-and-analytics-spec.md).

## Risks and mitigations

- **Cloudflare Free tier saturation on launch (`100,000` Worker req/day, `100,000` D1 rows written/day):** batching up to `50` analytics events per request, a multi-event single-transaction D1 insert (`db.batch`), edge rate limiting, and `10–25` minute flush coalescing keep requests and writes tiny relative to closed-beta and early public traffic.
- **Abuse or spam on public HTTPS endpoints:** strict JSON schema checks (`schema_version`, enum allowlists, regex-validated slug IDs, `4 KiB` / `64 KiB` max body sizes) plus Cloudflare `ratelimits` bound spam volume without captchas or user accounts.
- **Token exposure or rotation on `GITHUB_FEEDBACK_TOKEN`:** store only as a Wrangler encrypted secret (`GITHUB_FEEDBACK_TOKEN`), restrict the fine-grained PAT to `issues: write` on one dedicated private repository, and keep submissions safely in D1 while rotating an expired token.

## References

- [PRD v0.2 (§§8–9)](../prd/PRD-v0.2.ar.md#8-الحسابات-والملاحظات) and [v1 requirements digest](../requirements.md)
- [v1 feedback and analytics specification](../design/v1-feedback-and-analytics-spec.md)
- [ADR 0002](0002-proposed-stack.md), [ADR 0003](0003-v1-architecture-and-modules.md), [ADR 0008](0008-update-hosting-and-index.md)
- [Cloudflare Workers limits](https://developers.cloudflare.com/workers/platform/limits/), [D1 limits](https://developers.cloudflare.com/d1/platform/limits/), [Rate Limiting API](https://developers.cloudflare.com/workers/runtime-apis/bindings/rate-limit/), and [Cron Triggers](https://developers.cloudflare.com/workers/configuration/cron-triggers/)
