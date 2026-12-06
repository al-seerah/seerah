<!--
SPDX-FileCopyrightText: 2026 Mohamed Farag
SPDX-License-Identifier: Apache-2.0
-->

# v1 feedback and analytics

**Status** — Revision 2 (2026-12-06) after the [consolidated EGM review](egm-review-v1-feedback-and-analytics/consolidated_review_report.md). Governed by [ADR 0010](../adr/0010-feedback-and-analytics.md), [PRD v0.2 §§8–9](../prd/PRD-v0.2.ar.md), and the approved Penpot **Design** boards (2026-11-22). Owner approved direction `D1a–D5a1` and `D7a` on 2026-12-04; `D6` (Penpot-aligned inputs) and the private feedback repository name (`FEEDBACK_GITHUB_REPO`) await confirmation before Phase 1 starts.

## Goal

Deliver the final two v1 product requirements deferred from App Shell Phase 5 ([v1 app shell specification](v1-app-shell-spec.md#owner-decisions) D5):

1. **Free-text feedback from inside the app:** users can send a problem report or suggestion across the five approved Penpot states (`Empty`, `Ready to send`, `Sending`, `Sent`, `Failed`) with persistent local draft recovery, zero accounts, and delivery into a private GitHub repository via a Cloudflare Worker + D1 safety log.
2. **Privacy-first opt-in usage analytics:** disabled (`OFF`) by default, toggleable at first launch and inside `Settings / Privacy and analytics`, recording the five scoped metric groups from PRD §9 inside a bounded offline state file and batch-uploading over HTTPS when Data Saver permits.

`preview`, `benchmark`, `nonMinifiedRelease`, and `benchmarkRelease` builds compile **without** `:core:telemetry`, telemetry uploaders, or telemetry URLs.

## Owner decisions

On 2026-12-04, the owner selected the recommended directions (`D1a–D5a1`, `D7a`). `D5a1` denotes Cloudflare Worker + D1 safety log forwarding to private GitHub Issues (versus `D5a2`, email delivery).

| ID | Topic | Status & choice | Summary |
| --- | --- | --- | --- |
| D1 | Analytics backend & client | **Approved (`D1a`)** | Self-owned Cloudflare Worker + D1 + thin OkHttp batch client in signed-only `:core:telemetry` (zero GMS, zero third-party SDK) |
| D2 | Consent & default state | **Approved (`D2a`)** | Opt-in (`OFF` by default), non-blocking switch during First Launch + editable anytime in `Settings / Privacy and analytics` |
| D3 | Anonymous identifier & retention | **Approved (`D3a`)** | Random app-generated install UUID (`install_id`) + `90`-day raw event retention in D1; erased on opt-out |
| D4 | Offline analytics buffering | **Approved (`D4a`)** | Atomic queue in `noBackupFilesDir` (`<= 500` events / `<= 256 KiB`, FIFO eviction), batched HTTPS upload respecting Data Saver |
| D5 | Feedback delivery backend | **Approved (`D5a1`)** | Cloudflare Worker -> D1 safety log (scrubbed immediately on forward) + private GitHub Issues (`FEEDBACK_GITHUB_REPO`) with bounded Cron retry |
| D6 | Feedback fields & metadata | **Proposed (Penpot-aligned, confirm)** | `category` (optional `"issue"` / `"suggestion"`), `message` (`1..2000` chars), disclosed `app_version`, `app_version_code`, `content_version`, `map_version`; text-only, no contact input |
| D7 | Feedback offline behavior | **Approved (`D7a`)** | Online send only, preserving local draft (`message`, `category`, `submission_id`) across failures and process death |

> **Penpot Alignment Note on D6:** Inspecting the approved 2026-11-22 Penpot **Design** boards (`Feedback / Empty`..`Failed`) showed only optional `issue` / `suggestion` chips, a free-text message input, and a disclosure stating that only the feedback text, category, and version are sent (no account, location, or current reading) — with **no** contact input field. This specification follows Penpot's exact 5-state layout while updating the disclosure sentence honestly to cover app and installed content/map version numbers. Confirm before Phase 3 UI work if an optional contact field should be added instead.

## Approved Penpot boards and UI behavior

All boards below come from Penpot **Design** (`Mobile` `430×932` and `Tablet` `1194×834`, owner approved 2026-11-22):

| Penpot board | Role in this milestone | Phase |
| --- | --- | --- |
| `Feedback / Empty` | Panel (`PanelPresentation.FULL_READER` on compact phones; side pane over map + timeline on tablets): optional `issue` / `suggestion` chips, `SeerahMultilineField`, disclosure text, disabled Submit button | 3 |
| `Feedback / Ready to send` | Enabled Submit button once trimmed `message` is non-blank | 3 |
| `Feedback / Sending` | Disabled inputs, progress indicator, and note that text stays saved if sending fails | 3 |
| `Feedback / Sent` | Confirmation heading and Done button returning to `Settings` | 3 |
| `Feedback / Failed` | Error heading, preserved draft & category, disclosure, and Retry button | 3 |
| `Settings` | Adds the Feedback navigation row (`SeerahIcons.Feedback` + disclosure label) and replaces static no-tracking subtitle with dynamic `AnalyticsConsentRepository.consentEnabled` state | 3 |
| `Settings / Privacy and analytics` | Backed by `PrivacyViewModel`: PRD §9 "What we measure", "What we never collect", `SeerahToggleRow` / `SeerahSwitch` opt-in control, and ADR 0008 + ADR 0010 IP/time disclosure | 3 |

Non-Penpot UI and build-type rules:

- **First Launch opt-in (`D2a`):** placed deterministically on `FirstLaunchStep.Welcome` (just above the primary CTA) **and** on `FirstLaunchStep.DownloadReady` if `Welcome` was bypassed by an already-cached update offer (`FirstLaunchViewModel.kt:93–99`), rendered via `SeerahToggleRow` (`OFF` by default) and `OFF`-by-default persisted on setup completion only if toggled.
- **`FeedbackKey` panel presentation (`SeerahShell.kt`):** mapped to `PanelPresentation.FULL_READER` (matching `SettingsKey` and `PrivacyKey` so the soft keyboard never collides with the compact bottom sheet), registered in **both** `polymorphic(NavKey::class)` and `polymorphic(SeerahRouteKey::class)` inside `SeerahNavigationSerializersModule`.
- **Unsupported builds (`preview`, `benchmark`, `nonMinifiedRelease`, `benchmarkRelease`):** when `FeedbackGateway.isSupported == false`, `SettingsScreen` hides the Feedback navigation row; `PrivacyScreen` and `FirstLaunchScreen` show a read-only disabled-in-preview notice instead of an active telemetry toggle.
- **Icon & design-system reuse:** add `SeerahIcons.Feedback` (Penpot vector drawable) to `:core:designsystem` and reuse existing `SeerahSwitch`, `SeerahToggleRow`, and `SeerahMultilineField` (`TextFieldState`) in `:feature:settings`.

## Privacy and security invariants

1. **Zero accounts, zero PII:** neither analytics nor feedback collects names, emails, GPS location, Android ID (`SSAID`), Advertising ID, or device model strings.
2. **Hard unlinkability:** `:core:analytics` / `:core:telemetry` and `FeedbackGateway` share zero identifiers (`install_id` never appears in feedback; `submission_id` never appears in analytics).
3. **Compile-time schema allowlist:** `AnalyticsEvent` is a closed Kotlin `sealed interface` with explicit `@SerialName` annotations on every subtype, property, and enum constant (preventing R8 minification drift and forbidding arbitrary key/value maps or user-entered strings).
4. **No Auto Backup or Device Transfer leakage:** all analytics state (`noBackupFilesDir/analytics/state.json`) and feedback draft files (`noBackupFilesDir/feedback/draft.json`) live under `context.noBackupFilesDir` (matching `UpdateModule.kt:79`), excluded from Google Cloud Auto Backup and Device-to-Device transfer regardless of `android:allowBackup`.
5. **No IP or header persistence anywhere:** the Worker disables `observability.logs.invocation_logs` (`false`) and `observability.traces.enabled` (`false`) so `request.cf` geolocation/ASN metadata is never captured. Edge rate limiting computes `HMAC-SHA256(IP_HASH_SALT, "${utcDate}:${endpoint}:${ip}")` strictly in RAM per request (`CF-Connecting-IP` required in production; missing header in production returns `400`).
6. **Clean opt-out & StrictMode safety:**
   - Fresh installs default `consentEnabled = false`.
   - `AnalyticsTracker.record(...)` returns immediately when `consentEnabled == false`.
   - Setting `consentEnabled = false` runs under a single `Mutex`, immediately cancels any in-flight OkHttp analytics call, deletes queued events and rotates/clears `install_id` atomically in DataStore `FileStorage`.
   - All initial DataStore/file reads run asynchronously off the main thread, complying with `StrictMode.ThreadPolicy.detectAll()` in `SeerahApplication.kt`.
7. **Transport & Data Saver policy:**
   - HTTPS only (`networkSecurityConfig`), no redirects, no cookies, no query strings, constant `User-Agent: Seerah-Telemetry/1` (matching ADR 0008 Decision 5's versionless constant `User-Agent` pattern in `UpdatePackageTransport.kt:84`; ADR 0010 intentionally keeps `app_version` only inside JSON payloads rather than headers).
   - Analytics flush predicate (matching `UpdateCheckPolicy.kt:29–50`): permitted only when active network has `NET_CAPABILITY_INTERNET && NET_CAPABILITY_VALIDATED` AND (`NET_CAPABILITY_NOT_METERED` OR `restrictBackgroundStatus != RESTRICT_BACKGROUND_STATUS_ENABLED`). User-tapped Feedback sends execute immediately over any validated network.

## Analytics HTTP contract (`POST /v1/<channel>/analytics`)

### Request envelope & payloads

Max streamed request body: `65,536` bytes (`64 KiB`). Max `events` array length: `50`.

```json
{
  "schema_version": 1,
  "install_id": "550e8400-e29b-41d4-a716-446655440000",
  "app_version": "0.1.0",
  "app_version_code": 1,
  "content_version": 1,
  "form_factor": "phone",
  "events": [
    {
      "record_id": "a9b1c2d3-1111-4222-8333-444455556666",
      "session_id": "f1e2d3c4-7777-4888-9999-000011112222",
      "client_ts_utc": 1796400000,
      "type": "session_started",
      "payload": {
        "mode": "explore"
      }
    }
  ]
}
```

Envelope fields:

- `schema_version`: integer `1`.
- `install_id`: UUID v4 generated locally while opted in.
- `app_version` / `app_version_code`: `BuildConfig.VERSION_NAME` (`String`, non-empty `<= 32` chars) and `BuildConfig.VERSION_CODE` (`Int`).
- `content_version`: nullable integer from `PackageStorage.observeInstalled(PackageKind.CONTENT)` at upload time via `TelemetryMetadataProvider` (distinct from `CorpusSummary.contentVersion` display string).
- `form_factor`: `"phone"` or `"tablet"` computed from `context.resources.configuration.smallestScreenWidthDp >= 600`.

Per-event wrapper fields:

- `record_id`: UUID v4 primary key in D1 `analytics_events` for idempotent retry deduplication.
- `session_id`: UUID v4 rotated on every foreground `ON_START`.
- `client_ts_utc`: Unix epoch seconds. Events older than `90` days or more than `7` days in the future are skipped individually by the server (`dropped_stale`) rather than failing newer valid events in the same batch.

### Event types (closed allowlist of 8 `@SerialName` types)

| PRD §9 metric | `type` | `payload` fields | Bounds & emitter |
| --- | --- | --- | --- |
| Sessions & active time | `session_started` | `mode` (`"explore" \| "story"`) | Emitted by `SessionLifecycleTracker` on `ON_START` (`mode` reflects whether `FollowAlongSession` is `Active`) |
| Sessions & active time | `session_ended` | `explore_seconds`, `story_seconds` | Integers `0..86400` measured with `SystemClock.elapsedRealtime()`; persisted checkpoint recovered on next launch if process is swipe-killed |
| Free exploration vs. story; events opened | `event_opened` | `event_id` | Slug `^[a-z0-9][a-z0-9_-]{0,63}$`; emitted by `SeerahSessionController.openEvent` and related-event reader links |
| Situations opened | `situation_opened` | `event_id`, `situation_id`, `mode` | Slugs; `mode` (`"explore" \| "story"` from `FollowAlongSession.Active`); emitted by `EventReaderViewModel` on situation load |
| Story mode start / resume | `story_started` | `story_id`, `resumed` | Slug + boolean; emitted by `DefaultSeerahSessionController` (`startStoryForEvent`, `resumeOnLaunch`, `returnToStory`) |
| Progress & drop-off points | `story_step_viewed` | `story_id`, `step_index`, `total_steps`, `is_last_step` | `0 <= step_index < total_steps <= 1000`; emitted by `DefaultSeerahSessionController` on each active step change (`start`, `next`, `previous`, `resume`); drop-off is inferred offline as max `step_index` in session |
| Reading completion progress | `event_completed` | `event_id` | Slug; emitted once by `EventReaderViewModel` when `ReadingProgressCalculator.eventStatus` transitions to `COMPLETE` (phases & totals joined offline per `content_version`) |
| Explanation / full narration opened | `text_detail_opened` | `kind`, `event_id`, `situation_id`, `text_id` | `kind`: `"explanation" \| "full_narration"`; `situation_id` nullable for event-level texts; slugs `<= 64` chars; emitted in `EventReaderViewModel` **only when expanding** (never on collapse) |

### Validation, HTTP responses, & client flush/retry rules

- **Server HTTP responses (`POST /v1/<channel>/analytics`):**
  - `202 Accepted`: `{ "accepted": N, "duplicates": M, "dropped_stale": K }` (when schema/envelope is valid; out-of-window `client_ts_utc` events increment `dropped_stale` without rejecting the batch).
  - `400 Bad Request`: invalid JSON, invalid envelope/slug/enum, `events.length` outside `1..50`, or missing `CF-Connecting-IP` in production.
  - `404 Not Found` / `405 Method Not Allowed` / `415 Unsupported Media Type`: unknown channel, non-POST, or non-`application/json`.
  - `413 Payload Too Large`: streamed body exceeds `65,536` UTF-8 bytes (measured while reading stream, not trusting `Content-Length`).
  - `429 Too Many Requests`: `ANALYTICS_LIMITER` triggered (`Retry-After: 60`).
  - `503 Service Unavailable`: transient D1 write failure.
- **Client flush, backoff, and timeouts (`OkHttpAnalyticsUploader`):**
  - Trigger flushes on foreground `ON_STOP` (and once on `ON_START` if `events.isNotEmpty()`), and during foreground sessions at most once every `10` minutes (`FLUSH_COOLDOWN_MS = 600_000L`) once buffered events reach `>= 10`.
  - Timeouts: `15 s` connect / read / write; single-flight `Mutex`; reads corrupted `state.json` safely by resetting to `AnalyticsState.Disabled`.
  - Remove uploaded events only on `202` (or permanent client errors `400`, `404`, `413`, `415`, `422` after incrementing a debug counter).
  - **Retryable failures (`429`, `408`, `5xx`, `IOException`):** preserve buffered events and enforce exponential backoff honoring `Retry-After` if present, otherwise `30 s * 2^attempt` (`±20%` jitter), capped at `6 h`, max `12` consecutive attempts before waiting for the next launch/manual session.

## Feedback HTTP contract (`POST /v1/<channel>/feedback`)

Max streamed UTF-8 body size: `12,288` bytes (`12 KiB`, safely covering `2,000` Arabic characters at `2–3` bytes/char plus JSON escaping and envelope metadata).

```json
{
  "schema_version": 1,
  "submission_id": "7f3c8a10-2222-4111-9000-abcdef123456",
  "category": "issue",
  "message": "...",
  "app_version": "0.1.0",
  "app_version_code": 1,
  "content_version": 1,
  "map_version": 1
}
```

Contract details:

- `category`: `"issue"`, `"suggestion"`, or `null`.
- `message`: trimmed string containing `1..2000` Unicode code points (`FeedbackScreen` enforces the character counter client-side, and Worker verifies both trimmed code-point count and `12 KiB` body cap).
- `content_version` / `map_version`: positive integer from `PackageStorage` or `null` if uninstalled.
- **Idempotency & draft behavior (`FeedbackDraftStore` + `FeedbackViewModel`):**
  - `submission_id` (UUID v4) is generated when tapping Submit and saved with `(category, message)` in `noBackupFilesDir/feedback/draft.json`.
  - Tapping **Retry** from `Failed` reuses the saved `submission_id`. Editing `message` or `category` after `Failed` clears/rotates `submission_id` so edited feedback is never silently discarded as a `200 duplicate`.
  - Navigating Back during `Sending` leaves the draft + `submission_id` intact cleanly; `Sent` wipes the draft completely.
- **HTTP responses & Kotlin gateway contract:**
  - `201 Created`: saved in D1 and forwarded (or queued for Cron) -> `FeedbackSubmitResult.Sent`.
  - `200 OK`: matching `submission_id` already accepted -> `FeedbackSubmitResult.Sent`.
  - `400` / `413` / `415` -> `FeedbackSubmitResult.ValidationError`.
  - `429` -> `FeedbackSubmitResult.RateLimited`.
  - `503` / `5xx` -> `FeedbackSubmitResult.ServerError`; `IOException` -> `FeedbackSubmitResult.NetworkError`.
  - `OkHttpFeedbackGateway` configures `20 s` connect/read/write timeouts and defines `interface FeedbackGateway` (`val isSupported: Boolean`, `suspend fun submit(submission: FeedbackSubmission): FeedbackSubmitResult`).

## Cloudflare Worker and D1 backend (`tools/telemetry/`)

### Wrangler configuration (`wrangler.jsonc`)

- Strict JSON/JSONC valid under project lint (`tsconfig.json` and `package.json` contain zero comments or trailing commas so `pre-commit` `check-json` passes).
- Current `compatibility_date` at Phase 1 implementation.
- Observability privacy lock:
  - `"observability": { "enabled": true, "logs": { "invocation_logs": false }, "traces": { "enabled": false } }`
  - Explicit `console.log(JSON.stringify({ route, channel, status, code }))` only — zero IPs, headers, payloads, or user text.
- Bindings:
  - D1: `TELEMETRY_DB`.
  - Native rate-limit bindings (`period: 60`):
    - `ANALYTICS_STABLE_LIMITER`: `limit: 5, period: 60`
    - `ANALYTICS_TEST_LIMITER`: `limit: 2, period: 60`
    - `FEEDBACK_LIMITER`: `limit: 2, period: 60`
  - Cron Trigger: `"crons": ["0 3 * * *"]`.
  - Vars: `FEEDBACK_GITHUB_REPO` (owner confirms private repo name before live deploy), `FEEDBACK_DELIVERY_MODE` (`"github"` in production, `"d1_only"` in local dev/CI).
  - Secrets (`wrangler secret put`): `GITHUB_FEEDBACK_TOKEN` and `IP_HASH_SALT`.

### D1 schema (`migrations/0001_init.sql`)

```sql
CREATE TABLE IF NOT EXISTS analytics_events (
    record_id TEXT PRIMARY KEY,
    channel TEXT NOT NULL CHECK (channel IN ('test', 'stable')),
    install_id TEXT NOT NULL,
    session_id TEXT NOT NULL,
    event_type TEXT NOT NULL CHECK (
        event_type IN (
            'session_started',
            'session_ended',
            'event_opened',
            'situation_opened',
            'story_started',
            'story_step_viewed',
            'event_completed',
            'text_detail_opened'
        )
    ),
    client_ts_utc INTEGER NOT NULL,
    received_at_utc INTEGER NOT NULL,
    app_version TEXT NOT NULL,
    app_version_code INTEGER NOT NULL,
    content_version INTEGER,
    form_factor TEXT NOT NULL CHECK (form_factor IN ('phone', 'tablet')),
    payload_json TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_analytics_received_at
    ON analytics_events (received_at_utc);

CREATE TABLE IF NOT EXISTS feedback_submissions (
    submission_id TEXT PRIMARY KEY,
    channel TEXT NOT NULL CHECK (channel IN ('test', 'stable')),
    category TEXT CHECK (category IS NULL OR category IN ('issue', 'suggestion')),
    message TEXT NOT NULL,
    app_version TEXT NOT NULL,
    app_version_code INTEGER NOT NULL,
    content_version INTEGER,
    map_version INTEGER,
    received_at_utc INTEGER NOT NULL,
    github_issue_number INTEGER,
    forwarded_at_utc INTEGER,
    retry_count INTEGER NOT NULL DEFAULT 0,
    last_error_code INTEGER,
    last_attempt_at_utc INTEGER
);

CREATE INDEX IF NOT EXISTS idx_feedback_pending
    ON feedback_submissions (forwarded_at_utc, retry_count, received_at_utc);
```

### Worker D1 writes, GitHub Issues format, and Cron maintenance

- **Analytics batch write:** split `events` into multi-row prepared statements of up to `8` rows (`8 * 12 = 96 <= 100` SQLite/D1 bind parameters per statement) using `INSERT OR IGNORE INTO analytics_events (...) VALUES ...`, executed inside `env.TELEMETRY_DB.batch(...)`. Before writing analytics, check a lightweight approximate daily analytics counter/cap if needed so feedback never shares saturation failure silently (`feedback` still writes independently unless D1 account quota is completely exhausted).
- **Feedback write & GitHub Issues (`POST https://api.github.com/repos/{FEEDBACK_GITHUB_REPO}/issues`):**
  - Insert via `INSERT OR IGNORE`. If `meta.changes === 0`, return `200 OK { "status": "duplicate" }`.
  - Request headers: `Authorization: Bearer ${env.GITHUB_FEEDBACK_TOKEN}`, `Accept: application/vnd.github+json`, `X-GitHub-Api-Version: 2022-11-28`, `User-Agent: seerah-telemetry-worker`, `Content-Type: application/json`, `AbortSignal.timeout(8000)`.
  - Issue `title` (contains zero user message text): `"[v${app_version}][${channel}] ${categoryLabel} (${submission_id.slice(0, 8)})"`.
  - Issue `labels`: `[channel, category ?? "general"]` (documented in bootstrap runbook to ensure labels exist or fall back cleanly).
  - Issue `body`: metadata table (`Submission ID`, `Channel`, `Category`, `App version`, `Content package`, `Map package`, `Received UTC`) followed by the user's `message` formatted strictly as a **4-space indented code block** (preventing Markdown image tracking pixels, raw HTML, `#issue` links, and `@mention` pings).
  - On HTTP `201`: run `UPDATE feedback_submissions SET message = '', github_issue_number = ?, forwarded_at_utc = ? WHERE submission_id = ?`.
  - On non-201 error: store `retry_count = retry_count + 1, last_error_code = status, last_attempt_at_utc = now`; emit a critical structured error log if `status === 401` (expired PAT alert). Return `201` to the client since the row is safely persisted in D1 (in `"d1_only"` mode, return `201` immediately and leave `message` intact for local inspection/Cron skip).
- **Daily Cron (`0 3 * * *` UTC):**
  1. Retry pending GitHub issues (`FEEDBACK_DELIVERY_MODE === 'github'`): `SELECT * FROM feedback_submissions WHERE forwarded_at_utc IS NULL AND retry_count < 10 AND received_at_utc < (? - 60) ORDER BY received_at_utc ASC LIMIT 10` (stays well under the `50` external subrequests/invocation Free Tier cap and avoids racing live requests). Stop retrying permanently on `400`/`422` (`retry_count = 99`).
  2. Prune `feedback_submissions`: delete up to `2000` rows where `forwarded_at_utc IS NOT NULL AND received_at_utc < (? - 30*86400)`.
  3. Prune `analytics_events`: run up to `5` batches of `DELETE FROM analytics_events WHERE record_id IN (SELECT record_id FROM analytics_events WHERE received_at_utc < (? - 90*86400) LIMIT 2000)` (`<= 10,000` rows/run), preventing `10 ms` CPU timeout or D1 daily write exhaustion.

### SQL reporting queries (`tools/telemetry/queries.sql`)

Checked-in read-only SQL file covering all five PRD §9 metrics (sessions/active duration, mode split, opened events/situations, story start/completion/drop-off histogram, and explanation/full-narration opens), validated against an actual SQLite/D1 Miniflare database populated in `tools/telemetry/` Vitest tests. Run manually by the owner with `npx wrangler d1 execute TELEMETRY_DB --remote --file=queries.sql`.

## Android modules, DI, and build types

```mermaid
flowchart TD
  App[":app (debug & release telemetry)<br/>src/telemetry/kotlin"] --> Telemetry[":core:telemetry<br/>DataStore + Lifecycle + OkHttp"]
  App --> Settings[":feature:settings<br/>Settings + Privacy + Feedback + FirstLaunch"]
  App --> Nav[":core:navigation<br/>FeedbackKey"]
  Telemetry --> Analytics[":core:analytics<br/>Contracts + @SerialName Events"]
  Session[":core:session"] --> Analytics
  Event[":feature:event"] --> Analytics
  Settings --> Analytics
```

### Module responsibilities & dependencies (`android/`)

- **`android/core/analytics/` (`:core:analytics`):**
  - Plugins: `seerah.android.library`, `seerah.hilt`, `alias(libs.plugins.kotlin.serialization)`.
  - Dependencies: `kotlinx-coroutines-core`, `kotlinx-serialization-core`, `kotlinx-serialization-json` (plus `junit4`/`kotlin-test` for serialization unit tests). Zero Android permissions, zero `OkHttp`, zero DataStore.
  - Public API (`app.seerah.analytics`): `AnalyticsEvent` (`@Serializable @SerialName`), `AnalyticsTracker`, `AnalyticsConsentRepository`, `AnalyticsMode`, `TelemetryMetadataProvider`, plus `@Singleton` no-op default bindings installed only when `:core:telemetry` is not linked (or bound cleanly via `src/telemetry/kotlin` vs `src/noTelemetry/kotlin` in `:app`). Binding `AnalyticsTracker` and `AnalyticsConsentRepository` in `:app` (`src/telemetry/kotlin` binds `:core:telemetry`'s real implementations; `src/noTelemetry/kotlin` binds no-op implementations) keeps Hilt deterministic with zero `@OptionalBinding` surprises.
- **`android/core/telemetry/` (`:core:telemetry`):**
  - Plugins: `seerah.android.library`, `seerah.hilt`, `alias(libs.plugins.kotlin.serialization)`.
  - Dependencies: `:core:analytics`, `androidx-datastore-core`, `androidx-lifecycle-process`, `okhttp-client`, `kotlinx-coroutines-core`, `kotlinx-serialization-core`, `kotlinx-serialization-json`. Zero `:core:content`, `:core:domain`, `:core:map`, `:core:navigation`, `:core:session`, `:core:ui`, `:core:update`, or `:core:userdata` dependencies.
  - Lifecycle attachment: `SessionLifecycleTracker` attaches inside `StartupCoordinator.start()` (avoiding `benchmark`'s `TrialApplication`), and `:app` installs `TelemetryMetadataProvider` reading `PackageStorage` `content_version`/`map_version` and `smallestScreenWidthDp >= 600`.
  - Dedicated `@Qualifier annotation class TelemetryConnection` for `:core:telemetry`'s `OkHttpClient` so it never collides with `:core:update`'s `@UpdateConnection` (`UpdateModule.kt:51–59`) and reuses an isolated hardened client without sharing `:core:update`'s update-channel dependency graph (`check_no_content_preview.py`). Both `OkHttpAnalyticsUploader` and `OkHttpFeedbackGateway` inside `src/telemetry/kotlin` share that single `@TelemetryConnection OkHttpClient` instance (saving thread/connection pools on Oppo A55).
- **`android/feature/settings/` (`:feature:settings`):**
  - Adds `FeedbackGateway` interface (`isSupported`, `submit`), `FeedbackSubmission`, `FeedbackSubmitResult`, `FeedbackDraftStore` (`noBackupFilesDir/feedback/draft.json`), `FeedbackViewModel`, `FeedbackScreen`, `FeedbackRoute`, `PrivacyViewModel`, and `FirstLaunchStep` consent toggle UI (`PrivacyScreen` + `SettingsScreen` + `FirstLaunchScreen`). Depends on `:core:analytics` (for `AnalyticsConsentRepository`), never on `:core:telemetry`, `okhttp-client`, `:core:navigation`, `:core:update`, or `:core:map`.
- **`android/core/navigation/` (`:core:navigation`):**
  - Adds `@Serializable data object FeedbackKey : SeerahRouteKey` registered in both `polymorphic(NavKey::class)` and `polymorphic(SeerahRouteKey::class)`.
- **`android/core/testing/` (`:core:testing`):**
  - Adds `FakeAnalyticsTracker` and `FakeAnalyticsConsentRepository` (used by `:core:session`, `:feature:event`, `:feature:settings`, and `:app` unit tests).
- **`DependencyRules.kt` & `DependencyRulesTest.kt`:**
  - `restricted`: add `:core:analytics -X> :core:.*` and `:core:telemetry -X> :core:(content|designsystem|domain|map|navigation|session|ui|update|userdata)` and update `:core:navigation` / `:core:ui` restrictions to block `:core:analytics` and `:core:telemetry`.
  - `enforceContentPreviewOnlyInPreview()`: forbid `:core:telemetry` on `preview`, `benchmark`, `nonMinifiedRelease`, and `benchmarkRelease` classpaths.

### All 6 build types (`android/app/build.gradle.kts`)

| Build type | `applicationId` | Source sets beyond `main` | `:core:update` | `:core:telemetry` | `TELEMETRY_BASE_URL` / `FeedbackGateway` |
| --- | --- | --- | --- | --- | --- |
| `release` | `app.seerah` | `signed`, `telemetry` | Yes (`stable`) | Yes | `https://seerah-telemetry.<account-subdomain>.workers.dev/v1/stable/` + `OkHttpFeedbackGateway` *(custom domain before public Play release)* |
| `debug` | `app.seerah.test` | `signed`, `telemetry` | Yes (`test`) | Yes | `https://seerah-telemetry.<account-subdomain>.workers.dev/v1/test/` + `OkHttpFeedbackGateway` |
| `preview` | `app.seerah.preview` | `preview`, `noTelemetry` | No | No | `TelemetryConfig.Disabled` + stub `FeedbackGateway` (`isSupported = false`) |
| `benchmark` | `app.seerah.benchmark` | `signed`, `benchmark`, `noTelemetry` | Yes (`stable`) | No | `TelemetryConfig.Disabled` + stub `FeedbackGateway` (`isSupported = false`) |
| `nonMinifiedRelease` | `app.seerah` | `signed`, `noTelemetry` | Yes (`stable`) | No | `TelemetryConfig.Disabled` + stub `FeedbackGateway` (`isSupported = false`) |
| `benchmarkRelease` | `app.seerah` | `signed`, `noTelemetry` | Yes (`stable`) | No | `TelemetryConfig.Disabled` + stub `FeedbackGateway` (`isSupported = false`) |

Manifest permissions: `INTERNET` and `ACCESS_NETWORK_STATE` remain declared in `:core:update` (present in all telemetry-enabled builds) and also on `:core:telemetry`'s own manifest so telemetry-enabled builds stay self-contained without ever merging `INTERNET` into `preview`.

### APK guards (`tools/android/`)

- **`check_no_content_preview.py` (`app-preview.apk`):** verify zero `Lapp/seerah/telemetry/` classes, zero `Lokhttp3/` HTTP client classes, zero telemetry host strings (`workers.dev` / configured telemetry host), and zero `android.permission.INTERNET` permission in the merged preview manifest.
- **`check_release_channel.py`:**
  - `release` (default): must contain `TELEMETRY_BASE_URL` for `v1/stable/` and **forbid** `v1/test/`.
  - `debug` (`--expect-test`): must contain `v1/test/` telemetry URL and **forbid** `v1/stable/`.
  - `benchmark` (`--allow-stripped-stable`): must forbid **both** `v1/stable/` and `v1/test/` telemetry URLs.
  - Update `tools/android/tests/test_check_release_channel.py` and `tools/android/tests/test_check_no_content_preview.py` to test all three modes cleanly.

## Phased build and verification plan

### Phase 1: Cloudflare Worker, D1 schema, and SQL reporting (`tools/telemetry/`)

- Implement `tools/telemetry/` Worker (`wrangler.jsonc`, `src/index.ts`, `migrations/0001_init.sql`, `queries.sql`, strict comment-free `tsconfig.json` & `package.json`).
- Add `@cloudflare/vitest-pool-workers` unit + D1 Miniflare integration tests covering: schema validation, `12 KiB` / `64 KiB` byte limits, `record_id` / `submission_id` deduplication, per-event stale-clock skipping, GitHub Issue creation & `message = ''` scrubbing, Cron retry & chunked deletes, rate-limiter key hashing (`missing CF-Connecting-IP`), and `queries.sql` execution against seeded rows.
- Add a Node LTS job in `.github/workflows/ci.yml` (SHA-pinned actions, explicit `permissions`, `timeout-minutes`, `persist-credentials: false`, `npm ci && npm test`, passing `actionlint` and `zizmor --offline`).

### Phase 2: `:core:analytics`, `:core:telemetry`, and app instrumentation

- Register `:core:analytics` and `:core:telemetry` in `android/settings.gradle.kts`, update `DependencyRules.kt` + `DependencyRulesTest.kt`, and add shared fakes in `:core:testing`.
- Implement all 8 `@SerialName` events, `AnalyticsConsentRepository`, unified `noBackupFilesDir/analytics/state.json`, `SessionLifecycleTracker`, and `OkHttpAnalyticsUploader`.
- Instrument `StartupCoordinator`, `DefaultSeerahSessionController`, `EventReaderViewModel`, and `SeerahShell` related-event navigation.
- Run JVM/Robolectric unit tests (including `MockWebServer` + TLS, Data Saver predicate, backoff/`429` retry, opt-out cancellation, and swipe-kill checkpoint recovery) plus an R8 full-mode serialization round-trip test for all 8 events, `FeedbackSubmission`, and `FeedbackKey`.

### Phase 3: Feedback UI, Privacy & FirstLaunch opt-in, and Roborazzi baselines

- Add `SeerahIcons.Feedback` to `:core:designsystem`, `FeedbackKey` to `:core:navigation`, and Feedback UI (`Empty`, `ReadyToSend`, `Sending`, `Sent`, `Failed`) + `PrivacyViewModel` + `FirstLaunchScreen` D2a switch inside `:feature:settings`.
- Wire `src/telemetry/kotlin` (`OkHttpFeedbackGateway`, `TelemetryModule`) vs `src/noTelemetry/kotlin` stubs in `android/app/` across all 6 build types.
- Generate and visually inspect Roborazzi baselines (`Phone`/`Tablet` × `Day`/`Night` × `1.0x`/`2.0x`, matching `SettingsScreenshotTest.kt`) for Feedback states, updated `SettingsScreen`, updated `PrivacyScreen`, and updated `FirstLaunchScreen`, and verify CI executes `:feature:settings:verifyRoborazziDebug`.

### Phase 4: APK guards, Cloudflare bootstrap, docs, and physical-device verification

- Update `check_release_channel.py`, `check_no_content_preview.py`, their Python unit tests, and `.github/workflows/android.yml`.
- Update `docs/engineering.md`, `ADR 0003`, `ADR 0008`, `ADR 0010` (mark `Accepted`), `android/README.md`, `CHANGELOG.md`, `THIRD_PARTY_NOTICES.md`, `docs/open-decisions.md`, and `docs/roadmap.md`.
- Bootstrap live Cloudflare infrastructure (one-time owner step): `wrangler d1 create`, `wrangler d1 migrations apply --remote`, `wrangler secret put GITHUB_FEEDBACK_TOKEN`, `wrangler secret put IP_HASH_SALT`, `wrangler deploy`, and verify zero-IP `invocation_logs: false` via `wrangler tail`.
- Verify on **all three** physical test devices (`Galaxy A54`, `Huawei MatePad 11.5` non-GMS, and `Oppo A55` on Android 13):
  1. Default opt-out sends zero HTTP requests (confirmed with `wrangler tail`).
  2. Opt-in records offline explore + story session, defers flush while metered + Data Saver ON, and flushes on Data Saver OFF / unmetered network (`queries.sql` confirms rows in `test` D1).
  3. Opting out clears pending local events and sends nothing further.
  4. Offline Feedback `Failed` survives `adb shell am force-stop app.seerah.test`; editing resets `submission_id`, unmodified Retry creates one `test`-labeled issue in the private GitHub repo, D1 scrubs `message = ''`, and local draft clears.
  5. Measure `app-release.apk` cold start & PSS memory against [ADR 0002](../adr/0002-proposed-stack.md) targets (`<= 4 s` Oppo A55, `<= 1.5 s` A54/MatePad, `<= 200 MB` PSS).
