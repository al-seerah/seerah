"""Tests for the Phase 5 release update-channel & HTTPS manifest APK guard."""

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

import check_release_channel as guard  # noqa: E402

BASE_MANIFEST = (Path(__file__).parent / "fixtures/release_manifest.txt").read_text()
if "networkSecurityConfig" not in BASE_MANIFEST:
    RELEASE_MANIFEST = BASE_MANIFEST.replace(
        "<application", '<application networkSecurityConfig="@xml/seerah_update_network_security"'
    )
    if RELEASE_MANIFEST == BASE_MANIFEST:
        RELEASE_MANIFEST = (
            BASE_MANIFEST + "\n        A: android:networkSecurityConfig=@0x7f0c0000\n"
        )
else:
    RELEASE_MANIFEST = BASE_MANIFEST
TEST_MANIFEST = RELEASE_MANIFEST.replace('package="app.seerah"', 'package="app.seerah.test"')


class ReleaseChannelGuardTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.apk = self.root / "app.apk"
        self.tools = self.root / "build-tools" / "37.0.0"
        self.tools.mkdir(parents=True)
        aapt2 = self.tools / "aapt2"
        aapt2.write_text('#!/bin/sh\ncat "${ANDROID_HOME}/manifest.txt"\n')
        aapt2.chmod(0o700)

    def make_apk(self, dex_bytes: bytes):
        with zipfile.ZipFile(self.apk, "w") as archive:
            archive.writestr("classes.dex", dex_bytes)

    def run_guard(
        self, manifest: str, *, expect_test: bool = False, extra_args: tuple[str, ...] = ()
    ):
        (self.root / "manifest.txt").write_text(manifest)
        args = [*extra_args, *(["--expect-test"] if expect_test else []), str(self.apk)]
        out = io.StringIO()
        with (
            patch.dict(os.environ, {"ANDROID_HOME": str(self.root)}),
            contextlib.redirect_stdout(out),
        ):
            code = guard.main(args)
        return code, out.getvalue()

    def test_release_apk_passes_only_with_stable_url_and_no_test_url(self):
        self.make_apk(guard.STABLE_URL_MARKER + b"\0" + guard.STABLE_TELEMETRY_URL_MARKER)
        self.assertEqual(self.run_guard(RELEASE_MANIFEST)[0], 0)
        self.assertEqual(self.run_guard(TEST_MANIFEST)[0], 1)

        self.make_apk(guard.STABLE_URL_MARKER)
        self.assertEqual(self.run_guard(RELEASE_MANIFEST)[0], 1)

        self.make_apk(
            guard.STABLE_URL_MARKER
            + b"\0"
            + guard.STABLE_TELEMETRY_URL_MARKER
            + b"\0"
            + guard.TEST_URL_MARKER
        )
        self.assertEqual(self.run_guard(RELEASE_MANIFEST)[0], 1)

        self.make_apk(
            guard.STABLE_URL_MARKER
            + b"\0"
            + guard.STABLE_TELEMETRY_URL_MARKER
            + b"\0"
            + guard.TEST_TELEMETRY_URL_MARKER
        )
        self.assertEqual(self.run_guard(RELEASE_MANIFEST)[0], 1)

    def test_benchmark_allow_stripped_stable_still_rejects_test_and_telemetry(self):
        self.make_apk(b"ordinary bytecode")
        self.assertEqual(self.run_guard(RELEASE_MANIFEST)[0], 1)
        self.assertEqual(
            self.run_guard(RELEASE_MANIFEST, extra_args=("--allow-stripped-stable",))[0], 0
        )
        for forbidden in (
            guard.TEST_URL_MARKER,
            guard.STABLE_TELEMETRY_URL_MARKER,
            guard.TEST_TELEMETRY_URL_MARKER,
            guard.TELEMETRY_PACKAGE,
            *guard.TELEMETRY_HOST_MARKERS,
        ):
            with self.subTest(forbidden=forbidden):
                self.make_apk(forbidden)
                self.assertEqual(
                    self.run_guard(RELEASE_MANIFEST, extra_args=("--allow-stripped-stable",))[0], 1
                )

    def test_test_apk_passes_only_with_test_suffix_and_test_url(self):
        self.make_apk(guard.TEST_URL_MARKER + b"\0" + guard.TEST_TELEMETRY_URL_MARKER)
        self.assertEqual(self.run_guard(TEST_MANIFEST, expect_test=True)[0], 0)
        self.assertEqual(self.run_guard(RELEASE_MANIFEST, expect_test=True)[0], 1)

        self.make_apk(guard.TEST_URL_MARKER)
        self.assertEqual(self.run_guard(TEST_MANIFEST, expect_test=True)[0], 1)

        self.make_apk(
            guard.TEST_URL_MARKER
            + b"\0"
            + guard.TEST_TELEMETRY_URL_MARKER
            + b"\0"
            + guard.STABLE_TELEMETRY_URL_MARKER
        )
        self.assertEqual(self.run_guard(TEST_MANIFEST, expect_test=True)[0], 1)

    def test_rejects_missing_network_security_config(self):
        self.make_apk(guard.STABLE_URL_MARKER + b"\0" + guard.STABLE_TELEMETRY_URL_MARKER)
        no_net_cfg = "\n".join(
            line for line in RELEASE_MANIFEST.splitlines() if "networkSecurityConfig" not in line
        )
        self.assertEqual(self.run_guard(no_net_cfg)[0], 1)
