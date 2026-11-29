<!--
SPDX-FileCopyrightText: 2026 Mohamed Farag
SPDX-License-Identifier: Apache-2.0
-->

# v1 app shell and feature integration

**Status** — Draft, 2026-11-29. Not reviewed. Decisions D1–D6 wait for the owner. The owner set the scope on 2026-11-29: the full v1 shell in one specification, built in phases, with the first-launch delivery kept open as a decision.

## Goal

Turn the finished core modules into the app the owner approved in Penpot. The user opens the app and sees one long-lived map of the Arabian Peninsula. They move through time, open events and places, read the original texts with their sources, follow the story step by step when they choose, and manage content updates. Everything works offline once the packages are installed.

This milestone builds the screens, the map layers that draw content, and the wiring between modules. It adds no content and no facts. The real content comes from the private `seerah-content` repository through signed packages.

## What exists and what this milestone adds

| Area | Exists on `main` | This milestone adds |
| --- | --- | --- |
| Map | `:core:map` draws the terrain only: style, relief, camera limits and the `SeerahMap` composable ([module README](../../android/core/map/README.md)) | Content layers: event markers, place markers, Arabic labels as images, routes, areas and realms, highlight and dim, time transitions, and framing by shot size |
| Rules | `:core:domain`: `TimelineAxis`, `TimeStateResolver`, `CertaintyNoteResolver`, `FollowAlongEngine`, `MapSnapshotBuilder` and `ResolvedMapSnapshot` | Nothing new. Screens pass `:core:model` data into these engines |
| Content | `:core:content`: verification, atomic storage, the Room database and `ContentRepository` (`observeContentState`, `observeEventDetail`, `observeStory`) | Production wiring in `:app`. A debug-only way to install a local test package |
| User data | `:core:userdata`: the explore session (time, focus, bookmark) | Text settings and, if D3 keeps it, reading progress |
| Updates | `:core:update`: check, offer, download, resume, cancel ([update spec](v1-update-spec.md)) | Its "Shell integration" phase: build-time index URL and channel, manifest wiring, foreground check, the settings screens |
| App | `:app` shows a placeholder screen. The `benchmark` build type holds the map trial | The shell: one activity, the map, Navigation 3 panels, startup and restore |
| Modules | — | `:core:designsystem`, `:core:ui`, `:core:navigation`, `:core:testing`, `:feature:explore`, `:feature:index`, `:feature:event`, `:feature:settings`, as [ADR 0003](../adr/0003-v1-architecture-and-modules.md) lists them |

The architecture is already decided in ADR 0003 and is not reopened here: one map created once, content in panels over it (bottom sheet on phones, side pane on tablets), Navigation 3, Hilt, ViewModels with `StateFlow`, and the module dependency rules.

## The approved design

The Penpot file **Design** holds the approved screens (owner approval 2026-11-22). Each phase builds the boards listed for it below and reads their exact text, sizes and states from Penpot at that time. Board names are quoted as they appear in Penpot. Every screen exists in a **Mobile** (430 × 932) and a **Tablet** (1194 × 834) version.

| Penpot page | Boards (states) | Built in |
| --- | --- | --- |
| Components & tokens | Components / Core, Components / Icons, Spec / Map labels, Spec / Interaction states, Spec / Accessibility, Spec / Time transitions | Phase 1, Phase 2 |
| Map | Home; Overview zoom · realms; timeline pulled up (year summary); events layer hidden; Empty year; Hijrah and Badr examples (event opened, explore stations, situations, introductions shown); Map options; Verse · Quran and place; Place sheets; Situation · place unknown; only general place known; Change order unknown; No more detail at this zoom; Birth · time range; Start of prophethood | Phase 2 |
| Index & phases | Index / Phases | Phase 3 |
| Reading | Situation; Text settings; Text size 200%; Loading; Follow-along steps; excerpt and full narration; explanation open; Narration and Verse source sheets | Phase 3, Phase 4 |
| Year & follow-along | Year picker; Year page; Resume sheet; Return to story after exploring | Phase 2, Phase 4 |
| Offline & updates | Content on device; Update downloading, verifying, done, paused; Not enough space | Phase 5 |
| Onboarding & download | Welcome; Download content; Downloading option A (wait) and option B (start while downloading); No connection on first download | Phase 5, after D1 |
| Feedback & settings | Settings; Sources and editions; Privacy and analytics; Feedback states | Settings in Phase 5. Feedback and analytics wait for D5 |
| Later (after v1) | Search | Not built (search is out of v1) |
| Desktop Web | Map, reading and keyboard boards | Not built. v1 is Android only |

The designs use placeholder text ("نص للمعاينة") and example events. The app shows only what the installed package contains, so these examples are layouts, not content.

## Decisions for the owner

| ID | Question | Options | Proposal |
| --- | --- | --- | --- |
| D1 | **First launch.** How do the first content and map packages reach the phone? ([open decision](../open-decisions.md)) | (a) Download at setup, and the user waits until both are installed (Penpot option A). (b) Download at setup, and the user starts with content while the map finishes (Penpot option B). (c) Bundle both in the release with install-time Play Asset Delivery. | Owner's call; the spec builds the shell so any option fits. The comparison is below. |
| D2 | **Timeline range.** The Penpot time bar runs from the birth to the death, and the index shows phases before Taif. v1 content covers Taif to Badr. | (a) The time bar spans whatever range the content package declares, and v1 content declares only its own range. (b) The content package declares the whole life, so years outside v1 show "no events added for this year yet". | (a) or (b) is a content decision. In both, the app reads the range from the package and hard-codes nothing, as ADR 0003 requires. |
| D3 | **Reading progress.** The index shows "قرأت ٤٥٪" and complete, in-progress and skipped marks. The requirements ask that progress be restored, but do not say what counts as read. | (a) An event is read when the user has opened all its situations. (b) An event is read when it is opened. (c) No percentage in v1. Restore only the last place and the follow-along point. | Needs the owner's definition before Phase 3 stores anything. |
| D4 | **Copy and share in the reader.** The reading screens show copy and share buttons. The requirements do not mention them. | (a) Both: copy places the text and its source on the clipboard, and share opens Android's share sheet with the same. (b) Copy only. (c) Neither in v1. | Owner's call. If kept, the shared text always carries its source. |
| D5 | **Feedback and analytics.** Penpot has their screens. The requirements include both, but the [open decisions](../open-decisions.md) say the tool, the data and the delivery are decided before any data collection is turned on. | (a) Leave both out of this milestone and add them when decided. (b) Build the screens now, with nothing sent. | (a): nothing is collected or sent until those decisions are made. |
| D6 | **Device checks.** The Oppo A55 and the MatePad 11.5 are unavailable. | (a) Check phones on the Galaxy A54 and tablets on an emulator, and say so in each phase. (b) Wait for the devices. | (a), with the real-device checks added when the devices return. |

### D1 comparison

| | (a) Download, wait | (b) Download, start early | (c) Bundle in the app |
| --- | --- | --- | --- |
| First open with no network | "No connection on first download" screen | Same | Works at once |
| App download size | Small | Small | Large (the map package may be a few hundred MB) |
| Space on the phone | One copy | One copy | Two copies of the map: the delivered asset and the installed package ([ADR 0009](../adr/0009-map-data-pipeline.md)) |
| Extra work | First-run screens; reuses `:core:update` | Same, plus every screen must cope with content present and map missing | Play Asset Delivery set-up and a first-run install from the asset |
| Data Saver | The download is user-started, so the automatic-check rule must not block it ([ADR 0008](../adr/0008-update-hosting-and-index.md)) | Same | Not affected |

## How the shell works

### Startup

1. `MainActivity` sets edge-to-edge and the Arabic, right-to-left layout, and shows the shell.
2. The shell reads `ContentRepository.observeContentState()`.
   - `NotInstalled`: show the first-launch flow chosen in D1.
   - `Loading`: show the map's empty frame and the loading state.
   - `Error`: show the recovery state. The user can retry, and on a missing or broken package, download again.
   - `Ready`: continue.
3. With content ready, the shell restores the session once, following the [user data spec](v1-userdata-spec.md#later-shell-acceptance): restore the supported time, check the focus at that time, and resolve the bookmark. If the bookmark resolves, show the **Resume sheet**. The follow-along never starts on its own.
4. On each move to the foreground, call `UpdateRepository.checkIfDue()`. It applies the daily interval and Data Saver rules itself.

### Screen layout

```mermaid
flowchart TB
  subgraph Shell["App shell (:app)"]
    Map["Map — created once (:feature:explore on :core:map)"]
    Bar["Time bar and top bar (:feature:explore)"]
    Panels["Navigation 3 display — phone: bottom sheet · tablet: side pane"]
  end
  Panels --> Index[":feature:index — phases and events"]
  Panels --> Event[":feature:event — event, situations, texts, sources"]
  Panels --> Settings[":feature:settings — content, updates, sources, about"]
  Session[("Explore session (:core:userdata)")]
  Index -- "open event" --> Session
  Event -- "show on map · next step" --> Session
  Bar -- "change time" --> Session
  Session --> Snapshot["MapSnapshotBuilder (:core:domain)"]
  Snapshot --> Map
```

- The map never leaves the screen. Panels open over it, and closing a panel returns to the same camera.
- Screens change the map only by writing the explore session. `:feature:explore` turns the session and the content into a `ResolvedMapSnapshot` and hands it to the map.
- Route keys live in `:core:navigation`. Features never depend on each other.
- The full-screen reading view (Penpot "Reading / Situation") is a panel destination that covers the map on phones. The map stays alive underneath, so returning keeps its state.

### One time, one focus, one follow-along

| User action | Session change | Follow-along |
| --- | --- | --- |
| Pick a year or month on the time bar or year picker | Time | If a story is playing, it pauses and keeps its step. The map shows "Exploring another year · story paused". |
| Open an event from the map or index | Time and focus together, at the event's documented precision | Pauses; the bookmark stays. This is exploration. |
| Tap Follow the story (تابع القصة) | Bookmark set to the event's first step | Starts, by the user's choice only |
| Next or Previous step | Bookmark | Moves one step |
| Return to story | Time and focus from the current step | Resumes |
| Close the app and reopen | — | Restored as suspended. The Resume sheet offers to continue. |

These rules come from the [requirements](../requirements.md#follow-along-behaviour-kept-general-on-purpose) and are already implemented in `FollowAlongEngine`. The shell only calls them.

## Map content layers

`:core:map` stays the only module that touches MapLibre. Its public interface gains one input: a plain description of what to draw, built from a `ResolvedMapSnapshot`. Screens never see MapLibre types.

| Layer | Drawn from | Penpot reference |
| --- | --- | --- |
| Event markers | Visible events in the snapshot; numbered when ordered; no marker for an unknown place | Map / Home; Change order unknown |
| Place markers and names | Places and their names at the selected time; appearance by prominence and zoom | Spec / Map labels; Place sheets |
| Area and realm names | Areas and realms at the selected time | Overview zoom · realms |
| Routes | Documented routes only, dashed where the route is approximate, with its label | Hijrah · event opened |
| Highlight and dim | Focus and story emphasis | Follow-along step 2 of 4 |
| Time changes | Names, landmarks and markers fade between states | Spec / Time transitions |

**Arabic labels** are drawn by Android's text engine and given to the map as images, as ADR 0002 requires. MapLibre's own glyphs are not used for Arabic. Label images are cached by text, style and size and released on low memory, because many labels cost memory.

**Framing** turns a shot size (`wide`, `medium`, `close`) into a camera that fits the current window, phone or tablet, portrait or landscape. Numbers live in named constants or design tokens, never in screens.

**Taps**: the map reports a tapped marker by its stable ID. Every marker can also be reached through the index, with TalkBack labels, because markers cannot be fully accessible.

## Phases

Each phase ends with its own pull request, its tests, a documentation review and a device check. A later phase starts only after the earlier one merges.

### Phase 1: foundations

- `:core:designsystem`: export the Penpot tokens as JSON into the repository and generate Kotlin from them by script ([ADR 0004](../adr/0004-build-and-quality-tooling.md)). Build the components on "Components / Core" and the icons. Fonts as the tokens name them.
- `:core:ui`: shared pieces that know app models: Arabic dates with both labels where sourced (`٣ ق.هـ · السنة ١٠ من البعثة`), source citations, certainty notes, our own Arabic-Indic digit formatter.
- `:core:navigation` (route keys) and `:core:testing` (fakes, rules, the Roborazzi set-up).
- `:app`: Hilt wiring of content, user data and updates. The Navigation 3 display with the phone bottom-sheet scene and the tablet side-pane scene. Startup states. Backup rules confirmed.
- Debug builds only: install a local test package signed with a test key, so screens can be built before real content and before the production key ceremony. Release builds keep the fail-closed key ring and never contain test keys or fixtures; the existing APK guards check this.
- Checks: screenshot tests of every component (phone and tablet, portrait and landscape, RTL, large font). Unit tests of the startup states.

### Phase 2: the map and time

- `:core:map` content layers, label images, framing and tap reporting, as above.
- `:feature:explore`: the top bar, the time bar with its year summary, the year picker and year page, the empty year, the layer toggle and map options, place sheets, the event card, verse and place, the certainty states ("place unknown", "only general place known", "no more detail at this zoom").
- Checks: snapshot-to-layer unit tests. Screenshot tests of the screens with a fake map. On the Galaxy A54 in release: the [ADR 0002 targets](../adr/0002-proposed-stack.md#performance-targets) for opening time, frame rate and memory with labels and markers on screen.

### Phase 3: index and reader

- `:feature:index`: phases and events, the resume card, and progress if D3 keeps it.
- `:feature:event`: the event, its situations, original text first, excerpt and full narration, explanation on request, source sheets for narrations and verses, editorial text visibly distinct, loading and failure states, and text settings (stored in `:core:userdata`). Copy and share per D4.
- Checks: screenshot tests including text size 200%. TalkBack check of the index as the accessible route to every marker.

### Phase 4: follow-along

- Story controls on the map and in the reader, the step counter, pause when exploring, Return to story, and the Resume sheet on launch.
- Checks: unit tests of every row in the action table above. A device test that closes the app in the middle of a story, reopens it in airplane mode, and sees the Resume sheet with the same step.

### Phase 5: settings, updates and first launch

- `:feature:settings`: content on device, the update flow (available, downloading, verifying, done, paused, not enough space), sources and editions, about and open-source notices.
- The update spec's "Shell integration" phase: build-time index URL and channel (owner test builds read `test` with the `.test` application ID suffix; Play builds read `stable` only), the HTTPS configuration in the merged manifest, and the foreground check.
- First launch as decided in D1.
- Checks: the update UI against the test channel on the Galaxy A54, including the notification's Cancel during an install. A cold restart in airplane mode after an update.

## Failure cases

| Case | Required behaviour |
| --- | --- |
| No content installed | First-launch flow (D1). Nothing else opens. |
| Content becomes ready while a screen is open | Screens update from their flows. The map rebuilds its layers without recreating the map. |
| A content update replaces the database while reading | The reader shows the new version of the same event if its ID survives, and a clear "no longer available" state if not. |
| The saved focus or bookmark no longer exists | Follow the user data spec: restore what still resolves, and offer no resume for a missing story. |
| The map package is missing but content is present | Only possible under D1 (b). Screens without the map still work, and the map area shows the download state. |
| Storage full during an update | The "Not enough space" screen, with the size needed. The installed packages stay usable. |

## Out of this milestone

Search, accounts and sync, audio, the desktop web layout, and anything the [requirements](../requirements.md#out-of-v1) list as out of v1. Feedback and analytics per D5. Baseline Profiles and `:benchmarks` come with Phase 2's performance work only if the targets are missed without them.

## Documentation to update as phases land

`android/README.md` and each new module's README, `docs/README.md`, `docs/roadmap.md`, `docs/open-decisions.md` (D1–D5 once decided), `CHANGELOG.md`, and the update spec's shell integration status.

## References

- [Requirements](../requirements.md), [ADR 0002](../adr/0002-proposed-stack.md), [ADR 0003](../adr/0003-v1-architecture-and-modules.md), [ADR 0004](../adr/0004-build-and-quality-tooling.md), [ADR 0005](../adr/0005-content-model-exploration-and-story.md), [ADR 0008](../adr/0008-update-hosting-and-index.md), [ADR 0009](../adr/0009-map-data-pipeline.md)
- [Exploration and story](exploration-and-story.md), [user data spec](v1-userdata-spec.md), [update spec](v1-update-spec.md), [content pipeline and domain spec](v1-content-pipeline-and-domain-spec.md)
- [Navigation 3 bottom sheet recipe](https://developer.android.com/guide/navigation/navigation-3/recipes/bottomsheet) and [Material list-detail recipe](https://developer.android.com/guide/navigation/navigation-3/recipes/material-listdetail)
- [Play Asset Delivery](https://developer.android.com/guide/playcore/asset-delivery)
