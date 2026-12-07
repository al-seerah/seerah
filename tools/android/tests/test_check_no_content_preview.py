"""Tests for the D9 APK guard, with synthetic manifests, ZIP entries and SDK tools."""

import contextlib
import io
import os
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import check_no_content_preview as guard  # noqa: E402

RELEASE_MANIFEST = (Path(__file__).parent / "fixtures/release_manifest.txt").read_text()
PREVIEW_MANIFEST = (
    RELEASE_MANIFEST.replace('package="app.seerah"', 'package="app.seerah.preview"')
    + "          E: meta-data (line=99)\n"
    + f'            A: android:name(0x01010003)="{guard.PREVIEW_META}"\n'
)
PREVIEW_DEX = guard.PREVIEW_LOADER + b"\0" + guard.PREVIEW_PATH
SIGNED_RESOURCES = "Package name=app.seerah id=7f\n    resource 0x7f010001 string/app_name\n"


def resource_dump(names):
    return SIGNED_RESOURCES + "".join(
        f"    resource 0x7f0100{index:02x} string/{name}\n"
        for index, name in enumerate(sorted(names), start=2)
    )


class PreviewGuardTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.apk = self.root / "app.apk"
        self.tools = self.root / "build-tools" / "37.0.0"
        self.tools.mkdir(parents=True)
        self.install_tool(
            "aapt2",
            'if [ "$2" = resources ]; then cat "${ANDROID_HOME}/resources.txt"; '
            'else cat "${ANDROID_HOME}/manifest.txt"; fi',
        )
        self.install_tool("dexdump", "exit 0")

    def install_tool(self, name, command):
        path = self.tools / name
        path.write_text(f"#!/bin/sh\n{command}\n")
        path.chmod(0o700)

    def run_guard(self, manifest=RELEASE_MANIFEST, *, positive=False, resources=None, config=None):
        (self.root / "manifest.txt").write_text(manifest)
        if resources is None:
            resources = resource_dump(guard.PREVIEW_RESOURCES) if positive else SIGNED_RESOURCES
        (self.root / "resources.txt").write_text(resources)
        options = ["--expect-preview"] if positive else []
        if config is not None:
            options += ["--r8-configuration", str(config)]
        out = io.StringIO()
        with (
            patch.dict(os.environ, {"ANDROID_HOME": str(self.root)}),
            contextlib.redirect_stdout(out),
        ):
            result = guard.main([*options, str(self.apk)])
        return result, out.getvalue()

    def make_apk(self, primary=b"ordinary bytecode", **entries):
        with zipfile.ZipFile(self.apk, "w") as archive:
            archive.writestr("classes.dex", primary)
            for name, data in entries.items():
                archive.writestr(name, data)

    def test_clean_apk_passes(self):
        self.make_apk()
        self.assertEqual(self.run_guard()[0], 0)

    def test_preview_apk_passes_only_in_positive_mode(self):
        self.make_apk(PREVIEW_DEX)
        self.assertEqual(self.run_guard(PREVIEW_MANIFEST, positive=True)[0], 0)
        self.assertEqual(self.run_guard(PREVIEW_MANIFEST)[0], 1)
        self.assertEqual(self.run_guard(positive=True)[0], 1)

    def test_rejects_independent_manifest_leaks(self):
        self.make_apk()
        manifests = {
            "suffix": RELEASE_MANIFEST.replace(
                'package="app.seerah"', 'package="app.seerah.preview"'
            ),
            guard.PREVIEW_META: RELEASE_MANIFEST + guard.PREVIEW_META,
            "preview component": RELEASE_MANIFEST.replace(
                "app.seerah.MainActivity", "app.seerah.preview.PreviewActivity"
            ),
        }
        for message, manifest in manifests.items():
            with self.subTest(message=message):
                code, out = self.run_guard(manifest)
                self.assertEqual(code, 1)
                self.assertIn(message, out)

    def test_rejects_namespace_or_inbox_path_in_secondary_dex(self):
        for marker in (guard.PREVIEW_LOADER, guard.PREVIEW_PACKAGES[0], guard.PREVIEW_PATH):
            with self.subTest(marker=marker):
                self.make_apk(**{"classes2.dex": marker})
                code, out = self.run_guard()
                self.assertEqual(code, 1)
                self.assertIn("classes2.dex", out)

    def test_positive_mode_rejects_update_work(self):
        self.make_apk(PREVIEW_DEX + guard.UPDATE_PACKAGE)
        self.assertEqual(self.run_guard(PREVIEW_MANIFEST, positive=True)[0], 1)
        self.make_apk(PREVIEW_DEX)
        self.assertEqual(
            self.run_guard(PREVIEW_MANIFEST + guard.UPDATE_INITIALIZER, positive=True)[0], 1
        )

    def test_positive_mode_rejects_internet_telemetry_and_hosts(self):
        self.make_apk(PREVIEW_DEX)
        code, out = self.run_guard(PREVIEW_MANIFEST + guard.INTERNET_PERMISSION, positive=True)
        self.assertEqual(code, 1)
        self.assertIn("android.permission.INTERNET", out)

        for marker in (
            guard.TELEMETRY_PACKAGE,
            guard.FEEDBACK_GATEWAY,
            *guard.PREVIEW_FORBIDDEN_HOSTS,
        ):
            with self.subTest(marker=marker):
                self.make_apk(PREVIEW_DEX, **{"classes2.dex": marker})
                code, out = self.run_guard(PREVIEW_MANIFEST, positive=True)
                self.assertEqual(code, 1)
                self.assertIn("classes2.dex", out)

    def test_rejects_preview_resource_without_manifest_or_dex_leaks(self):
        self.make_apk()
        code, output = self.run_guard(resources=resource_dump({"content_preview_future"}))
        self.assertEqual(code, 1)
        self.assertIn("resource table contains preview resource content_preview_future", output)
        self.assertEqual(
            self.run_guard(resources=SIGNED_RESOURCES + '      (default) "content_preview_hint"\n')[
                0
            ],
            0,
        )

    def test_preview_requires_every_expected_resource(self):
        self.make_apk(PREVIEW_DEX)
        resources = resource_dump(guard.PREVIEW_RESOURCES - {"content_preview_reload"})
        code, output = self.run_guard(PREVIEW_MANIFEST, positive=True, resources=resources)
        self.assertEqual(code, 1)
        self.assertIn("resource table lacks content_preview_reload", output)

    def test_fails_closed_on_resource_dump_failure(self):
        self.make_apk()
        self.assertIn("aapt2 printed no resource entries", self.run_guard(resources="")[1])
        self.install_tool(
            "aapt2",
            'if [ "$2" = resources ]; then exit 1; else cat "${ANDROID_HOME}/manifest.txt"; fi',
        )
        self.assertIn("aapt2 resource dump failed", self.run_guard()[1])

    def test_minified_apks_require_both_effective_keep_rules(self):
        outputs = self.root / "app/build/outputs"
        for variant in ("release", "benchmark"):
            with self.subTest(variant=variant):
                self.apk = outputs / f"apk/{variant}/app-{variant}.apk"
                self.apk.parent.mkdir(parents=True)
                self.make_apk()
                self.assertIn("cannot read R8 configuration", self.run_guard()[1])

                config = outputs / f"mapping/{variant}/configuration.txt"
                config.parent.mkdir(parents=True)
                first, second = guard.PREVIEW_KEEP_RULES
                config.write_text(f"{first}\n# {second}\n")
                code, output = self.run_guard()
                self.assertEqual(code, 1)
                self.assertIn("lacks preview-guard.pro rules", output)
                self.assertIn(second, output)

                config.write_text(f"{first}\n{second}\n")
                self.assertEqual(self.run_guard()[0], 0)

    def test_renamed_apk_accepts_explicit_r8_configuration(self):
        self.make_apk()
        config = self.root / "r8.txt"
        self.assertEqual(self.run_guard(config=config)[0], 1)
        config.write_text("\n".join(guard.PREVIEW_KEEP_RULES))
        self.assertEqual(self.run_guard(config=config)[0], 0)

    def test_fails_closed_on_missing_apk_primary_dex_or_manifest_details(self):
        self.assertEqual(self.run_guard()[0], 1)
        with zipfile.ZipFile(self.apk, "w") as archive:
            archive.writestr("classes2.dex", b"ordinary bytecode")
        self.assertEqual(self.run_guard()[0], 1)
        self.apk.write_text("not a zip")
        self.assertEqual(self.run_guard()[0], 1)
        self.make_apk()
        self.assertEqual(self.run_guard("  E: manifest (line=2)\n")[0], 1)

    def test_fails_closed_when_an_sdk_tool_is_missing_or_fails(self):
        self.make_apk()
        self.install_tool("dexdump", "exit 1")
        self.assertIn("dexdump failed", self.run_guard()[1])
        (self.tools / "dexdump").unlink()
        self.assertIn("dexdump not found", self.run_guard()[1])
        self.install_tool("dexdump", "exit 0")
        self.install_tool("aapt2", "exit 1")
        self.assertIn("aapt2 failed", self.run_guard()[1])
