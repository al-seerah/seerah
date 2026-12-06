# 0010. Feedback and analytics for v1

**Status:** Accepted by the owner on 2026-12-06 (revision 2 after [EGM design review](../design/egm-review-v1-feedback-and-analytics/consolidated_review_report.md); covers `D1a–D5a1`, Penpot-aligned `D6`, `D7a`, and private feedback repository `al-seerah/seerah-feedback`).

## Context

The [PRD](../prd/PRD-v0.2.ar.md) (§8–9) and [v1 requirements](../requirements.md) require two user-facing capabilities for closed beta and public release that App Shell Phase 5 left for a follow-up milestone ([v1 app shell specification](../design/v1-app-shell-spec.md) D5):

1. **Free-text feedback from inside the app (PRD §8):** users can report a problem or send a suggestion without creating an account and without linking the report structurally to a specific content item or reading state.
2. **Scoped usage analytics (PRD §9):** sessions and active time, free exploration vs. story mode, events and situations opened, progress and drop-off points, and explanation or full narration opened.

Governing constraints from PRD §§8–9 and prior ADRs:

- **PRD §8–9 exclusions:** no user accounts, no screen recording, no free-text feedback inside analytics, and no automatic crash reporting.
- **ADR 0010 privacy additions:** no location tracking, no Android or advertising IDs, no IP storage anywhere, and exclusion from Google Cloud Auto Backup / Device Transfer.
- **Zero cost until first public release (owner, [ADR 0008](0008-update-hosting-and-index.md)):** hosting and storage stay within free tiers during closed beta and before public launch, with no server or VPS to patch.
- **No Google Play Services dependency ([ADR 0002](0002-proposed-stack.md), [roadmap](../roadmap.md)):** Huawei MatePad 11.5 (one of the three approved test devices) ships without Google Play Services, so telemetry and feedback must use standard HTTPS without GMS.
- **Offline first and Data Saver respect ([engineering standards](../engineering.md), ADR 0008):** reading, map browsing, and follow-along happen offline, so analytics must buffer locally and respect metered/restricted background network settings.
- **Design and module boundaries ([ADR 0003](0003-v1-architecture-and-modules.md)):** the Penpot **Design** boards approved on 2026-11-22 fix the `Feedback` (`Empty`, `Ready to send`, `Sending`, `Sent`, `Failed`) and `Settings / Privacy and analytics` UX. Gradle rules (`DependencyRules.kt`) keep analytics uploaders and network code out of `preview` and benchmark builds (`benchmark`, `nonMinifiedRelease`, `benchmarkRelease`).

## Options compared

### 1. Analytics backend and Android client (`D1`)

| Option | For | Against |
| --- | --- | --- |
| **Cloudflare Worker + D1 + thin OkHttp client (D1a, chosen)** | Reuses the Cloudflare account from [ADR 0008](0008-update-hosting-and-index.md); free tier gives `100,000` Worker requests/day, `10 ms` CPU/invocation, `3` Cron Triggers/Worker (`5`/account), D1 `5,000,000` rows read/day, `100,000` rows written/day, `5 GB` storage (`500 MB` per DB); zero third-party SDK, zero Google Play Services, zero native libraries; full control to never store client IPs | Owner queries reports via checked-in `tools/telemetry/queries.sql` + Wrangler instead of a hosted UI |
| PostHog Cloud (EU) via custom OkHttp batch client (D1b) | `1,000,000` free events/month and built-in retention/funnel UI, no Google Play Services over raw HTTPS | Adds an external third-party data processor |
| TelemetryDeck (D1c) | Privacy-first hosted, `100,000` free signals/month | Adds another vendor account outside Cloudflare |
| Firebase Analytics (ruled out) | Zero server code | Requires Google Play Services (degrades or fails on Huawei MatePad 11.5) and pulls closed-source SDK telemetry |

**Choice (owner, 2026-12-04):** Cloudflare Worker + D1 + a thin OkHttp batch client reusing the project's pinned `okhttp-client` dependency.

### 2. Consent and default state (`D2`)

| Option | For | Against |
| --- | --- | --- |
| **Opt-in (`OFF` by default) asked once at first launch and toggleable in Settings (D2a, chosen)** | Explicit consent before any usage event ever leaves the device | Lower participation if most closed-beta testers keep default `OFF` |
| `ON` by default with setup disclosure and Settings opt-out (D2b) | Larger closed-beta sample | Collects events before explicit opt-in |
| `OFF` by default, hidden inside Settings only (D2c) | Touches no onboarding UI | Easy for closed-beta testers to overlook |

**Choice (owner, 2026-12-04):** Opt-in (`OFF` by default), surfaced once as a non-blocking toggle during first-launch setup and editable anytime in `Settings / Privacy and analytics`.

### 3. Anonymous identifier and retention (`D3`)

| Option | For | Against |
| --- | --- | --- |
| **App-generated random install UUID (`install_id`) + `90`-day raw event retention (D3a, chosen)** | Measures multi-session counts, completion progress, and drop-off points required by PRD §9 without accounts or device IDs; wiped and rotated on opt-out | Sessions from one opted-in install are correlatable within the `90`-day retention window |
| Session-only random UUID (D3b) | Unlinkable across app restarts | Cannot distinguish multi-session progress from single-session churn |

**Choice (owner, 2026-12-04):** App-generated random install UUID (UUID v4) stored solely in `noBackupFilesDir`, never attached to feedback, erased on opt-out, and pruned from D1 after `90` days.

### 4. Offline analytics buffering (`D4`)

| Option | For | Against |
| --- | --- | --- |
| **Bounded local queue (`500` events / `256 KiB`, FIFO eviction) flushed in batches when online (D4a, chosen)** | Captures offline reading and follow-along within bounded storage while honoring Data Saver | Adds client queue serialization and retry state |
| Online-only immediate send (D4b) | Minimal client | Drops nearly all offline usage |

**Choice (owner, 2026-12-04):** Bounded local queue inside one atomic DataStore state file under `noBackupFilesDir`, batched over HTTPS when Data Saver permits.

### 5. Feedback delivery, fields, and offline behavior (`D5a1`, `D6`, `D7a`)

Note: `D5a1` denotes Cloudflare Worker + D1 safety log forwarding to private GitHub Issues (as opposed to `D5a2`, email delivery).

| Area | Chosen | Alternatives and trade-off |
| --- | --- | --- |
| **Delivery backend (`D5a1`)** | **Cloudflare Worker -> D1 safety log + private GitHub Issues** via fine-grained PAT (`issues: write` on one private repo), scrubbing `message` from D1 immediately upon GitHub `201` and retrying transient failures via daily Cron | Direct synchronous GitHub-only relay (`503` on transient outage) uses zero D1 rows but drops submissions during PAT rotation; email needs extra credentials; Formspree adds an external processor; `mailto:` leaves the app and breaks Penpot's 5-state flow |
| **Form fields & disclosure (`D6`)** | **Penpot-aligned inputs (`category`: optional `"issue"` / `"suggestion"`, free-text `message`) + disclosed versions** (`app_version`, `app_version_code`, `content_version`, `map_version`), text-only | Adding an optional contact input (`D6a`) or screenshot attachments would alter the approved 2026-11-22 Penpot `Feedback` boards; owner confirmed keeping the exact Penpot layout on 2026-12-06 |
| **Offline behavior (`D7a`)** | **Online send with local draft persistence (`FeedbackDraftStore` in `noBackupFilesDir`) across `Failed` and restarts** | A background WorkManager outbox requires a new "Queued" UI state absent from the approved Penpot boards |

## Decision

```mermaid
flowchart LR
  App[":app (debug/release only)<br/>OkHttp HTTPS + compile-time URL"] --> Worker["Cloudflare Worker<br/>Rate limits + strict schema validation"]
  Worker -- "Analytics batch (if opted in)" --> D1[("Cloudflare D1<br/>analytics_events · 90-day TTL")]
  Worker -- "Feedback safety row" --> D1F[("Cloudflare D1<br/>feedback_submissions (scrubbed on forward)")]
  Worker -- "Create issue (fine-grained PAT)" --> GH["Private GitHub Repo Issues"]
  Cron["Daily Cron Trigger (03:00 UTC)"] -- "Chunked prune & bounded retry" --> D1
```

1. **Dedicated Cloudflare Worker + D1 (`tools/telemetry/`):**
   - One Worker exposes `POST /v1/<channel>/analytics` and `POST /v1/<channel>/feedback`, isolated from the Cloudflare Pages static update site ([ADR 0008](0008-update-hosting-and-index.md)).
   - **Hosting addresses (mirroring ADR 0008 Decision 3):** pre-public/closed-beta `debug` builds target `https://seerah-telemetry.<account-subdomain>.workers.dev/v1/test/`; pre-public `release` builds target `https://seerah-telemetry.<account-subdomain>.workers.dev/v1/stable/`. Public Play Store builds require settling the custom domain [open decision](../open-decisions.md) before public launch (both because compile-time URLs are permanent once shipped and because `workers.dev` can face ISP filtering in some MENA networks).
   - Worker observability sets `observability.logs.invocation_logs: false` and `observability.traces.enabled: false` so Cloudflare's runtime never persists `request.cf` geolocation/ASN fields automatically. Worker code logs only minimal status-code JSON lines with zero IPs, headers, analytics payloads, or feedback message text.
2. **Zero IP storage and edge rate limiting:**
   - The Worker computes an ephemeral `HMAC-SHA256(key = IP_HASH_SALT, data = "${utcDate}:${endpoint}:${ip}")` in memory strictly as the key passed to Cloudflare's native `ratelimits` bindings (`60 s` fixed windows: `ANALYTICS_LIMITER` at `5/60s` on `stable` and `2/60s` on `test`; `FEEDBACK_LIMITER` at `2/60s`). Neither the raw IP nor its hash is stored in D1, Worker logs, or GitHub Issues.
   - Because any HTTPS connection exposes connecting IP and request time to Cloudflare's edge at the moment of the request, `Settings / Privacy and analytics` discloses this explicitly alongside the ADR 0008 update-check disclosure.
3. **Private GitHub feedback inbox (`D5a1`) and immediate D1 scrubbing:**
   - `POST /v1/<channel>/feedback` enforces a `12,288`-byte (`12 KiB`) streamed UTF-8 body cap (accommodating 2,000 Arabic UTF-8 characters plus JSON fields) and `1..2000` trimmed code points.
   - The Worker records an idempotent row in `feedback_submissions` (keyed by client `submission_id` UUID) and creates an Issue in the private repository configured by `FEEDBACK_GITHUB_REPO` (`al-seerah/seerah-feedback` in production) using a fine-grained PAT secret (`GITHUB_FEEDBACK_TOKEN`, `issues: write` on that single private repo). To prevent Markdown tracking-pixel and mention abuse, user `message` text is rendered strictly inside a 4-space indented code block with a static non-user issue title.
   - Immediately upon confirmed GitHub `201` creation, the Worker scrubs `message = ''` in D1 (`forwarded_at_utc` + `github_issue_number` stored), avoiding dual 90-day retention of user prose. If GitHub temporarily fails after D1 insert succeeds, the Worker returns `201` and the daily Cron Trigger retries a bounded batch (`LIMIT 10`, skipping permanent `400`/`422` errors and alerting loudly on `401` token expiry). Dedupe rows (`forwarded_at_utc IS NOT NULL`) are pruned after `30` days.
4. **D1 write efficiency, `90`-day retention, and SQL reporting (`D3a`):**
   - `analytics_events` uses one secondary index (`idx_analytics_received_at` on `received_at_utc`) and 8-row multi-row `INSERT OR IGNORE` statements to stay well within Cloudflare Free Tier's `10 ms` CPU limit and `100,000` rows written/day quota, while reserving write headroom for feedback.
   - A daily Cron Trigger (`0 3 * * *` UTC) deletes aged `analytics_events` rows (`> 90` days) in bounded chunks (`LIMIT 2000`, max `10,000` rows/run) so cleanup never hits `10 ms` CPU or exhausts a day's D1 writes.
   - Reports use checked-in `tools/telemetry/queries.sql` run against D1 via Wrangler, covering the five PRD §9 metrics without maintaining a separate analytics CLI prematurely.
5. **Android module boundaries (`:core:analytics` contracts + signed-only `:core:telemetry` transport):**
   - **`:core:analytics`** (`app.seerah.analytics`, `seerah.android.library`, `seerah.hilt`): pure, network-free module with **zero** `OkHttp` dependency and **zero** Android network permissions. Owns the closed `AnalyticsEvent` sealed hierarchy (8 `@SerialName`-annotated event types), `AnalyticsTracker`, `AnalyticsConsentRepository`, `AnalyticsMode`, `TelemetryMetadataProvider`, and default no-op bindings for `preview` / benchmark builds.
   - **`:core:telemetry`** (`app.seerah.telemetry`, `seerah.android.library`, `seerah.hilt`): signed-only transport module linked **exclusively** in `debug` and `release` via `:app`'s `src/telemetry/kotlin` source set. Owns `noBackupFilesDir/analytics/state.json` (single atomic DataStore combining consent, `install_id`, active-session checkpoint, and the `500`-event / `256 KiB` queue), `SessionLifecycleTracker` (`ProcessLifecycleOwner`), `OkHttpAnalyticsUploader`, and `OkHttpFeedbackGateway` (sharing a hardened OkHttp pool).
   - **`:feature:settings` (`FeedbackRoute` / `FeedbackScreen` / `FeedbackViewModel` + `FeedbackGateway`):** hosts the 5-state Feedback UI directly inside `:feature:settings` alongside `SettingsScreen`, `PrivacyScreen`, and `FirstLaunchScreen` (avoiding a separate single-screen `:feature:feedback` Gradle module), with `FeedbackDraftStore` in `noBackupFilesDir`. Only `FeedbackKey` is added to `:core:navigation`.
6. **Gradle enforcement (`DependencyRules.kt`) across all 6 build types:**
   - `:core:analytics -X> :core:.*` (cannot pull content, map, domain, update, userdata, navigation, ui, or session).
   - `:core:telemetry -X> :core:(content|designsystem|domain|map|navigation|session|ui|update|userdata)`.
   - `enforceContentPreviewOnlyInPreview()` forbids `:core:telemetry` on `preview`, `benchmark`, `nonMinifiedRelease`, and `benchmarkRelease` classpaths (where `src/noTelemetry/kotlin` supplies no-op/unsupported stubs and zero telemetry URLs).
   - APK guards (`tools/android/check_release_channel.py` and `check_no_content_preview.py`) verify `release` locks to `stable`, `debug` (`.test`) locks to `test`, `benchmark` contains neither URL, and `preview` contains zero `Lapp/seerah/telemetry/` classes, `OkHttp`, telemetry URLs, or `INTERNET` permission.
7. **Amendment to ADR 0003 and ADR 0008 network policy:**
   - [ADR 0003](0003-v1-architecture-and-modules.md) and [ADR 0008](0008-update-hosting-and-index.md) restricted network calls to update checks and user-started downloads. With this ADR accepted, allowed HTTPS-only network uses expand to four bounded purposes:
     1. Automatic daily update-index check (`core:update`, ADR 0008).
     2. User-started content and map package downloads (`core:update`, ADR 0008).
     3. Opt-in batched usage analytics upload respecting Data Saver (`core:telemetry`, this ADR).
     4. User-submitted feedback (`core:telemetry` / `:feature:settings`, this ADR).

## Consequences

- **No Google Play Services or native `.so` footprint:** runs identically on Galaxy A54, Huawei MatePad 11.5 (non-GMS), and Oppo A55 (Android 13), without changing `16 KB` native page-size alignment.
- **No cloud-backup or opt-out leaks:** keeping both `analytics-state.json` and `feedback-draft.json` inside `noBackupFilesDir` avoids Auto Backup drift, and a single `Mutex` guarantees opt-out wipes queued state and cancels in-flight HTTP calls cleanly.
- **Prerequisites before live closed-beta deployment:** the owner configures one Cloudflare D1 database (`TELEMETRY_DB`), the private `al-seerah/seerah-feedback` repository (`FEEDBACK_GITHUB_REPO`) + fine-grained PAT (`GITHUB_FEEDBACK_TOKEN`), and `IP_HASH_SALT` in Wrangler secrets (kept off git, matching ADR 0008).
- **Public domain gate:** settling the custom domain in [open decisions](../open-decisions.md) governs public Play release builds for both `updateIndexUrl` (ADR 0008) and `TELEMETRY_BASE_URL` (this ADR).
- **Synchronized doc updates:** [engineering.md](../engineering.md), [ADR 0003](0003-v1-architecture-and-modules.md), and [ADR 0008](0008-update-hosting-and-index.md) were updated alongside acceptance of this ADR so repository network and module rules stay consistent.

## Risks and mitigations

- **Cloudflare Free tier limits (`100,000` req/day, `10 ms` CPU, `100,000` D1 writes/day):** batching (`<= 50` events/req), multi-row inserts (`8` rows/statement), `10`-minute foreground flush coalescing, `5/60s` edge rate limits, single secondary index, and chunked Cron deletes protect feedback availability and CPU margins.
- **Regional ISP filtering of `workers.dev` in MENA:** acceptable for closed beta while tracked explicitly against the pre-public custom domain open decision.
- **PAT expiration or spam flooding the private feedback repo:** `FEEDBACK_LIMITER` (`2/60s` per HMAC key), `12 KiB` body limits, 4-space code-block escaping, bounded Cron retries (`retry_count < 10`), and explicit `401` log alerts contain abuse and prevent silent backlog buildup.

## References

- [PRD v0.2 (§§8–9)](../prd/PRD-v0.2.ar.md#8-الحسابات-والملاحظات) and [v1 requirements digest](../requirements.md)
- [v1 feedback and analytics specification](../design/v1-feedback-and-analytics-spec.md) and [EGM review](../design/egm-review-v1-feedback-and-analytics/consolidated_review_report.md)
- [ADR 0002](0002-proposed-stack.md), [ADR 0003](0003-v1-architecture-and-modules.md), [ADR 0008](0008-update-hosting-and-index.md)
- [Cloudflare Workers limits](https://developers.cloudflare.com/workers/platform/limits/), [D1 limits](https://developers.cloudflare.com/d1/platform/limits/), [Rate Limiting API](https://developers.cloudflare.com/workers/runtime-apis/bindings/rate-limit/), [Workers Logs](https://developers.cloudflare.com/workers/observability/logs/workers-logs/), and [Cron Triggers](https://developers.cloudflare.com/workers/configuration/cron-triggers/)
