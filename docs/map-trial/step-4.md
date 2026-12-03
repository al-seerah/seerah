<!--
SPDX-FileCopyrightText: 2026 Mohamed Farag
SPDX-License-Identifier: Apache-2.0
-->

# Map Trial Step 4: Full Arabian Peninsula (`trial/full`)

Step 4 builds the full Arabian Peninsula extent (`trial/full`, `12–32° N, 34–60° E` camera bounds with `1.0°` margin -> `11.0–33.0° N, 33.0–61.0° E` data extent) for both **`value`** (`option-c` primary) and **`painted`** (`--mode pyramid`, fallback) variants, measures workstation resource consumption, tests full-extent rendering and performance on the Galaxy A54 (`SM-A546E`), audits modern coastal/urban/volcanic features for Decision 13 item 9, and records best-practice recommendations across items 1, 6, 8, 9, 10 and 11 of [docs/design/map-trial-build.md](../design/map-trial-build.md).

> [!NOTE]
> As recorded in [step-1.md](step-1.md) and [step-2.md](step-2.md), all three target devices — Galaxy A54 (`SM-A546E`), Huawei MatePad 11.5 (`BTK-W09`), and Oppo A55 (`CPH2325`) — were measured by 2026-12-03. Map-trial device measurements are complete; formal `map/coverage.yaml` zoom/encoding locks remain an owner decision during map preparation.

## Build Provenance and Parameters

- **Tool commit (`seerah`):** `cb5803689d595f031e7700278ddb25c097c5eaea` (built from a clean detached worktree matching Steps 2–3)
- **Data commit (`seerah-content`):** `15a4d7c46d5f797de65a606f99af4188d134d6ac` (`full-value-9c482d9e`) and `a7a6e62a4a458101f861d152a7d671f076f3a41d` (`full-painted-5b3d064d`); `git diff` confirmed `full.yaml`, `full.lock`, `edits.yaml`, `peninsula.geojson`, and `camera-path.json` were identical across both commits.
- **Container image:** `ghcr.io/mohdfarag/seerah-map:5498b0a66ee99ccb` (`sha256:91de3a5133dfce734608223a425cbef9ec9389cbbf8e819dcfe64a2237a69230`)
- **Container limits:** `8,192 MiB` memory cap, `4` workers (`2,048 MiB`/worker budget, `gdal_cachemax_mib: 256`), `--network none` during `build`, runs executed sequentially (`value` then `painted`).
- **Grid & edits:** `1,435` blocks (`block_zoom: 9`), `122,524` expected / `123,668` addressed tiles (`z0–z12`), `0.25°` fade, `webp_quality: 80`, all `5` synthetic test edits applied (`skipped: []`).

## Full-Extent Workstation Measurements (Items 1 and 6)

| Metric & Gate | `full-value-9c482d9e` (Primary `option-c`) | `full-painted-5b3d064d` (Fallback `pyramid`) | Gate / Limit | Status |
| --- | --- | --- | --- | --- |
| **`relief.pmtiles` (`z0–z12`)** | **`1,465,644,155 B`** (`1,397.75 MiB`, **`1.365 GiB`**, `68.25%` of `2 GiB`, `650.25 MiB` headroom) | **`605,108,616 B`** (`577.08 MiB`, **`0.564 GiB`**, `28.18%` of `2 GiB`, `1,470.92 MiB` headroom) | `<= 2 GiB` (`2,147,483,648 B`) | **PASS** |
| **Estimated `relief.pmtiles` (`z0–z11`)** | `~565,582,453 B` (`~539.38 MiB`, `38.59%` of `z0–z12` payload) | `~250,447,501 B` (`~238.85 MiB`, `41.39%` of `z0–z12` payload) | `<= 2 GiB` | **PASS** |
| **`base.pmtiles`** | `4,624,743 B` (`4.41 MiB`) | `4,624,743 B` (`4.41 MiB`) | — | — |
| **Inside vs outside outline (`z0–z12` payload)** | `845,813,578 B` inside (`56.72%`) / `645,265,191 B` outside (`43.28%`, sum `1,491,078,769 B`) | `323,053,904 B` inside (`52.38%`) / `293,672,538 B` outside (`47.62%`, sum `616,726,442 B`) | Item 1 (`1.0°` margin) | Recorded |
| **Summed tiles (`z0–z10` / `z11` / `z12`)** | `204,559,408` / `370,838,095` / `915,681,266 B` | `92,518,558` / `162,737,428` / `361,470,456 B` | — | — |
| **Unique PMTiles contents (`pmtiles show`)** | `87,942` / `123,668` addressed (`90,362` entries) | `70,497` / `123,668` addressed (`76,447` entries) | — | — |
| **Wall time (`base` / `block` / `tile` / `pack`)** | `792.69 / 725.74 / 715.90 / 7.73 s` (**`2,242.05 s` = `37.37 min`**, `5.19%`) | `785.80 / 757.92 / 1,857.52 / 3.72 s` (**`3,404.95 s` = `56.75 min`**, `7.88%`) | `<= 12 h` (`43,200 s`) | **PASS** |
| **Temp disk (`work_area_bytes_after_tiling`)** | **`2,853,373,244 B`** (`2.853 GB`, `2.657 GiB`, `2.38%`) | **`1,324,431,114 B`** (`1.324 GB`, `1.233 GiB`, `1.10%`) | `<= 120 GB` | **PASS** |
| **Peak cgroup memory (`oom_kills`)** | `4,936,359,936 B` (`4,707.7 MiB`, `57.47%` of cap, `0` kills) | `6,049,153,024 B` (`5,768.9 MiB`, `70.42%` of cap, `0` kills) | `8,192 MiB` cap, `0` OOM | **PASS** |
| **Host `journalctl -k --since "3 hours ago"`** | Exited `0` (`1,443` lines), `0` OOM / killed-process hits | Exited `0` (`1,443` lines), `0` OOM / killed-process hits | `0` host OOMs | **PASS** |

- **Step 3 extrapolation accuracy:** Step 3 projected `full-value` at `38.0–38.1 min` (`2,282–2,285 s`), `2.57 GB` temp disk, and `1,372–1,374 MB` (`1.28 GiB`) archive size; actual was `37.37 min`, `2.85 GB`, and `1,465.6 MB` (`1.365 GiB`, `+6.7%` due to rugged southern highlands). Step 3 projected `full-painted` at `54.2–54.3 min`, `0.94 GB` temp disk, and `431 MB`; actual was `56.75 min`, `1.32 GB`, and `605.1 MB` (`0.564 GiB`).

## Galaxy A54 Measurements (`SM-A546E`, Item 11)

Tested with `benchmark` `0.1.0` (`Android 16`, `120 Hz` Adaptive, `low_power=0`, cold launch `am start -S` per view, portrait, `3` automated `camera-path.json` runs). Both **clean (no screen recording)** and **earlier screen-recorded** runs are shown:

| View | Cold open | Clean PSS *(recorded PSS notes)* | Run 1 (cold) | Run 2 | Run 3 | Clean typical / lowest *(recorded)* |
| --- | --- | --- | --- | --- | --- | --- |
| **`full-value` `option-c`** (`1.365 GiB`) | **`480 ms`** *(rec. `641 ms`)* | **`208 MB`** *(rec.: `274 MB` copied; `167 → 194 → 254 MB` floor, `285 MB` R3 peak, `301 MB` free pan)* | `120.7 / 117.2` | `120.0 / 113.2` | `120.0 / 118.1` | **`120.0 / 113.2 fps`** *(rec. `105.6 / 80.6`, `52.6` pan)* |
| **`full-painted` `zoom12`** (`0.564 GiB`) | **`413 ms`** *(rec. `519 ms`)* | **`226 MB`** *(rec.: `171 MB` copied; `149–171 MB` GC floor, `249–254 MB` pre-GC spike)* | `120.0 / 118.6` | `119.8 / 114.1` | `120.0 / 115.4` | **`120.0 / 114.1 fps`** *(rec. `112.8 / 90.1`, `65.6` pan)* |
| **`full-painted` `zoom11`** (`~0.23 GiB` est.) | **`368 ms`** | **`213 MB`** *(rec.: `235 MB`; `131–183 MB` GC floor, `230–257 MB` pre-GC spikes)* | `120.0 / 109.9` | `119.5 / 107.9` | `120.0 / 115.8` | **`120.0 / 107.9 fps`** *(rec. `116.7 / 86.0`)* |

Key mechanical findings:

- **Frame rate & open time pass cleanly on clean runs:** Samsung Screen Recorder added `~3–14 fps` load (`105.6–116.7 fps` recorded vs locked **`120.0 fps`** typical and `107.9–114.1 fps` lowest without recording, passing `<= 1.5 s` open, `120 fps` typical, and `>= 45 fps` lowest on A54).
- **PSS around `208–226 MB` right after `Run path`:** On this 8 GB RAM device, clean post-run PSS sits just above `200 MB` (`+8 to +26 MB`) across all three full-extent views because ART allows `~70–90 MB` pre-GC allocation swings before reclaiming (`131–183 MB` post-GC floor on `painted`; recorded extended free pan climbed to `301 MB` on `value`). In the v1 app (`:core:map`), forwarding `ComponentCallbacks2.onTrimMemory` to `mapView.reduceMemoryUse()` and tuning tile-cache bounds should be applied and checked directly on the 4 GB Oppo A55.

## Huawei MatePad 11.5 Measurements (`BTK-W09`, Item 11)

Tested on 2026-12-03 with `benchmark` built from `main` (`d7f1b8f`, including `#52` `onTrimMemory` forwarding and disabled remote tile prefetching) on Huawei `BTK-W09` (`Android 12` / API `31`, ~`7.5 GiB` RAM [`MemTotal: 7855056 kB`], `1440 × 2200 px` at `300 dpi` = `768 dp` portrait / `1173.3 dp` landscape, `low_power=0`, battery `12%–15%`, active panel mode `modeId 2` [`60.000004 Hz`] during animated runs on the `120 Hz`-capable panel). Clean runs (no screen recording), cold launch `am start -S` per view, `3` automated `camera-path.json` runs:

| View | Cold open | Overlay PSS (`dumpsys meminfo`) | Run 1 (cold) | Run 2 | Run 3 | All runs typical / lowest |
| --- | --- | --- | --- | --- | --- | --- |
| **`full-value` `option-c`** (landscape, `1.365 GiB`) | **`296 ms`** | **`219 MB`** (`192.6 MB`) | `60.0 / 59.5` | `60.0 / 59.4` | `59.9 / 59.4` | **`60.0 / 59.4 fps`** |
| **`full-painted` `zoom12`** (landscape, `0.564 GiB`) | **`310 ms`** | **`216 MB`** (`204.5 MB`) | `60.1 / 59.6` | `60.1 / 59.8` | `60.0 / 58.9` | **`60.1 / 58.9 fps`** |
| **`full-painted` `zoom11`** (landscape, `~0.23 GiB` est.) | **`290 ms`** | **`197 MB`** (`188.5 MB`) | `60.1 / 59.4` | `59.9 / 58.5` | `59.9 / 59.6` | **`59.9 / 58.5 fps`** |
| **`full-value` `option-c`** (portrait, `1.365 GiB`) | **`304 ms`** | **`190 MB`** (`170.3 MB`) | `60.1 / 59.6` | `60.0 / 59.8` | `60.0 / 59.5` | **`60.0 / 59.5 fps`** |

Key mechanical findings:

- **Cold open and frame rate pass ADR 0002 tablet targets:** Cold open (`290–310 ms`, target `<= 1.5 s`) and animated frame rate (`59.9–60.1 fps` typical, `58.5–59.5 fps` lowest at active `60 Hz`, target screen rate typical / `>= 45 fps` lowest at `60 Hz`) pass with wide headroom.
- **Memory (PSS):** Overlay PSS reads `190–219 MB` (`170.3–204.5 MB` in `dumpsys meminfo`), matching the Galaxy A54 pre-GC behaviour. Portrait `option-c` stays under `200 MB` (`190 MB` overlay / `170.3 MB` `dumpsys`), while landscape `option-c` (`219 MB` overlay / `192.6 MB` `dumpsys`) and `zoom12` (`216 MB` / `204.5 MB`) sit near the `200 MB` line on ~`7.5 GiB` RAM before GC.
- **Visual rendering:** Style C relief, coastlines, and feathered extent joins read cleanly in both landscape and portrait on the 11.5" screen.
- **Huawei Android 12 operational note:** `adb shell chmod -R a+rX /sdcard/Android/data/app.seerah.benchmark/files/trial` is required after pushing files because `/storage/emulated/0/Android/data` is a direct `f2fs` mount where `shell`-created folders default to `2770 shell:ext_data_rw`.

## Oppo A55 Measurements (`CPH2325`, Items 3 and 11)

Tested on 2026-12-03 with `benchmark` built from `main` (`d7f1b8f`, including `#52` `onTrimMemory` forwarding and disabled remote tile prefetching) on Oppo A55 (`CPH2325`, Android 13 / API 33, `4 GB` RAM [`MemTotal: 3879792 kB`], `720 × 1600 px` at `320 dpi` = `360 dp` portrait / `800 dp` landscape, fixed `60.0 Hz` panel, `low_power=0`). Clean runs (no screen recording), portrait orientation, cold launch `am start -S` per view, `3` automated `camera-path.json` runs (variants pushed one at a time due to ~`2.5 GiB` free storage and removed after testing):

| View | Cold open | Overlay PSS (`dumpsys meminfo`) | Run 1 (cold) | Run 2 | Run 3 | All runs typical / lowest |
| --- | --- | --- | --- | --- | --- | --- |
| **`full-value` `option-c`** (`1.365 GiB`) | **`1310 ms`** | **`149 MB`** (`142.9 MB`) | `59.5 / 48.5` | `59.9 / 53.9` | `59.5 / 55.9` | **`59.5 / 48.5 fps`** |
| **`full-painted` `zoom12`** (`0.564 GiB`) | **`1238 ms`** | **`153 MB`** (`151.8 MB`) | `59.9 / 58.5` | `59.9 / 59.5` | `59.8 / 59.2` | **`59.9 / 58.5 fps`** |
| **`full-painted` `zoom11`** (`~0.23 GiB` est.) | **`845 ms`** | **`156 MB`** (`155.6 MB`) | `59.9 / 58.6` | `59.9 / 58.0` | `59.8 / 59.5` | **`59.9 / 58.0 fps`** |

Key mechanical findings:

- **All ADR 0002 low-end targets pass on all three views:** Cold open (`845–1310 ms`, target `<= 4 s`), typical frame rate (`59.5–59.9 fps`, target `>= 55 fps`), lowest frame rate (`48.5–58.5 fps`, well above the `20 fps` 30-frame floor), and memory PSS (`149–156 MB` overlay / `142.9–155.6 MB` `dumpsys meminfo`, target `<= 200 MB` with `44–57 MB` headroom).
- **Deciding Item 3 (`option-c` on 4 GB RAM):** `full-value` `option-c` measured `149 MB` overlay (`142.9 MB` `dumpsys`: `73.6 MB` Native Heap, `47.3 MB` Graphics, `5.6 MB` Dalvik) — slightly less than `full-painted` (`153–156 MB`) — and held `59.5 fps` typical (`53.9–55.9 fps` lowest on runs 2–3), confirming `option-c` zoom 12 works cleanly on the low-end reference device without needing dual-file option (b).
- **Visual rendering:** Style C terrain, coastlines, and feathered extent joins read cleanly on the `720 × 1600` screen.
- **ColorOS operational note:** Streamed `adb install` was killed on ColorOS (exit `137`); `adb install -r --no-streaming` installed cleanly.

## Best-Practice Option Comparisons and Step 4 Decisions

### Decision 1 — Regional Zoom (11 vs 12) and Primary Encoding (Item 1 & Item 3)

| Option | Full archive | Build time | Clean A54 (`open / PSS / fps`) | Visual quality | Trade-off |
| --- | --- | --- | --- | --- | --- |
| **A. `value` (`option-c`) z12 (Recommended primary)** | `1,397.8 MiB` (`1.365 GiB`) | `37.4 min` | `480 ms / 208 MB / 120.0 (113.2) fps` | Sharp ridges & crisp GPU contour bands at close zoom (`z 13–14`) without dual-file option (b) | Largest download (`~1.40 GiB`), well inside GitHub Releases `2 GiB` cap (`650 MiB` headroom); passed 4 GB Oppo A55 check (`1310 ms` / `149 MB` overlay [`142.9 MB` `dumpsys`] / `59.5 (48.5) fps`) with `#52` `reduceMemoryUse()` |
| **B. `painted` z12 (`zoom12`, fallback)** | `577.1 MiB` (`0.564 GiB`) | `56.8 min` | `413 ms / 226 MB (149–171 post-GC) / 120.0 (114.1) fps` | Clean Hijaz/Yemen shading to z12 with early fade (`11.5–13.5`) | ~2.4× smaller download (`~577 MiB`, aligns well with Android offline UX guidelines around `~500 MiB`); fades to paper past z12–13.5 |
| **C. `value` (`option-c`) z11 (Future compression lever)** | `~539.4 MiB` est. | Faster (`z12` skipped) | Not yet built/tested in `benchmark` | Retains crisp GPU stepped contour edges, though contours come from `z11` (61 m) grid | Halves archive size (`~539 MiB`) while keeping `option-c` close-up sharpness if `~1.4 GiB` download proves too large |
| **D. `painted` z11 (`zoom11`, not chosen)** | `~238.9 MiB` est. | ~same build + skip `z12` | `368 ms / 213 MB / 120.0 (107.9) fps` | Visibly softer ridges on Yemen/Hijaz than `zoom12` | Sacrifices regional terrain crispness despite `zoom12` already sitting at `28%` of `2 GiB` |

- **Decision (Item 1):** Prefer **zoom 12** over softer zoom 11. Keep **`value` (`option-c`) at zoom 12 (`1.365 GiB`)** as the primary v1 path and **`painted` at zoom 12 (`577 MiB`, early fade `11.5–13.5`)** as the fallback. The 4 GB Oppo A55 check with `#52` `onTrimMemory -> reduceMemoryUse()` has now passed for both (`149 MB` / `142.9 MB` `dumpsys` on `option-c`, `153 MB` / `151.8 MB` `dumpsys` on `zoom12`). When locking `map/coverage.yaml` during map preparation, note that `43.28%` (`645.3 MB`) of `full-value`'s summed tile bytes currently sit *outside* the peninsula outline in the `1.0°` margin + borders (`47.62%` / `293.7 MB` in `full-painted`), offering large future size reduction if tightening margins or evaluating `value` z11 (`~539 MiB`) is ever desired for mobile-data UX (`<= 500–600 MiB` initial download).

### Decision 2 — Style C Terrain Readability (Item 8)

- **Options compared:** Keep current Style C settings (`blur_px: 7.0`, `band_blur_px: 1.5`, `exaggeration: 7.36`, `contrast: 1.6`, `bands: 3`, latitude-calibrated to ~23° N) vs re-tuning blur/contrast or adding separate lava/valley overlays.
- **Decision (Item 8):** **Approve current Style C settings** across the full Arabian Peninsula (`Red Sea`, `Hijaz/Asir`, `Yemen`, `Oman/Hajar`, `Sinai/Jordan Rift`), visually confirmed across all three target devices (Galaxy A54, Huawei MatePad 11.5, and Oppo A55).

### Decision 3 — Modern Features Cleanup Audit (Item 9)

Audited directly against rendered `z12` tiles of `full-painted-5b3d064d/relief.pmtiles` and `z11` vector land tiles of `base.pmtiles` using [ADR 0009](../adr/0009-map-data-pipeline.md) Decision 2 ("Cleanup" smooths/removes unmistakable modern artifacts; the 1256 CE lava flow is left unedited unless clearly distracting in Style C):

- **Options compared:** (A) Zero cleanup edits (modern Jeddah ports and Gulf artificial palm islands remain visible); (B) blanket urban smoothing + broad coastline simplification; (C) **targeted coastline-only cleanup (`remove land` / harbor infilling)** driven by verified visibility.
- **Empirical inspection results (zoom-12 relief + zoom-11 base tiles):**
  - **Clean in Style C relief — zero DEM cleanup needed:**
    - *Makkah (Haram / Abraj Al Bait Clock Tower):* Absorbed by Style C `7 px` (~`267 m`) Gaussian smoothing + `3`-band quantization; natural Makkah hills dominate cleanly.
    - *Central Madinah (Al-Masjid an-Nabawi):* Flat urban plain with no tower artifacts; Jabal Uhud reads naturally to the north.
    - *1256 CE / 654 AH Harrat Rahat lava flow (SE of Madinah):* Indistinguishable inside the wider lava-field relief at Style C resolution — left unedited per ADR 0009 Decision 2.
    - *Badr and Taif:* Clean natural dune/escarpment terrain.
  - **Visible in `base.pmtiles` WBM coastline — targeted cleanup list (`remove land` / coastline smoothing edits):**
    - *Priority 1 (Hijaz Red Sea corridor near v1 events):* Jeddah Islamic Port breakwaters and North Jeddah / Obhur marinas & piers; King Abdullah Economic City dredged port lagoon/channels; Yanbu industrial port jetties/piers.
    - *Priority 2 (Unmistakable modern Gulf mega-reclamation visible across the peninsula):* Dubai/UAE (Palm Jumeirah, Palm Jebel Ali, The World, Jebel Ali port basin); Bahrain (Durrat Al Bahrain crescent islands, northern reclaimed islands, east-coast jetties); Doha/Qatar (The Pearl-Qatar, Lusail artificial islands, Hamad International Airport reclaimed peninsula).
    - *(Note: the Suez Canal lies west of the `33.0° E` trial data extent.)*
- **Decision (Item 9):** Adopt **Option C — targeted WBM coastline cleanup only** (Priority 1 Hijaz ports first, Priority 2 Gulf artificial islands second, zero DEM building/lava cleanup needed), plus a quick spot-check on any additional named coastal/event sites finalized during v1 content preparation.

### Decision 4 — Water Body Mask Coast vs Natural Earth & Extent Joins (Item 10)

- **Options compared:** Keep current WBM-inside / Natural-Earth-outside hybrid vs substituting Natural Earth inside the peninsula at wide zooms (`z 4–6`) vs replacing GLO-30 WBM with an older global shoreline dataset.
- **Decision (Item 10):** **Approve the current hybrid as-is.** Recorded Galaxy A54 runs confirm crisp coastlines across Red Sea, Bab el-Mandeb, Farasan Islands, Sinai/Aqaba, Arabian Sea, and Persian Gulf, with seamless `0.25°` feathered extent borders (no rectangular seam). Swapping Natural Earth inside at `z 4–6` would introduce zoom-level coastline snapping and decouple land boundaries from DEM hillshade, while GLO-30 WBM keeps relief and coastline locked to one dataset per ADR 0009 Decision 6. The Dead Sea remains beige basin terrain (no ocean tint), matching ADR 0009's `WBM class == 1` (ocean-only) rule.
