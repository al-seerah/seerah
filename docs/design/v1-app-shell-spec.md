<!--
SPDX-FileCopyrightText: 2026 Mohamed Farag
SPDX-License-Identifier: Apache-2.0
-->

# v1 app shell and feature integration

**Status** — Approved by the owner on 2026-11-30 (revision 3). Revised after the [EGM review](egm-review-v1-app-shell/consolidated_review_report.md) (54 findings). The owner answered decisions D1–D15 on 2026-11-30. The owner set the scope on 2026-11-29: the v1 shell in one specification, built in phases. Feedback and analytics are v1 requirements, but they wait for their own open decisions and get a follow-up milestone (D5).

## Goal

Turn the finished core modules into the app the owner approved in Penpot. The user opens the app and sees one long-lived map of the Arabian Peninsula. They move through time, open events and places, read the original texts with their sources, follow the story step by step when they choose, and manage content updates. Everything works offline once the packages are installed.

This milestone builds the screens, the map layers that draw content, and the wiring between modules. It adds no content and no facts. Real content arrives only through signed packages from the private `seerah-content` repository.

## Terms

| Term | Meaning |
| --- | --- |
| Phase, event, situation | The content levels in the [requirements](../requirements.md#content-model): a phase holds events, and a large event holds situations |
| Story, chapter, scene, step | The story layer in [exploration and story](exploration-and-story.md#structure-of-a-story). A step is one complete shot |
| Bookmark | The saved story position (`FollowAlongBookmark`) |
| Shot size | `wide`, `medium` or `close` framing, never a zoom number |
| Area | A region with soft edges (`Area`). The Penpot word "realms" means areas such as kingdoms |
| Saved focus | The place or event saved in the explore session |
| Highlight | Emphasis a story step or an opened event puts on the map. It is not saved |
| Live state | What the app is showing right now: time, opened item, follow-along status. See [Live state](#live-state) |
| `benchmark` build type | The existing release-like build for the map trial. It is not the future `:benchmarks` module |

## What exists and what this milestone adds

| Area | Exists on `main` (reused) | This milestone adds |
| --- | --- | --- |
| Map | `:core:map`: `SeerahMap`, `MapCamera`, `MapEvent`, `MapPackageBinding`, style and camera limits. It draws terrain only | Content layers, a scene input, tap reporting and camera framing ([Map content](#map-content)) |
| Rules | `:core:domain`: `TimelineAxis`, `TimeStateResolver`, `CertaintyNoteResolver`, `FollowAlongEngine`, `MapSnapshotBuilder` (`forExploration`, `forStoryStep`) | A helper for "return to story". Nothing else |
| Content | `:core:content`: verification, storage, `ContentRepository` (`observeContentState`, `observeEventDetail`, `observeStory`), `PackageStorage` (`observeInstalled`, `readActiveMapMetadata`, `cleanupOrphanedFiles`) | A generation on results, a stories-for-event query, a public retry ([Content changes](#changes-to-existing-modules)) |
| User data | `:core:userdata`: the explore session | A display settings store, and progress if D3 keeps it |
| Updates | `:core:update`: check, offer, download, resume, cancel ([update spec](v1-update-spec.md)) | Its "Shell integration" phase, an install state and a space figure |
| App | `:app`: edge-to-edge and RTL in `MainActivity` and `SeerahApp`, Hilt root, a placeholder screen; the map trial in the `benchmark` build type | The shell: the map, panels, startup, restore and `UpdateConfig` |
| New modules | — | `:core:designsystem`, `:core:ui`, `:core:navigation`, `:core:testing`, the live-state module (D15), `:feature:explore`, `:feature:index`, `:feature:event`, `:feature:settings`, `:benchmarks`. Each is created in the phase that first uses it ([ADR 0003](../adr/0003-v1-architecture-and-modules.md)) |

The architecture in ADR 0003 stands: one map created once, content in panels over it, Navigation 3, Hilt, ViewModels with `StateFlow`, and the module dependency rules. D15 asks for one addition to its module list.

## The approved design

The Penpot file **Design** holds the approved screens (owner approval, 2026-11-22). Each screen has a `Mobile` (430 × 932) and a `Tablet` (1194 × 834) board. Names below are the board names without the `Mobile /` or `Tablet /` prefix.

**Rule for using Penpot.** Only interface wording, layout, colours, type and spacing come from Penpot. Penpot's example events, dates, places, verses and narrations ("نص للمعاينة" and the Hijrah and Badr boards) are layout samples, never content. Code, strings and screenshot fixtures use the synthetic data in [`content/example`](../../content/README.md), as [AGENTS.md](../../AGENTS.md#content-integrity-non-negotiable) requires. Each phase cites the board for every screen it builds.

| Penpot page | Boards | Phase |
| --- | --- | --- |
| Components & tokens | `Components / Icons`, `Components / Core`, `Spec / Map labels`, `Spec / Interaction states`, `Spec / Accessibility`, `Spec / Time transitions` | 1, 2 |
| Map | `Map / Home`, `Map / Overview zoom · realms`, `Map / Home · timeline pulled up (year summary)`, `Map / Home · events layer hidden`, `Map / Empty year`, `Map / Hijrah · event opened`, `Map / Hijrah · explore stations`, `Map / Badr · event opened`, `Map / Badr · situations`, `Map / Badr · introductions shown`, `Map / Badr · events layer hidden`, `Map / Map options`, `Map / Map options · Badr`, `Map / Verse · Quran and place`, `Map / Place · …` (four place sheets and one at a later year), `Map / Situation · place unknown`, `Map / Situation · only general place known` | 2 |
| Map | `Map / Change order unknown`, `Map / No more detail at this zoom`, `Map / Birth · time range`, `Map / Start of prophethood` | See D14 |
| Map | `Map / Hijrah · event opened · story in progress`, `Map / Hijrah · follow-along step 2 of 4`, `Map / Exploring another year · story paused` | 4 |
| Index & phases | `Index / Phases` | 3 |
| Reading | `Reading / Situation · في الغار`, `Reading / Text settings`, `Reading / Text size 200% · test`, `Reading / Loading`, the `Badr ·` excerpt, full-narration and explanation boards, `Reading / Narration source sheet`, `Reading / Verse source sheet` | 3 |
| Reading | `Reading / Follow-along · step 1 of 4`, `Reading / Follow-along · step 2 of 4` | 4 |
| Year & follow-along | `Year / Year picker`, `Year / Year page · ١ هـ` | 2 |
| Year & follow-along | `Follow-along / Resume sheet`, `Follow-along / Return to story after exploring` | 4 |
| Offline & updates | `Offline / Content on device`, `Offline / Update downloading`, `Offline / Update verifying`, `Offline / Update done`, `Offline / Update paused`, `Offline / Not enough space` | 5 |
| Onboarding & download | `Onboarding / Welcome`, `Onboarding / Download content`, `Onboarding / Downloading (option A · wait)`, `Onboarding / No connection on first download` | 5 |
| Onboarding & download | `Onboarding / Downloading (option B · start while downloading)` | Not built (D1) |
| Feedback & settings | `Settings`, `Settings / Sources and editions`, `Settings / Privacy and analytics` | 5 |
| Feedback & settings | `Feedback / Empty`, `Ready to send`, `Sending`, `Sent`, `Failed` | Follow-up (D5) |
| Later (after v1) | `Later / Search · …` | Not built: search is out of v1 |
| Desktop Web | All boards | Not built: v1 is Android only |

**Missing from the design:** a presentation for events and places outside the map ([ADR 0005](../adr/0005-content-model-exploration-and-story.md), [exploration and story](exploration-and-story.md#visibility)), the notification permission request, the user data recovery screen, phone landscape, and tablet portrait. This spec proposes each below. The owner may want Penpot boards for them first.

## Owner decisions

The owner answered D1–D15 on 2026-11-30.

| ID | Question | Decision | Effect |
| --- | --- | --- | --- |
| D1 | **First launch.** How do the first packages reach the phone? | (a) Download both at setup, then start (Penpot option A). The other options were: start with content while the map downloads, Play Asset Delivery, and content inside the APK with the map downloaded. | Phase 5 builds `Onboarding / Welcome`, `Download content`, `Downloading (option A · wait)` and `No connection on first download`. Option B's board is not built. |
| D2 | **Timeline range.** The Penpot time bar runs from the birth to the death. The compiler derives the range from dated content (`min_timeline_point`, `max_timeline_point` in [`compiler.py`](../../tools/content/src/seerah_content/compiler.py)). | (a) Keep the derived range. v1 shows only the years its content covers. | No change to the content format. |
| D3 | **Reading progress.** What the index marks mean: complete (مكتمل), in progress (قيد القراءة), skipped (تم تجاوزها), and the percentage. | (a) An event is complete when the user has opened all its situations, and in progress when some were opened. An event without situations is complete when opened. A phase is skipped when it is `skippable` and the user chose to skip it. A phase's percentage is its complete events over all its events. | Phase 3 adds a progress file on the device only. |
| D4 | **Penpot features the requirements do not list.** | (b) Build all of them in v1: copy and share in the reader, text settings, map options and the layer toggle. Copied or shared text always carries its source. | Phase 3 builds copy and share. The [asset rights inventory](../open-decisions.md) is still open, so the share text and its source format are checked again when it is decided. |
| D5 | **Feedback and analytics.** | (a) A follow-up milestone, started when their open decisions are made. This milestone collects and sends nothing. | The roadmap lists the follow-up milestone. |
| D6 | **Devices.** | All three test devices are available again: the Oppo A55, the Galaxy A54 and the Huawei MatePad 11.5. | Every phase checks on all three, against [ADR 0002](../adr/0002-proposed-stack.md)'s target for each device. |
| D7 | **Startup view.** What a fresh install, or a session that cannot be restored, shows first. | (a) The earliest timeline point, at a wide shot of the whole map. | No new data needed. |
| D8 | **The map in the real app.** `enforceMapOnlyInBenchmark` keeps `:core:map` out of every build except `benchmark`. | (b) Keep the map trial open. Replace the rule with one that keeps only trial code out of release. Keep the `benchmark` build type, on its own application class, for the trial's pending Oppo A55 and MatePad measurements, which can now run. | Phase 2 changes the rule, ADR 0007's note and `android/README.md`. |
| D9 | **Content for development** before the key ceremony. | (a) ADR 0007 decision 10's unsigned preview of a content folder, in a separate `preview` build type that never ships, with a new release guard. | Phase 1. No test key in any build. |
| D10 | **Content for performance checks.** Release builds ship an empty key ring until the key ceremony. | (a) Hold the key ceremony before Phase 2. | The [signing runbook](../signing-runbook.md) ceremony is a dependency of Phase 2. It also unblocks Phase 5's update checks. |
| D11 | **Story-mode details.** | As proposed: the last step shows "end of story" with Exit. Starting a story that would replace the saved bookmark asks first. "Follow the story" is hidden on an event with no scene. An event with scenes in several stories opens the first story by story order. | Phase 4. |
| D12 | **Notification permission** (Android 13+). | (a) Ask on the first download tap. If refused, the download still runs and progress shows in the app. | Phase 5. |
| D13 | **Month choice on the time bar.** | (a) The time bar and year picker choose years only. Months appear only through an opened event or a story step. | Phase 2. |
| D14 | **Board states without data:** "Change order unknown", "No more detail at this zoom", "Birth · time range", "Start of prophethood". | (a) Not built in v1. | They come later with the data they need. |
| D15 | **Where the live state lives.** | (a) A new module `:core:session` (Android library on `:core:domain`, `:core:content` and `:core:userdata`), recorded as a note in ADR 0003. | Phase 2 creates it and adds the note. |

**Decisions that stay open.** Backup and restore after reinstall stays an [open decision](../open-decisions.md). Until it is made, the backup and data-transfer rules are written explicitly: content stays excluded, and every new user data file follows the platform default, as the explore session does today. How the app explains reconstructed terrain also stays open.

### D1 comparison (record)

The comparison the owner saw before choosing (a).

| | (a) Download, wait | (b) Download, start early | (c) Play Asset Delivery | (d) Content in APK, map downloaded |
| --- | --- | --- | --- | --- |
| First open without network | "No connection on first download" | Same | Works after a first-run copy and check | Reading works; the map waits |
| Owner's CI test builds | Work | Work | Do not get the assets: Play only ([ADR 0008](../adr/0008-update-hosting-and-index.md)) | Work |
| First-run work | Download and install both | Same, and every screen handles a missing map | Copy and verify from the asset | Verify the bundled content, download the map |
| Peak space during install | Archive plus installed copy | Same | Asset plus installed copy, kept | Same as (a) for the map |
| Needs the key ceremony | Yes | Yes | Yes | Yes |
| Data Saver | User-started: uses `checkNow()` and `startDownload()`, not `checkIfDue()` | Same | Not affected | Same as (a) for the map |

The owner has said that size itself is not a constraint ([open decisions](../open-decisions.md)). The PRD frames this as a full download before use against starting while downloading.

## Live state

One app-scoped holder owns what the app shows now. It is the only caller of `FollowAlongEngine` and the only writer of the explore session. Features read its state and call its actions. Its module is D15.

| Part | Content |
| --- | --- |
| State (`StateFlow`) | Content generation; exploration time and saved focus; opened item; `FollowAlongState` (inactive, active, suspended) with its story; highlight |
| Actions | Pick time, open event, open place, close panel, start story for event, next step, previous step, pause by exploring, return to story, exit story, resume on launch |
| Map input | Exploration: `MapSnapshotBuilder.forExploration(corpus, query)` from time and focus. Active story: `forStoryStep(corpus, step, sceneEventId)` |
| Camera | A one-time command stream (frame a target at a shot size). Panning and zooming never write state |
| Saving | Reads the session once at startup. Writes on committed actions only: opening an item, a step change, a picked time. Time-bar scrubbing writes once when it settles, after a named debounce constant |

| User action | Live state | Saved session | Follow-along |
| --- | --- | --- | --- |
| Pick a year on the time bar or year picker | Time; opened item closes | Time | Active story pauses ("Exploring another year · story paused") |
| Open an event from the map or index | Time and focus at the event's documented precision | Time and focus together | Pauses; bookmark unchanged |
| Open a place | Focus | Focus | Pauses |
| Pan or zoom during a step | Nothing | Nothing | Stays active |
| Tap a place or marker during a story | Opens it as exploration | Focus | Pauses |
| Follow the story (تابع القصة) | Story state | Bookmark | Starts, by the user only (D11 for no scene or several) |
| Next, previous | Step | Bookmark | Moves one step. First and last step per D11 |
| "Explore here" step | Map unlocked for exploration | — | Waits on this step |
| Return to story | Map from the current step | — | Resumes |
| Exit story | Exploration at the last step's time | Bookmark kept, unless D11 says otherwise | Inactive |
| Cold start | Restore per the user data spec | — | Suspended; the Resume sheet offers to continue |
| Return after the system ended the process in the background | Restore the saved panel and camera from saved instance state | — | As it was. No Resume sheet |

A story step keeps its own time with the bookmark. Stepping does not write the exploration time, as the [user data spec](v1-userdata-spec.md#later-shell-acceptance) requires.

### Content generation

A content update swaps the database. The live state carries the generation. When it changes, the holder re-runs the restore rules on its current time, focus and bookmark against the new corpus. If the opened event's ID survives, the reader shows the new version and a short "content updated" notice, keeping the scroll position. If it is gone, the reader shows "no longer available". During the short `Loading` of a swap, screens keep the last good content.

## Startup

Startup has two inputs: the content state from `ContentRepository.observeContentState()`, and the map state from `PackageStorage.observeInstalled(MAP)`, `readActiveMapMetadata()` and `MapPackageBinding`. Packages activate independently, so each combination can occur under every D1 option.

| Content | Map | Shown |
| --- | --- | --- |
| Not installed | Any | The first-launch flow: download both, then start (D1). Before Phase 5, an interim "no content installed" screen that says how to install a package in development builds |
| Loading | Any | The loading state |
| Ready | Ready | The shell, after restore |
| Ready | Not installed or broken | The shell. Reading and the index work; the map area shows the map's download or repair state |
| Error | Any | The recovery state for that failure (below) |

Then, in order:

1. `MainActivity` keeps its edge-to-edge, RTL set-up and shows the shell.
2. With content ready, restore once: supported time, then saved focus at that time, then the bookmark ([user data spec](v1-userdata-spec.md#later-shell-acceptance)). With nothing restorable, use the startup view (D7). If the bookmark resolves, show the Resume sheet. A story never starts on its own.
3. Call `PackageStorage.cleanupOrphanedFiles()` once, off the main thread.
4. Create the update platform, so it reconciles pending downloads ([update spec](v1-update-spec.md)).
5. On each `ON_START` of `ProcessLifecycleOwner`, after content is ready, call `UpdateRepository.checkIfDue()`.

### Failures

| Case | Shown | User can |
| --- | --- | --- |
| `PackageFailure.AppUpdateRequired` | "This content needs a newer version of the app" | Open the store |
| `KeyRingNotConfigured` | A build-defect message. CI guards prevent it in release | — |
| `InsufficientStorage` | "Not enough space", with the size needed when known | Retry after freeing space |
| `InvalidPackage`, `IoFailure`, a quarantined archive | "Content needs repair" | Retry (`ContentRepository.retry()`), or download again when an offer exists |
| User data `IoFailure` | The shell works with an empty session. A notice says the last place could not be loaded | Retry |
| User data `UnreadableData` or `UnsupportedFormat` | Same, and the file is kept untouched ([user data spec](v1-userdata-spec.md#failure-cases)) | Continue without the old session |
| A map update while the map is on screen | The map reloads onto the new folder, re-adds its layers and label images, and keeps the camera | — |
| Storage full during an update | `Offline / Not enough space`. Installed packages stay usable | Free space, retry |
| An event with an unknown date, or empty timeline bounds | Unknown-date events stay in the index and their parent with no marker. Empty bounds show the index only, with a notice | — |

## Panels and navigation

- **Phones (compact width, under 600 dp):** a non-modal sheet anchored to the bottom. The map above it stays usable, because the map can be panned and zoomed during any step ([requirements](../requirements.md#follow-along-behaviour-kept-general-on-purpose)). The full reader covers the map; the map stays alive underneath.
- **Tablets and wide windows (600 dp and over):** one pane on the start edge, which is the right in RTL, over the map. Not the two-pane list-detail layout.
- Both are custom Navigation 3 scenes. The cited recipes are starting points only.
- **Phone landscape and tablet portrait** have no boards. Proposal: the width rule decides, so a wide phone in landscape gets the pane and a narrow tablet in portrait gets the sheet. The owner may want boards first.
- **Route keys** (`@Serializable`, in `:core:navigation`): `IndexKey`, `EventKey(eventId)`, `SituationKey(eventId, situationId)`, `PlaceKey(placeId)`, `SourceKey(textId)`, `YearKey(year)`, `SettingsKey`, `UpdatesKey`, `SourcesAndEditionsKey`, `PrivacyKey`, `TextSettingsKey`. ViewModels receive keys through Hilt assisted injection.
- The back stack is saved with the keys, so it survives a sheet-to-pane switch, rotation and process death. Predictive back closes the top panel and then the shell.
- **Configuration changes:** the activity handles size and orientation changes itself, so the map is not recreated on rotation or resize. Process death restores from saved state as in the action table. Orientation is never locked ([ADR 0003](../adr/0003-v1-architecture-and-modules.md#platform-and-identity)).
- **TalkBack:** the map is hidden from TalkBack while the full reader covers it. Every marker and place is reachable without the map (below).

## Map content

`:core:map` stays the only module that touches MapLibre, and it may depend only on `:core:model` ([ADR 0003](../adr/0003-v1-architecture-and-modules.md#dependency-rules)). A new build rule enforces that.

**Scene input.** `:core:map` gets a `MapScene` type built only from `:core:model` types and plain values: markers, labels, routes, areas, highlights and dimming. `:feature:explore` converts a `ResolvedMapSnapshot` into a `MapScene`. The new signature adds `scene: MapScene`, `onTap: (MapTargetRef) -> Unit` and the camera command stream. A scene change updates GeoJSON sources and layer properties. It never reloads the style. Typefaces and colours come in as plain values, as `MapColours` does today.

| Layer | Drawn from | Board |
| --- | --- | --- |
| Event markers | Visible events in the snapshot. Numbered by `order` within an opened journey. No marker for an unknown place | `Map / Home` |
| Place markers and names | Places and their names at the selected time; shown by `prominence` and zoom | `Spec / Map labels`, `Map / Place · …` |
| Area names and tints | Each area's state at the selected time, drawn as a soft tint, never a crisp border ([ADR 0002](../adr/0002-proposed-stack.md)) | `Map / Overview zoom · realms` |
| Routes | Documented routes only. Accuracy shown from the route's `accuracyNote` through the certainty note; a dashed style is used for every route line, since the model has no approximate flag | `Map / Hijrah · event opened` |
| Highlight and dim | Highlight from the step or opened event | `Map / Hijrah · follow-along step 2 of 4` |
| Time changes | Names, landmarks and markers fade between states | `Spec / Time transitions` |

**Arabic labels** are drawn by Android's text engine and given to the map as images ([ADR 0002](../adr/0002-proposed-stack.md)). Collisions use MapLibre's symbol placement, ordered by `prominence`. MapLibre keeps the style images, and `SeerahMap` already forwards low-memory signals. An app-side label cache is added only if Phase 2 measures memory above the target.

**Taps** return the marker's `MapTargetRef`. Every marker and place is also reachable without the map: events through the index, and places through the event that names them and a places list in the index.

**Camera framing.** A shot size becomes a camera that fits the target's bounds inside the visible map area, after the sheet, pane and bars, with padding by shot size, and clamped to the `map.json` limits. Padding values are named constants. Closing a panel leaves the camera where it is.

**Outside the map.** An event or place with `PlaceLocation.OffMap` gets no marker. The reader shows a card with the `OffMapLocation` note. There is no board for it yet.

### Story moves

Every move in the [director's toolkit](exploration-and-story.md#the-directors-toolkit) is drawn in Phase 4. With reduced motion turned on, animated moves become cuts.

| Move | Drawn as |
| --- | --- |
| Frame, transition (cut, fly, pan) | Camera command. Transition chosen by distance unless the step sets one |
| Follow, draw route | The route line grows station by station with station numbers; the camera follows |
| Set time, time-lapse | Time change with the fades above. Time-lapse steps one year at a time |
| Highlight, focus, reveal | Highlight and dim properties; reveal shows an `in-context` item |
| Show movement | An arrow between places, on the documented route when there is one |
| Show area | The area tint |
| Title card, text, linking sentence | Panel content. Linking sentences are styled as editorial |
| Certainty note | Added automatically from the facts |
| Step, explore here | The follow-along controls |

Phase 4 is not done until every move draws. A step is never dropped silently.

## Changes to existing modules

| Module | Change | Why |
| --- | --- | --- |
| `:core:content` | `ContentState.Ready` and `ContentLookupResult.Found` carry the generation | One generation for restore and reading |
| `:core:content` | `observeStoriesForEvent(eventId)` | `startForEvent` needs full stories; the corpus holds only `StorySummary` |
| `:core:content` | Public `retry()` for a failed state | The recovery screen needs it |
| `:core:domain` | A "return to story" helper: time and target of the current step | Not an engine function today |
| `:core:update` | An `Installing` transfer state; the bytes needed on a storage failure | `Offline / Update verifying` and `Not enough space` need them |
| `:core:userdata` | A separate display settings file (text size), versioned like the session | The session reader rejects unknown fields |
| `:core:userdata` | A progress file, if D3 keeps progress | Same |
| Build logic | `:core:map` may depend only on `:core:model`; the D8 replacement for `enforceMapOnlyInBenchmark` | ADR 0003 rules |

## Phases

Each phase ends with its tests, a documentation review, a device check per D6 and a commit on the working branch. The owner decides when to push or open a pull request. A later phase starts after the earlier one is merged.

### Phase 1: foundations

- `:core:designsystem`: the owner exports the Penpot tokens to `android/core/designsystem/tokens/penpot-tokens.json`. A Python script, `tools/design/generate_tokens.py`, turns the colour, typography, spacing and radius tokens into Kotlin at build time. Output stays in `build/` and is never committed. If the export is not usable, the fallback is a hand-kept Kotlin file checked against Penpot ([ADR 0004](../adr/0004-build-and-quality-tooling.md)). Fonts: the files the tokens name, with source, version, hash, `REUSE.toml` entry and notices. Light theme only, unless Penpot has a dark set.
- `:core:designsystem` components from `Components / Core` and `Components / Icons`.
- `:core:testing`, and the `:app` wiring: dependencies on content, user data and updates, `UpdateConfig`, the startup states with the interim screen, the backup rules written explicitly.
- The D9 local preview build loads the host-compiled content folder from private app storage. The interim startup screen offers reload and shows import status. The app and content library select their own preview sources, and CI checks the packaged APKs. See the [writer workflow](../../android/README.md#running-the-content-preview).
- Build: the Navigation 3, Material 3 adaptive, Hilt ViewModel, Roborazzi, Turbine, Kover and lifecycle-process artifacts, each pinned with its licence after checking the latest stable releases; feature, test and Roborazzi convention plugins; `verifyRoborazzi` in CI.
- Checks: screenshot tests of every component (phone and tablet, portrait and landscape, RTL, font scales 1.0 and 2.0); unit tests of the startup table; the key guard and the new release guard pass on the release APK.

### Phase 2: the map and time

- The D15 live-state module, the `:core:map` scene input and layers, framing, taps, and the `:core:map` dependency rule.
- `:core:navigation` keys and `:core:ui` pieces as they are first used: dates (below), certainty notes, citations, the Arabic-Indic digit formatter.
- `:feature:explore`: top bar, time bar and year summary, year picker and year page, empty year with previous and next event (`TimelineAxis`), layer toggle and map options, place sheets, event card, verse and place, certainty states.
- `:benchmarks`: startup and map Macrobenchmarks and Baseline Profiles ([ADR 0003](../adr/0003-v1-architecture-and-modules.md#module-layout), [ADR 0004](../adr/0004-build-and-quality-tooling.md)).
- Checks: a unit test for each snapshot-to-scene mapping; screenshot tests of the screens with a map slot that shows a fixed image, because `SeerahMap` cannot run under Robolectric; release measurements on the Oppo A55, Galaxy A54 and MatePad 11.5, each against its ADR 0002 targets, with real signed content after the key ceremony (D10). The tablet's widest half-screen width is measured here for the [map pipeline](v1-map-pipeline-spec.md).

| `:core:ui` date format | Example (synthetic) |
| --- | --- |
| Year, Hijri | `N هـ` |
| Year, pre-Hijra with a sourced prophethood year | `N ق.هـ · السنة M من البعثة` |
| Month or day | The year format with the Hijri month name, and the day when sourced |
| Approximate | The format with an "approximate" note from `CertaintyNoteResolver` |
| Disputed | The format with the dispute note |

Every `CertaintyNote` type (`EndOfYearView`, `DatePrecisionYearOnly`, `DateApproximate`, `DateUnknown`, `DateDisputeNote`, `GeneralPlaceSpotUnknown`, `ExactSpotUnknownNoMarker`, `OffMapLocation`, `UndocumentedRouteStationsOnly`, `EstimatedDistanceKm`, `RouteAccuracyNote`) gets one Arabic string and a test.

### Phase 3: index and reader

- `:feature:index`: phases and events, the resume card, the places list, and the progress marks as D3 defines them, stored in a progress file on the device.
- `:feature:event`: the event and its situations, original text first, excerpt and full narration, explanation on request, narration and verse source sheets, editorial text styled apart, loading and failure states, text settings, the off-map card, and copy and share (D4): the copied or shared text always carries its source.
- Checks: screenshot tests including `Reading / Text size 200% · test`; a TalkBack pass over the index, the places list and the reader.

### Phase 4: follow-along

- Story controls on the map and in the reader, the step counter, every story move, pause, return, exit, and the Resume sheet.
- Checks: a unit test for each row of the action table; a device test that closes the app mid-story, reopens it in airplane mode, and sees the Resume sheet at the same step.

### Phase 5: settings, updates and first launch

- `:feature:settings`: content on device, the update flow (available, downloading, installing, done, paused, not enough space), sources and editions, the open-source and map notices (map credits from `map.json`, fonts, MapLibre, Natural Earth; [ADR 0009](../adr/0009-map-data-pipeline.md)), and the privacy text that says the update host sees the address and time of each check ([ADR 0008](../adr/0008-update-hosting-and-index.md)).
- The update spec's shell integration: build-time index URL and channel; the `.test` application ID suffix and its own CI artifact; the HTTPS configuration in the merged manifest; the no-backup path confirmed; a check that Play builds read only `stable`; the APK guards on the integrated build; the WorkManager initializer's start-up cost measured.
- The notification request on the first download tap (D12), and first launch: download both, then start (D1). The first-launch download uses `checkNow()` and `startDownload()`, because `checkIfDue()` skips under Data Saver.
- Dependencies: the key ceremony (held before Phase 2, D10) and a `test` channel with a published index.
- Checks: the update flow against the `test` channel on all three devices, including the WorkManager path on the Oppo A55 (Android 13), the MatePad network restrictions, and Cancel in the notification during an install; a cold restart in airplane mode after an update.

### Files in scope

| Phase | Paths |
| --- | --- |
| 1 | `android/settings.gradle.kts`, `android/gradle/libs.versions.toml`, `android/build-logic/convention/**`, `android/core/designsystem/**`, `android/core/testing/**`, `android/app/build.gradle.kts`, `android/app/src/main/**` (manifest, `MainActivity`, `SeerahApp`, backup and data-transfer rules), `android/app/src/preview/**`, `android/app/src/signed/**`, `android/app/src/testPreview/**`, `android/core/content/src/preview/**` and its shared Room read-side code, `android/core/content/src/testPreview/**`, `tools/design/generate_tokens.py`, `tools/android/push_preview_content.py`, `tools/android/check_no_content_preview.py`, `.github/workflows/android.yml`, `REUSE.toml`, `THIRD_PARTY_NOTICES.md` |
| 2 | The D15 module, `android/core/map/src/main/**`, `android/core/navigation/**`, `android/core/ui/**`, `android/feature/explore/**`, `android/benchmarks/**`, `android/core/content/src/main/kotlin/app/seerah/content/ContentRepository.kt` and its implementation, `android/core/domain/src/main/**`, `android/build-logic/convention/src/main/kotlin/app/seerah/buildlogic/DependencyRules.kt` |
| 3 | `android/feature/index/**`, `android/feature/event/**`, `android/core/userdata/src/main/**` |
| 4 | `android/feature/explore/**`, `android/feature/event/**`, the D15 module |
| 5 | `android/feature/settings/**`, `android/core/update/src/main/**`, `android/app/src/main/AndroidManifest.xml`, `android/app/build.gradle.kts`, `.github/workflows/android.yml` |

Each phase adds its tests under the module's `src/test` and `src/androidTest`, and updates the documents listed at the end.

### Requirements traced to phases

| Acceptance check ([requirements](../requirements.md#acceptance-checks-derived-from-the-prd)) | Phase |
| --- | --- |
| Opening an event sets time and place to documented precision, with text, source and explanation | 2, 3 |
| Large events show situations inside the event, with excerpt and full narration | 3 |
| No alternative narrations, audio, search or accounts | All |
| Changing the year changes markers, names, borders and landmarks | 2 |
| No coordinate for an unknown place, no invented route | 2 |
| Works offline after download, including a cold restart in airplane mode | 4, 5 |
| Place, time and progress restored; visiting another event keeps the follow-along point | 3, 4 |
| A content update arrives by user choice without an app release | 5 |
| Feedback and analytics | Follow-up milestone (D5) |

### Devices

All three test devices are available (D6). Each phase checks on the Oppo A55 (low-end, Android 13), the Galaxy A54 (mid-range, Android 16) and the Huawei MatePad 11.5 (tablet), against [ADR 0002](../adr/0002-proposed-stack.md)'s target for each. Tablet portrait and phone landscape are checked on the real devices.

## Alternatives considered

| Choice | Chosen | Alternatives |
| --- | --- | --- |
| Map content input | A `MapScene` value updated through GeoJSON sources | MapLibre types in features (breaks ADR 0003); style rebuild per change (reloads the map); `maplibre-compose` (beta, ADR 0003) |
| Live state | One app-scoped holder (D15) | State in each ViewModel (two features disagree); state only in DataStore (a disk write per scrub, and a failed read ends the stream) |
| Panels | Custom non-modal sheet and start-edge pane | Modal bottom sheet (blocks the map); Material list-detail (two panes, no map behind) |
| Rotation | Activity handles size changes | Recreate and restore the map (reload cost on every rotation) |
| Label images | MapLibre's image store, cache only if measured | An app cache from the start (memory with no measured need) |
| Development content | ADR 0007's unsigned preview (D9) | A signed test key (needs guards and an ADR note) |
| First launch | Download both, then start (D1) | Start while the map downloads; Play Asset Delivery; content inside the APK |
| Phasing | Five phases by user-visible area | One large change (hard to review); one phase per module (no screen works until the end) |

## Risks

| Risk | Handling |
| --- | --- |
| Label images use too much memory against the 200 MB target | Measured in Phase 2; a cache and fewer labels per zoom if needed |
| Performance on the low-end phone misses its target | Measured on the Oppo A55 in Phase 2, with Baseline Profiles in place |
| The code drifts from Penpot | Each phase cites boards; screenshot tests catch later drift |
| Penpot's token export is not strict DTCG | The script handles the observed format; the hand-kept fallback is ready |
| A test key reaches a shipped build | D9 avoids test keys; the guards run on every release APK |
| Example content from Penpot leaks into code | The rule for using Penpot, and synthetic fixtures only |

## Out of this milestone

Search, accounts and sync, audio, the desktop layout, and the rest of [out of v1](../requirements.md#out-of-v1). Feedback and analytics (D5). The board states in D14.

## Documentation to update as phases land

`android/README.md` (modules and build types), the README of each new module and of `:core:map`, `docs/README.md`, `docs/roadmap.md` (this milestone and the D5 follow-up), `docs/open-decisions.md` (D1–D15 once decided), `CHANGELOG.md`, `.github/workflows/android.yml`, `REUSE.toml`, `THIRD_PARTY_NOTICES.md`, the notes in ADR 0003, 0004 and 0007, [`v1-userdata-spec.md`](v1-userdata-spec.md), the update spec's shell integration status, and the former D4 items in [`v1-content-pipeline-and-domain-spec.md`](v1-content-pipeline-and-domain-spec.md) and [`v1-android-package-and-map-spec.md`](v1-android-package-and-map-spec.md).

## References

- [Requirements](../requirements.md), ADRs [0002](../adr/0002-proposed-stack.md), [0003](../adr/0003-v1-architecture-and-modules.md), [0004](../adr/0004-build-and-quality-tooling.md), [0005](../adr/0005-content-model-exploration-and-story.md), [0006](../adr/0006-open-source-code-and-closed-content.md), [0008](../adr/0008-update-hosting-and-index.md), [0009](../adr/0009-map-data-pipeline.md)
- [Exploration and story](exploration-and-story.md), [user data spec](v1-userdata-spec.md), [update spec](v1-update-spec.md), [content pipeline and domain spec](v1-content-pipeline-and-domain-spec.md), [Android package and map spec](v1-android-package-and-map-spec.md)
- [EGM review of revision 1](egm-review-v1-app-shell/consolidated_review_report.md)
- [Navigation 3 bottom sheet recipe](https://developer.android.com/guide/navigation/navigation-3/recipes/bottomsheet), [Material list-detail recipe](https://developer.android.com/guide/navigation/navigation-3/recipes/material-listdetail), [window size classes](https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes), [handling configuration changes in Compose](https://developer.android.com/develop/ui/compose/state-saving), [Play Asset Delivery](https://developer.android.com/guide/playcore/asset-delivery)
