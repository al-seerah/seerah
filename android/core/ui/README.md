# :core:ui

Model-aware Arabic UI helpers built on [`:core:model`](../model/README.md),
[`:core:domain`](../domain/README.md), and
[`:core:designsystem`](../designsystem/README.md).

## Contents

- `ArabicDigits` (`ArabicDigits.kt`): formats integers, longs, strings, and estimated
  distances using Arabic-Indic numerals (`٠١٢٣٤٥٦٧٨٩`).
- `HijriDateFormatter` (`HijriDateFormatter.kt`): formats `TimelinePoint` and
  `HistoricalDate` values (Hijri years, pre-Hijra years with optional sourced Prophethood
  years, Hijri month names, days, and end-of-year labels) at their documented precision.
- `CertaintyNoteFormatter` (`CertaintyNoteFormatter.kt`): maps every `CertaintyNote`
  subtype resolved by `:core:domain` to its Arabic disclosure string and renders
  certainty notes with `:core:designsystem` banners and text styles.
- `SourceCitationFormatter` (`SourceCitationFormatter.kt`): formats `SourceCitation` and
  `SourceWork` metadata for display and copy/share attribution.

## Verification

- `./gradlew :core:ui:testDebugUnitTest --console=plain`
