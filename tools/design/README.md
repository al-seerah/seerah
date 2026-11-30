# Design token generator

`generate_tokens.py` converts the approved [Penpot export](../../android/core/designsystem/tokens/penpot-tokens.json) to Compose Kotlin. It uses the Python standard library. The [Android library](../../android/core/designsystem/README.md) runs it with Gradle.

The active sets in each mode are ordered from highest to lowest priority. The generator resolves aliases within each mode and reports missing references, cycles and mismatched Day and Night roles as errors. It converts dimensions to dp, CSS colors to Compose colors and typography sizes to sp. Each line height is the Penpot multiplier times the font size.

To inspect the generated file or run the tests, use these commands at the repository root.

```sh
python3 tools/design/generate_tokens.py \
  android/core/designsystem/tokens/penpot-tokens.json /tmp/SeerahTokens.kt
python3 -m unittest discover -s tools/design/tests
```
