"""Tests for the Penpot token generator."""

import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / "tools/design"))
import generate_tokens  # noqa: E402

EXPORT = ROOT / "android/core/designsystem/tokens/penpot-tokens.json"


class GenerateTokensTest(unittest.TestCase):
    def setUp(self):
        self.export = json.loads(EXPORT.read_text(encoding="utf-8"))

    def test_generates_all_exported_values(self):
        source = generate_tokens.generate(self.export)
        for name in self.export["sets"]["athar/day"]:
            prefix, *parts = name.split(".")
            prop = parts[0] + "".join(part[0].upper() + part[1:] for part in parts[1:])
            if prefix == "opacity":
                prop = "opacity" + prop[0].upper() + prop[1:]
            self.assertEqual(source.count(f"        {prop} = "), 2, name)
        self.assertIn("val s4: Dp = 16.dp", source)
        self.assertIn("val full: Dp = 999.dp", source)
        self.assertIn("val focus: Dp = 2.dp", source)
        self.assertIn("val touch: Dp = 48.dp", source)
        self.assertEqual(source.count(": TextStyle = TextStyle("), 13)
        self.assertIn("val quranVerse: TextStyle", source)
        self.assertIn("lineHeight = 31.2.sp,", source)
        self.assertIn("lineHeight = 56.sp,", source)
        self.assertIn("letterSpacing = 0.sp,", source)

    def test_resolves_transitive_references_and_mode_overrides(self):
        base = self.export["sets"]["athar/base"]
        base["color.mapExample"] = {"$type": "color", "$value": "{color.surface.page}"}
        self.export["sets"]["athar/day"]["color.map.route"]["$value"] = "{color.mapExample}"
        self.export["sets"]["athar/night"]["color.map.route"]["$value"] = "{color.mapExample}"
        source = generate_tokens.generate(self.export)
        self.assertIn("mapRoute = Color(0xFFFAF7F0)", source)
        self.assertIn("mapRoute = Color(0xFF14231D)", source)

    def test_reports_missing_reference_with_its_mode_and_source(self):
        self.export["sets"]["athar/night"]["color.map.route"]["$value"] = "{color.unknown}"
        with self.assertRaisesRegex(ValueError, r"Mode/Night.*color.map.route.*color.unknown"):
            generate_tokens.generate(self.export)

    def test_reports_reference_cycle(self):
        day = self.export["sets"]["athar/day"]
        day["color.map.route"]["$value"] = "{color.map.water}"
        day["color.map.water"]["$value"] = "{color.map.route}"
        with self.assertRaisesRegex(
            ValueError, r"Mode/Day.*color.map.route.*color.map.water.*color.map.route"
        ):
            generate_tokens.generate(self.export)

    def test_rejects_reference_to_another_type(self):
        self.export["sets"]["athar/day"]["color.map.route"]["$value"] = "{opacity.scrim}"
        with self.assertRaisesRegex(ValueError, "color.map.route.*opacity.scrim.*opacity"):
            generate_tokens.generate(self.export)

    def test_rejects_mismatched_mode_roles(self):
        del self.export["sets"]["athar/night"]["color.map.route"]
        with self.assertRaisesRegex(ValueError, r"color.map.route"):
            generate_tokens.generate(self.export)

    def test_emits_css_rgba_with_alpha_first_in_kotlin(self):
        self.export["sets"]["athar/day"]["color.map.route"]["$value"] = "#11223344"
        self.assertIn("mapRoute = Color(0x44112233)", generate_tokens.generate(self.export))

    def test_cli_matches_generation(self):
        with tempfile.TemporaryDirectory() as temporary:
            output = Path(temporary) / "nested" / "SeerahTokens.kt"
            subprocess.run([sys.executable, generate_tokens.__file__, EXPORT, output], check=True)
            self.assertEqual(
                output.read_text(encoding="utf-8"), generate_tokens.generate(self.export)
            )


if __name__ == "__main__":
    unittest.main()
