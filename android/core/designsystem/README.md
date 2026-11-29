# Seerah design system

`:core:designsystem` provides the Day and Night theme for Compose. The tokens come from the approved Penpot export and the [app shell specification](../../../docs/design/v1-app-shell-spec.md#phase-1-foundations).

## Theme API

Wrap Compose content with `SeerahTheme { … }` from `app.seerah.designsystem`. It follows the system dark setting. Pass `isNight = true` or `isNight = false` to set the mode in tests or previews.

| API | Values |
| --- | --- |
| `SeerahTheme.colors` | Semantic colors and opacities for the current composition, such as `surfacePage`, `textPrimary`, `mapRoute` and `opacityScrim` |
| `SeerahTheme.typography` | `quranVerse`, `headline`, `subtitle`, `body`, `bodySmall`, `supporting`, `label`, `scaleAndTime`, `narration`, `appTitle`, `mapCityLabel`, `mapRegionLabel` and `mapWaterLabel` |
| `SeerahTheme.spacing` | Spacing in dp under names such as `s4`, which maps to Penpot's `space.4` (16 dp) |
| `SeerahTheme.radius` | Corner radii, including `sm` and `full` |
| `SeerahTheme.borderWidths` | `hairline` and `focus` widths |
| `SeerahTheme.sizes` | `touch` and `icon` sizes |

The theme also supplies a Material 3 color scheme, typography and shapes. Material 3 roles use the shared surface, text, action and border tokens so stock Material components take on the Seerah theme. Use the direct semantic tokens for roles specific to the app, such as map routes and markers. [Android Material 3 theming guide](https://developer.android.com/develop/ui/compose/designsystems/material3).

## Build and screenshots

Gradle generates Kotlin under `build/generated/designTokens/` using [the token generator](../../../tools/design/README.md). To regenerate, run `./gradlew :core:designsystem:generateSeerahTokens` from `android/`. To update the design, use the owner-approved Penpot export at [tokens/penpot-tokens.json](tokens/penpot-tokens.json). The generated Kotlin stays in the build directory.

The Roborazzi baselines live in `src/test/snapshots/debug/`. Both specimens run in RTL for Day and Night at font scales 1.0 and 2.0. The phone is 430 × 932 dp and the tablet is 1194 × 834 dp. The fixtures use abstract swatches and neutral Arabic text. Run these commands from `android/`.

```sh
./gradlew :core:designsystem:recordRoborazziDebug
./gradlew :core:designsystem:verifyRoborazziDebug
```

## Bundled fonts

All six TTFs are unmodified and covered by the [SIL Open Font License 1.1](../../../LICENSES/OFL-1.1.txt). The table gives the upstream release ZIP for each file and the SHA-256 of the extracted TTF.

| File | Upstream project | Release | Download | SHA-256 |
| --- | --- | --- | --- | --- |
| `ibm_plex_sans_arabic_regular.ttf` | IBM/plex | Arabic 1.1.0 | [IBM release ZIP][plex] | `8e0f1046c736bf939d4939ee3ae0116acf61cbcd6592deae7656761627080981` |
| `ibm_plex_sans_arabic_medium.ttf` | IBM/plex | Arabic 1.1.0 | [IBM release ZIP][plex] | `eef162792cf2a6ba5af7943af9f86843b1286ab67aaf615c18c07fd8e97a4a90` |
| `ibm_plex_sans_arabic_semibold.ttf` | IBM/plex | Arabic 1.1.0 | [IBM release ZIP][plex] | `1d4ab8b6ebadbb9d85f2ecdcb7cb0bb672420a8ff3388ab4f69d7b98056562aa` |
| `amiri_regular.ttf` | aliftype/amiri | 1.003 | [Amiri release ZIP][amiri] | `cd2550c0f4c05eb341bf97958211aaa39382bca96577ba3a67d4a3b4912c43c0` |
| `amiri_bold.ttf` | aliftype/amiri | 1.003 | [Amiri release ZIP][amiri] | `8cfed49b66de57e360ac61631d882dddfa23095d3ddb39fc2133eaf93892e79a` |
| `amiri_quran.ttf` | aliftype/amiri | 1.003 | [Amiri release ZIP][amiri] | `e2a47644762d16bdfb6d33e0d8db8c6ff30beae84150ef5a705316bbd829455c` |

[plex]: https://github.com/IBM/plex/releases/download/%40ibm%2Fplex-sans-arabic%401.1.0/ibm-plex-sans-arabic.zip
[amiri]: https://github.com/aliftype/amiri/releases/download/1.003/Amiri-1.003.zip
