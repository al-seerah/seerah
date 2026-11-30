# Seerah design system

`:core:designsystem` provides the Day and Night theme, icons and reusable Compose components. The tokens come from the approved Penpot export and the [app shell specification](../../../docs/design/v1-app-shell-spec.md#phase-1-foundations).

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

## Icons

Use `SeerahIcon(icon, contentDescription, modifier, tint)` with a `SeerahIcons` entry. The default tint is `iconPrimary`. Pass a null description for decorative icons or a localized description when the icon conveys information. Each entry points to one `res/drawable/ic_<name>.xml` from **Components / Icons**. The vectors already have their RTL orientation.

| Penpot icon | Kotlin entry | Drawable |
| --- | --- | --- |
| `book` | `Book` | `ic_book` |
| `search` | `Search` | `ic_search` |
| `layers` | `Layers` | `ic_layers` |
| `place` | `Place` | `ic_place` |
| `route` | `Route` | `ic_route` |
| `compass` | `Compass` | `ic_compass` |
| `back` | `Back` | `ic_back` |
| `next` | `Next` | `ic_next` |
| `close` | `Close` | `ic_close` |
| `battle` | `Battle` | `ic_battle` |
| `download` | `Download` | `ic_download` |
| `settings` | `Settings` | `ic_settings` |
| `copy` | `Copy` | `ic_copy` |
| `share` | `Share` | `ic_share` |
| `down` | `Down` | `ic_down` |
| `chevron-up` | `ChevronUp` | `ic_chevron_up` |
| `chevron-forward` | `ChevronForward` | `ic_chevron_forward` |
| `minus` | `Minus` | `ic_minus` |
| `check` | `Check` | `ic_check` |
| `moon` | `Moon` | `ic_moon` |
| `sun` | `Sun` | `ic_sun` |
| `refresh` | `Refresh` | `ic_refresh` |
| `info` | `Info` | `ic_info` |
| `device` | `Device` | `ic_device` |
| `text-size` | `TextSize` | `ic_text_size` |
| `station` | `Station` | `ic_station` |
| `map-pin-uncertain` | `MapPinUncertain` | `ic_map_pin_uncertain` |
| `landmark` | `Landmark` | `ic_landmark` |
| `story` | `Story` | `ic_story` |

## Components

All entries are from Penpot **Components / Core** and take an optional `modifier`. Callers supply localized strings, accessibility labels and callbacks. Put the components inside `SeerahTheme`.

| Kotlin API | Penpot component | Parameters other than `modifier` |
| --- | --- | --- |
| `SeerahIconButton` | `button / icon` | `icon`, `contentDescription`, `onClick`, `enabled` |
| `SeerahToolbarButton` | Bare targets within the top bars and sheet header | `icon`, `contentDescription`, `onClick`, `enabled` |
| `SeerahPrimaryButton` | `button / primary`, `button / primary disabled` | `label`, `onClick`, `enabled`, optional `icon` |
| `SeerahSecondaryButton` | `button / secondary` | `label`, `onClick`, `enabled`, optional `icon` |
| `SeerahTextButton` | `button / text` | `label`, `onClick`, `enabled`, optional `icon` |
| `SeerahScreenTopBar` | `top bar / screen` | `title`, `backDescription`, `onBack`, optional `actions` slot |
| `SeerahReaderTopBar` | `top bar / reader` | `title`, `backDescription`, `onBack`, optional `actions` slot in the board's left-to-right order |
| `SeerahSheetHeader` | `sheet / header` | `title`, `closeDescription`, `onClose` |
| `SeerahListRow` | `list / row`, `list / row simple`, `list / row icon` | `title`, `onClick`, optional `subtitle`, optional `leadingIcon`, `enabled` |
| `SeerahOptionRow` | `list / row option`, `list / row selected` | `title`, `selected`, `onClick`, optional `subtitle`, `enabled` |
| `SeerahToggleRow` | `list / row toggle` | `title`, `checked`, `onCheckedChange`, `enabled` |
| `SeerahExpandableSection` | `section / expandable closed`, `section / expandable open` | `title`, `expanded`, `expansionDescription`, `onExpandedChange`, `enabled`, `content` slot |
| `SeerahReaderSource` | `reader / source` | `label`, `source`, optional `reference` |
| `SeerahFullNarrationLink` | `reader / full narration link` | `label`, `onClick`, `enabled` |
| `SeerahReaderStepBar` | `reader / step bar` | `counter`, `previousLabel`, `nextLabel`, `onPrevious`, `onNext`, `previousEnabled`, `nextEnabled` |
| `SeerahExcerptBadge` | `badge / excerpt` | `label` |
| `SeerahUncertainPlaceBadge` | `badge / uncertain place` | `label` |
| `SeerahInfoBanner` | `banner / info` | `message` |
| `SeerahLayerHiddenBanner` | `banner / layer hidden` | `message`, `actionLabel`, `onAction`, `actionEnabled` |
| `SeerahSwitch` | `switch / on`, `switch / off` | `checked`, `contentDescription`, `onCheckedChange`, `enabled` |
| `SeerahMultilineField` | `field / multiline` empty and filled | Caller-owned `state` (`TextFieldState`), `placeholder`, `contentDescription`, `enabled` |
| `SeerahProgressBar` | `progress / bar` | `progress` from 0 to 1, optional `contentDescription` |
| `SeerahTextSizeControl` | `segmented` text size | `sample`, four `optionDescriptions`, `selectedIndex`, `onSelect`, `enabled` |
| `SeerahScrim` | `overlay / scrim` | Use `modifier` to size and place the overlay |
| `SeerahScrollFade` | `overlay / scroll fade` | Use `modifier` to place the bottom fade |
| `SeerahEventCompactCard` | `card / event compact` | `title`, `metadata`, `icon`, `onClick`, `enabled` |
| `SeerahSituationCard` | `card / situation` | `title`, `metadata`, `body`, `readLabel`, `onRead`, optional `uncertainPlaceLabel`, `readEnabled` |
| `SeerahReaderLoadingSkeleton` | `loading / reader skeleton` | `contentDescription` |
| `SeerahStoryProgressButton` | `button / story progress` | `progress` from 0 to 1, `contentDescription`, `onClick`, `enabled` |
| `SeerahIndexWithStoryProgressButton` | `button / index with story progress` | `progress` from 0 to 1, `contentDescription`, `onClick`, `enabled` |

`CoreMetrics` contains measurements specified directly on the boards, such as the reader skeleton bar dimensions. The narration link and text-size options have a 48 dp minimum touch target. Text-bearing rows and cards can grow for larger type. The raised surfaces use Compose drop shadows to match Penpot's blur and offset. [Compose shadows](https://developer.android.com/develop/ui/compose/graphics/draw/shadows).

## Build and screenshots

Gradle generates Kotlin under `build/generated/designTokens/` using [the token generator](../../../tools/design/README.md). To regenerate, run `./gradlew :core:designsystem:generateSeerahTokens` from `android/`. To update the design, use the owner-approved Penpot export at [tokens/penpot-tokens.json](tokens/penpot-tokens.json). The generated Kotlin stays in the build directory.

The Roborazzi baselines live in `src/test/snapshots/debug/`. The labelled theme specimens and component galleries run in RTL for Day and Night at font scales 1.0 and 2.0. The galleries cover a 430 × 932 dp phone. The theme specimens, bars, banners and cards also run on a 1194 × 834 dp tablet. The fixtures use neutral Arabic sample text and test pressed, focused, selected, disabled and expanded states. Captures use Robolectric SDK 36 because SDK 37 can return a blank frame with the pinned tools. [Roborazzi issue #912](https://github.com/takahirom/roborazzi/issues/912).

Run these commands from `android/`.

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
