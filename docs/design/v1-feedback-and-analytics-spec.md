<!--
SPDX-FileCopyrightText: 2026 Mohamed Farag
SPDX-License-Identifier: Apache-2.0
-->

# v1 feedback and analytics

**Status** — Drafted on 2026-12-04 after owner approval of direction `D1a–D7a`. Governed by [ADR 0010](../adr/0010-feedback-and-analytics.md), [PRD v0.2 §§8–9](../prd/PRD-v0.2.ar.md), and the approved Penpot **Design** boards (2026-11-22). Pending formal review before Phase 1 implementation begins.

## Goal

Add the final two v1 product requirements left out of App Shell Phase 5 ([v1 app shell spec](v1-app-shell-spec.md#owner-decisions) D5):

1. **Free-text feedback from inside the app:** users can report a problem or send a suggestion offline-aware across the five approved Penpot states (`Empty`, `Ready to send`, `Sending`, `Sent`, `Failed`) with local draft preservation, zero accounts, and delivery into a private GitHub issue inbox via a Cloudflare Worker + D1 safety log.
2. **Privacy-first opt-in analytics:** disabled (`OFF`) by default, toggleable at first launch and inside `Settings / Privacy and analytics`, buffering the exact five metric groups approved in PRD §9 locally in a bounded ring buffer and uploading batches over HTTPS to Cloudflare Worker + D1 when permitted.

Nothing in this milestone adds accounts, hardware/advertising IDs, screen recording, automatic crash reporting, or location tracking. `preview` and `benchmark` builds contain zero telemetry URLs or uploaders.

## Owner decisions

On 2026-12-04, the owner selected the recommended options (`D1a–D7a`):

| ID | Topic | Approved direction | Notes |
| --- | --- | --- | --- |
| D1 | Analytics backend & client | **(a)** Self-owned Cloudflare Worker + D1 + thin OkHttp batch client in `:core:analytics` | Zero third-party SDK, zero GMS (runs identically on Huawei MatePad 11.5) |
| D2 | Consent & default state | **(a)** Opt-in (`OFF` by default), toggle asked once at First Launch + anytime in `Settings / Privacy and analytics` | Disabling clears any local queued events immediately |
| D3 | Anonymous identifier & retention | **(a)** App-generated random UUID (`install_id`) + `90`-day raw event retention in D1 | Never linked to feedback; rotated/wiped on opt-out |
| D4 | Offline analytics buffering | **(a)** Local ring buffer (`500` events / `256 KiB`, FIFO drop oldest), batched HTTPS upload respecting Data Saver | Flushed on lifecycle pause/stop and periodic eligibility when online |
| D5 | Feedback delivery backend | **(a1)** Cloudflare Worker -> D1 `feedback_submissions` + private GitHub Issues (`FEEDBACK_GITHUB_REPO`) | Cron trigger retries unforwarded D1 rows if GitHub API temporarily fails |
| D6 | Feedback fields & metadata | **Penpot-aligned inputs + disclosed version metadata** *(see note below)* | Message text + optional `issue` / `suggestion` chip + app/content/map versions; text-only |
| D7 | Feedback offline behavior | **(a)** Online send with local draft persistence across failures and restarts | Preserves the exact 5 Penpot states without a background "Queued" state |

> **Penpot Alignment Note on D6 (please confirm before Phase 3):** While preparing this specification, we inspected the approved 2026-11-22 Penpot **Design** boards (`Feedback / Empty`, `Ready to send`, `Sending`, `Sent`, `Failed`). Penpot shows **only**:
>
> - Optional category chips (`issue` / `suggestion`),
> - Free-text message input, and
> - A short disclosure stating that only the feedback text, its category, and version info are sent (with no account, location, or current reading).
>
> Penpot does **not** include an optional email/handle contact input field, and does **not** include `map_version` in the disclosure copy. This specification follows Penpot's exact 5-state layout (`category`, `message`, and disclosed `app_version` + installed `content_version` / `map_version`, updated honestly in the disclosure sentence) with **no** extra contact field. If you want an optional beta-contact field added to the screen, confirm before Phase 3 UI work starts.

## Approved Penpot boards

All boards below were inspected from Penpot **Design** (`Mobile` `430×932` and `Tablet` `1194×834`, owner approved 2026-11-22):

| Penpot board | Purpose in this milestone | Phase |
| --- | --- | --- |
| `Feedback / Empty` | Initial feedback sheet/panel: optional `issue` / `suggestion` chip, text box, disclosure note, disabled Submit button | 3 |
| `Feedback / Ready to send` | Enabled Submit button once trimmed message text is non-empty | 3 |
| `Feedback / Sending` | Progress indicator on Submit CTA and informational note that text stays saved if sending fails | 3 |
| `Feedback / Sent` | Confirmation state clearing the saved draft with Done button | 3 |
| `Feedback / Failed` | Error heading + preserved draft/category + disclosure + Retry button | 3 |
| `Settings` | Adds the Feedback navigation row (`Settings -> Feedback`) alongside existing Updates, Text Size, Sources & Editions, Privacy, Notices | 3 |
| `Settings / Privacy and analytics` | Replaces Phase 5's static no-tracking placeholder with PRD §9 "What we measure", "What we never collect", the opt-in `Switch`, and ADR 0008 + ADR 0010 IP/time disclosure | 3 |

**Non-Penpot UI addition required by D2a:** `Onboarding / Welcome` (or `Onboarding / Download content`) in `:feature:settings` gets one clean toggle card allowing the user to opt in to anonymous usage metrics (`OFF` by default), using existing `SeerahTheme` list/switch row styling without blocking setup. Tablet layouts for all Feedback screens keep the persistent map and timeline bar visible behind the side pane (`SeerahPanelSceneStrategy`), matching the Penpot `Tablet / Feedback / *` boards.

Note: Penpot's `Settings` board also showed a system-theme selector row that was intentionally omitted in v1 ([v1 app shell spec](v1-app-shell-spec.md)); this spec preserves the existing Phase 5 theme behavior and does not add theme switching unless requested separately.

## Privacy and security invariants

1. **Zero accounts, zero PII:** neither analytics nor feedback collects names, phone numbers, email addresses, IP logs, GPS location, Android ID (`SSAID`), Advertising ID, or device model strings.
2. **Hard unlinkability:** `:core:analytics` and `:feature:feedback` share **no** identifier. `install_id` is never attached to a feedback payload, and `submission_id` is never logged as an analytics event.
3. **Compile-time schema allowlist:** `AnalyticsEvent` is a closed Kotlin `sealed interface` whose serialized fields match only PRD §9 metrics. Arbitrary property maps (`Map<String, String>`) and user-typed strings are forbidden.
4. **No IP persistence anywhere:** the Cloudflare Worker computes a short-lived keyed hash (`HMAC-SHA256(key = IP_HASH_SALT, data = CF-Connecting-IP)`) solely in memory to feed `ANALYTICS_LIMITER` / `FEEDBACK_LIMITER`. Raw IPs and hashes are never written to D1, console logs, traces, or GitHub Issues.
5. **Opt-out guarantees:**
   - Default consent is `false` (`OFF`) on every fresh install.
   - Calling `AnalyticsTracker.record(...)` while consent is `false` is an immediate no-op (nothing reaches RAM queues or disk).
   - Switching consent from `true` to `false` atomically deletes `filesDir/analytics/queue.json` and wipes `install_id`, rotating a new UUID only if consent is enabled again later.
6. **Transport security:** HTTPS only (`networkSecurityConfig` already forbids cleartext traffic across the app). Requests carry a constant `User-Agent` matching [ADR 0008](../adr/0008-update-hosting-and-index.md) (`Seerah-Android/<versionName>`), with no cookies and no query parameters.
7. **Data Saver and restricted network respect:** `OkHttpAnalyticsUploader` uses Android `ConnectivityManager` (`RESTRICT_BACKGROUND_STATUS_ENABLED`, `NET_CAPABILITY_NOT_METERED`, and `NET_CAPABILITY_VALIDATED`) with the same policy as `:core:update`. Interactive user-tapped feedback (`Feedback / Sending`) executes immediately when the user presses Send, even on metered networks.

## Analytics event schema (`PRD §9`)

### Envelope (`POST /v1/<channel>/analytics`)

Max request body size: `65,536` bytes (`64 KiB`). Max `events` array length per batch: `50`.

```json
{
  "schema_version": 1,
  "install_id": "550e8400-e29b-41d4-a716-446655440000",
  "app_version": "0.2.0",
  "app_version_code": 2,
  "content_version": 1,
  "form_factor": "phone",
  "events": [
    {
      "event_id": "a9b1c2d3-1111-4222-8333-444455556666",
      "session_id": "f1e2d3c4-7777-4888-9999-000011112222",
      "client_ts_utc": 1796400000,
      "type": "session_started",
      "mode": "explore"
    }
  ]
}
```

### Event types (closed allowlist of 9 types)

| PRD §9 item | `type` | Allowed payload fields | Validation rules |
| --- | --- | --- | --- |
| Sessions & active time | `session_started` | `mode` | `"explore"` or `"story"` (startup mode after restore) |
| Sessions & active time | `session_ended` | `active_seconds`, `explore_seconds`, `story_seconds` | Integers `0..86400`; `explore_seconds + story_seconds <= active_seconds + 2` |
| Free exploration vs. story; events opened | `event_opened` | `event_id`, `source` | `event_id`: `^[a-z0-9][a-z0-9_-]{0,63}$`; `source`: `"map" \| "index" \| "year" \| "story"` |
| Situations opened | `situation_opened` | `event_id`, `situation_id`, `mode` | Slug regex; `mode`: `"explore" \| "story"` |
| Story mode start / resume | `story_started` | `story_id`, `entry_event_id`, `resumed` | Slugs + boolean |
| Progress & drop-off points | `story_step_viewed` | `story_id`, `step_index`, `total_steps` | `0 <= step_index < total_steps <= 500` |
| Progress & drop-off points | `story_exited` | `story_id`, `step_index`, `total_steps`, `completed`, `reason` | `reason`: `"completed" \| "exit" \| "suspended_time" \| "replaced"` |
| Progress (completion marks) | `event_completed` | `event_id`, `phase_id`, `completed_events_in_phase`, `total_events_in_phase` | Slugs; `0 <= completed <= total <= 200` |
| Explanation or full narration opened | `text_detail_opened` | `kind`, `event_id`, `situation_id`, `text_id` | `kind`: `"explanation" \| "full_narration"`; `situation_id` nullable for event-level texts |

Common per-event fields:

- `event_id`: UUID v4 generated at record time, used by D1 (`PRIMARY KEY`) so retried batches are strictly idempotent.
- `session_id`: UUID v4 rotated on every foreground session transition (`ProcessLifecycleOwner` `ON_START`).
- `client_ts_utc`: Unix epoch seconds; server rejects timestamps more than `7` days in the future or older than `90` days (clamped/ignored safely on stale clocks rather than poisoning newer batches).
- `form_factor`: `"phone"` or `"tablet"` (derived from `WindowSizeClass` / `smallestScreenWidthDp >= 600`), matching ADR 0002 device segmentation.

## Feedback HTTP contract (`POST /v1/<channel>/feedback`)

Max request body size: `4,096` bytes (`4 KiB`).

```json
{
  "schema_version": 1,
  "submission_id": "7f3c8a10-2222-4111-9000-abcdef123456",
  "category": "issue",
  "message": "User-entered Arabic or Latin text (1..2000 trimmed chars)",
  "app_version": "0.2.0",
  "app_version_code": 2,
  "content_version": 1,
  "map_version": 1
}
```

Validation & responses:

- `category`: `"issue"`, `"suggestion"`, or `null`.
- `message`: trimmed string length `1..2000` characters (`message.isNotBlank()`).
- `content_version` / `map_version`: positive integer or `null` when uninstalled.
- **HTTP responses:**
  - `201 Created`: validated, saved in D1, and either forwarded to GitHub or queued for Cron retry (`{ "status": "accepted" }`).
  - `200 OK`: duplicate `submission_id` already accepted (`{ "status": "duplicate" }`).
  - `400 Bad Request`: invalid schema, missing message, or unsupported `schema_version` (non-retryable client bug/abuse).
  - `413 Payload Too Large`: body > `4096` bytes.
  - `429 Too Many Requests`: `FEEDBACK_LIMITER` triggered (`5` requests per `60 s` per in-memory daily salted IP hash).
  - `503 Service Unavailable`: D1 outage (retryable by user).

## Cloudflare Worker and D1 backend (`tools/telemetry/`)

### Worker layout and configuration

New directory `tools/telemetry/` (TypeScript, deployed by the owner with Wrangler, never auto-deployed with secrets in git):

- `package.json` + `tsconfig.json` + `vitest.config.ts` (`@cloudflare/vitest-pool-workers` for local Miniflare Worker + D1 tests in CI).
- `wrangler.jsonc`:
  - `compatibility_date`: current date at Phase 1 implementation.
  - `observability.enabled: true` and `observability.traces.enabled: true` with sanitized status-only structured JSON logs.
  - D1 binding `TELEMETRY_DB`.
  - Native rate-limit bindings:
    - `ANALYTICS_LIMITER`: `simple: { limit: 30, period: 60 }`
    - `FEEDBACK_LIMITER`: `simple: { limit: 5, period: 60 }`
  - `triggers.crons: ["0 3 * * *"]` (daily UTC maintenance).
  - Non-secret `vars`: `FEEDBACK_GITHUB_REPO` (e.g. `al-seerah/seerah-feedback`, private repo) and `FEEDBACK_DELIVERY_MODE` (`"github"` in prod, `"d1_only"` in local dev/CI).
  - Secrets (stored only via `wrangler secret put`): `GITHUB_FEEDBACK_TOKEN` and `IP_HASH_SALT`.

### D1 schema (`migrations/0001_init.sql`)

```sql
CREATE TABLE IF NOT EXISTS analytics_events (
    event_id TEXT PRIMARY KEY,
    channel TEXT NOT NULL CHECK (channel IN ('test', 'stable')),
    install_id TEXT NOT NULL,
    session_id TEXT NOT NULL,
    event_type TEXT NOT NULL,
    client_ts_utc INTEGER NOT NULL,
    received_at_utc INTEGER NOT NULL,
    app_version TEXT NOT NULL,
    app_version_code INTEGER NOT NULL,
    content_version INTEGER,
    form_factor TEXT NOT NULL CHECK (form_factor IN ('phone', 'tablet')),
    payload_json TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_analytics_received_channel
    ON analytics_events (channel, received_at_utc);

CREATE INDEX IF NOT EXISTS idx_analytics_type_channel
    ON analytics_events (channel, event_type, received_at_utc);

CREATE TABLE IF NOT EXISTS feedback_submissions (
    submission_id TEXT PRIMARY KEY,
    channel TEXT NOT NULL CHECK (channel IN ('test', 'stable')),
    category TEXT,
    message TEXT NOT NULL,
    app_version TEXT NOT NULL,
    app_version_code INTEGER NOT NULL,
    content_version INTEGER,
    map_version INTEGER,
    received_at_utc INTEGER NOT NULL,
    github_issue_number INTEGER,
    forwarded_at_utc INTEGER
);

CREATE INDEX IF NOT EXISTS idx_feedback_unforwarded
    ON feedback_submissions (forwarded_at_utc, received_at_utc);
```

### Reporting script (`tools/telemetry/report.py`)

Standard-library Python CLI (`--channel stable|test --days 30`) invoking `wrangler d1 execute TELEMETRY_DB --remote --json --command ...` locally (or reading a local SQLite fixture in unit tests) to print:

1. Distinct active installs, total sessions, median & p90 active session seconds, and explore vs. story active-time split.
2. Most-opened events (`source` breakdown) and top situations opened.
3. Stories started vs. resumed vs. completed (`story_exited` reason breakdown) and step-index drop-off table.
4. Event completion counts per `phase_id`.
5. Explanation vs. full narration opens (`text_detail_opened`).

## Android architecture and module wiring

```mermaid
flowchart TD
  App[":app (signed debug/release)<br/>TelemetryConfig + ProcessLifecycleOwner"] --> Analytics[":core:analytics"]
  App --> Feedback[":feature:feedback"]
  App --> Settings[":feature:settings"]
  Session[":core:session"] --> Analytics
  Event[":feature:event"] --> Analytics
  Feedback --> Nav[":core:navigation"]
  Feedback --> DS[":core:designsystem"]
  Settings --> Analytics
```

### `:core:analytics`

- Plugins: `seerah.android.library`, `seerah.hilt`, `kotlinx.serialization`.
- Depends on `okhttp-client`, `androidx-datastore-core`, `androidx-lifecycle-process`, `kotlinx-coroutines-core`, `kotlinx-serialization-json` (already in `gradle/libs.versions.toml`). Does **not** depend on `:core:content`, `:core:domain`, `:core:map`, `:core:navigation`, `:core:session`, `:core:update`, or `:core:userdata`.
- Public API (`app.seerah.analytics`):
  - `AnalyticsEvent` (`sealed interface` covering the 9 allowed events).
  - `AnalyticsTracker`: `fun record(event: AnalyticsEvent)` and `suspend fun flushIfEligible()`.
  - `AnalyticsConsentRepository`: `val consentEnabled: StateFlow<Boolean>`, `suspend fun setConsentEnabled(enabled: Boolean)` (clearing queue + `install_id` immediately when disabled).
  - `TelemetryConfig` (provided by `:app`): `sealed interface TelemetryConfig { data object Disabled : TelemetryConfig; data class Enabled(val baseUrl: String, val channel: TelemetryChannel, val appVersion: String, val appVersionCode: Int) : TelemetryConfig }`.
- Internal components:
  - `DataStoreAnalyticsConsentStore` (`filesDir/datastore/analytics-consent.json`, using atomic `UserDataJsonHelpers`-style serializer).
  - `FileAnalyticsRingBuffer` (`filesDir/analytics/queue.json`, serialized via a single `Mutex`, capping at `500` events or `256 KiB` by evicting oldest entries).
  - `SessionLifecycleTracker` (`DefaultLifecycleObserver` attached to `ProcessLifecycleOwner`): tracks active foreground elapsed seconds and active `explore` vs. `story` mode duration, emitting `session_started` and `session_ended` accurately across process backgrounding.
  - `OkHttpAnalyticsUploader`: flushes up to `50` events per POST when network is validated, unmetered-or-unrestricted per Data Saver, and consent is `true`. Flushes trigger on app background (`ON_STOP`), after every `10` buffered events while online, and on startup when due, with exponential backoff on `5xx`/`IOException` and immediate drop of `4xx` rejected items after logging an internal counter.

### `:feature:feedback`

- Plugins: `seerah.android.library`, `seerah.android.library.compose`, `seerah.hilt`, `seerah.android.roborazzi`.
- Dependencies: `:core:content`, `:core:designsystem`, `:core:navigation`, `androidx-datastore-core`, `okhttp-client`? **No OkHttp dependency inside `:feature:feedback`:** just like `:feature:settings` uses `SettingsUpdateGateway`, `:feature:feedback` exposes `FeedbackGateway` (`isSupported: Boolean`, `suspend fun submit(request: FeedbackSubmission): FeedbackSubmitResult`) implemented in `:app/src/signed/` (`OkHttpFeedbackGateway`) and stubbed in `:app/src/preview/` + `:app/src/benchmark/`. That keeps `app-preview.apk` free of telemetry/network code and enforces strict `check_no_content_preview.py` isolation.
- Internal state & persistence:
  - `FeedbackDraftStore` (`filesDir/datastore/feedback-draft.json`) preserves `message` + `category` + pending `submission_id` across `Failed`, screen closes, and process death, clearing all three only on `Sent`.
  - Five UI states matching Penpot exactly: `Empty`, `ReadyToSend`, `Sending`, `Sent`, `Failed`.

### Navigation, Settings, Session, and Event wiring

- `:core:navigation`: add `@Serializable data object FeedbackKey : SeerahRouteKey` and register it in `SeerahNavigationSerializersModule`.
- `DependencyRules.kt`:
  - Add `:core:analytics -X> :core:(content|designsystem|domain|map|navigation|session|ui|update|userdata)`.
  - Ensure `:core:navigation -X> :core:(analytics|content|domain|map|session|update|userdata)`.
  - Ensure `:core:ui -X> :core:(analytics|content|map|navigation|session|update|userdata)`.
  - Feature modules (`:feature:*`) may depend on `:core:analytics` as needed, while `:feature:.* -X> :feature:.*` stays enforced.
- `:core:session` (`DefaultSeerahSessionController`): records `event_opened`, `situation_opened`, `story_started`, `story_step_viewed`, `story_exited` via injected `AnalyticsTracker`. `event_completed` comes from reading-progress completion updates (`EventReaderViewModel` or a small helper) once an event transitions from incomplete -> complete.
- `:feature:event` (`EventReaderViewModel`): records `text_detail_opened` (`explanation` when opening explanation; `full_narration` when expanding full narration sheet).
- `:feature:settings`:
  - Injects `AnalyticsConsentRepository` into `SettingsViewModel` / `FirstLaunchViewModel`.
  - Adds the `Feedback` row to `SettingsScreen` (`onOpenFeedback` when `isFeedbackSupported`), shows toggleable `PrivacyScreen` matching Penpot `Settings / Privacy and analytics` + network IP/time disclosures, and renders the `OFF`-by-default opt-in toggle on `FirstLaunchScreen`.

### Build-type isolation and APK guards

| Build type | `applicationId` | `TelemetryConfig` | `FeedbackGateway` | Network behavior |
| --- | --- | --- | --- | --- |
| `release` | `app.seerah` | `https://seerah-telemetry.workers.dev/v1/stable/` | Signed HTTPS client | Active only if user opts in (analytics) or taps Send (feedback) |
| `debug` | `app.seerah.test` | `https://seerah-telemetry.workers.dev/v1/test/` | Signed HTTPS client (`test` channel) | Same; isolated to `.test` app ID & `test` channel |
| `preview` | `app.seerah.preview` | `Disabled` | Stub (`isSupported = false`) | Zero telemetry URLs or uploaders compiled |
| `benchmark` | `app.seerah.benchmark` | `Disabled` | Stub (`isSupported = false`) | Zero background network noise during benchmarks |

Extend `tools/android/check_release_channel.py` and `tools/android/check_no_content_preview.py` so CI rejects any `release` APK embedding `seerah-telemetry.workers.dev/v1/test/` and rejects any `preview` APK containing `Lapp/seerah/analytics/` or `Lapp/seerah/feedback/` classes or telemetry URLs.

## Phased build and verification plan

### Phase 1: Cloudflare Worker, D1 schema, and reporting CLI (`tools/telemetry/`)

- Implement `tools/telemetry/` Worker (`/v1/<channel>/analytics`, `/v1/<channel>/feedback`, daily Cron trigger, D1 migration, native `ratelimits`, zero IP storage).
- Add comprehensive Vitest + Miniflare integration tests covering schema allowlists, body caps, idempotent dedupe (`event_id`, `submission_id`), GitHub API success & Cron retry fallback, rate limiting, and `90`-day pruning.
- Add `tools/telemetry/report.py` with Python unit tests over a local SQLite fixture.
- Add Worker unit tests and `report.py` tests to `.github/workflows/ci.yml` (Node LTS + Python, offline, zero secrets needed).

### Phase 2: `:core:analytics` and instrumentation (`:core:session`, `:feature:event`, `:app`)

- Create `:core:analytics` (`build.gradle.kts`, `README.md`, `DependencyRules.kt` updates).
- Implement consent store, ring buffer, `SessionLifecycleTracker`, `OkHttpAnalyticsUploader` (`MockWebServer` + TLS tests covering offline buffering, ring eviction, Data Saver skip, `4xx` vs. `5xx` retry, and immediate wipe on opt-out).
- Instrument `:app`, `:core:session`, and `:feature:event` with fake-tracker unit tests verifying all 9 PRD §9 events and zero tracking when opted out.

### Phase 3: `:feature:feedback`, Settings/FirstLaunch opt-in, and shell UI

- Add `FeedbackKey` in `:core:navigation`, `:feature:feedback` (`README.md`, Compose screen, `FeedbackViewModel`, `FeedbackDraftStore`, gateway binding in `:app/src/signed/` & `:app/src/preview/`).
- Update `:feature:settings` (`SettingsScreen`, `PrivacyScreen`, `FirstLaunchScreen`) and `SeerahShell`.
- Generate and visually inspect Roborazzi baselines for `Feedback` (`Empty`, `ReadyToSend`, `Sending`, `Sent`, `Failed`), updated `PrivacyScreen`, updated `SettingsScreen`, and updated `FirstLaunchScreen` across Phone/Tablet, Day/Night, and `1.0x`/`2.0x` font scale.

### Phase 4: APK guards, docs, and physical-device verification

- Update `tools/android/check_release_channel.py`, `tools/android/check_no_content_preview.py`, `.github/workflows/android.yml`.
- Update `docs/engineering.md`, `ADR 0003`, `ADR 0008`, `ADR 0010` (status `Accepted` once signed off), `CHANGELOG.md`, `THIRD_PARTY_NOTICES.md`, `docs/open-decisions.md`, and `docs/roadmap.md`.
- Physical device tests across **all three** approved test devices (`Galaxy A54`, `Huawei MatePad 11.5` without GMS, and `Oppo A55` on Android 13):
  - Verify `app.seerah.test` against live `test` Worker: default opt-out sends zero packets, opt-in captures offline session & flushes upon reconnect respecting Data Saver, opt-out wipes buffer, feedback draft persists across offline retry and creates a private `test`-labeled GitHub issue upon retry success, and `app-release.apk` cold start/memory targets stay within ADR 0002 limits.

## Definition of done for this milestone

1. All CI checks (`pre-commit`, Worker Vitest suite, `report.py` tests, Gradle `check`, `buildHealth`, `verifyRoborazzi*`, `assembleRelease`, APK channel & preview guards) pass.
2. Verified on Galaxy A54, Huawei MatePad 11.5 (tablet layout + non-GMS path), and Oppo A55 (`Android 13`).
3. Owner confirms live `test`-channel analytics events in D1 via `report.py` and receives test feedback issues in the private feedback repository before promoting `v1` to `stable`.
