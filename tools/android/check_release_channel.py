#!/usr/bin/env python3
"""Verify release/benchmark builds lock to stable HTTPS updates, and test builds to .test."""

import argparse
import os
import re
import sys
import tempfile
import zipfile
from pathlib import Path

from check_no_content_preview import APPLICATION_ID, DEX_ENTRY
from check_no_trial_code import find_aapt2, read_manifest

STABLE_URL_MARKER = b"https://seerah-updates.pages.dev/v1/stable/"
TEST_URL_MARKER = b"https://seerah-updates.pages.dev/v1/test/"
NETWORK_SECURITY_CONFIG_ATTR = re.compile(r"networkSecurityConfig")


def check(apk: Path, expect_test: bool, allow_stripped_stable: bool = False) -> list[str]:
    """Inspect merged manifest ID/network config and packaged DEX update index URLs."""
    aapt2 = find_aapt2(os.environ)
    if aapt2 is None:
        raise RuntimeError("aapt2 not found: set ANDROID_HOME or ANDROID_SDK_ROOT")

    dump = read_manifest(str(apk), os.environ)
    application_id = APPLICATION_ID.search(dump)
    if application_id is None:
        raise ValueError("manifest has no application ID")
    package_name = application_id[1]

    errors: list[str] = []
    if expect_test:
        if not package_name.endswith(".test"):
            errors.append(f"test APK application ID {package_name} does not carry the .test suffix")
    elif package_name.endswith(".test") or package_name.endswith(".preview"):
        errors.append(f"non-test APK application ID {package_name} has forbidden suffix")

    if not NETWORK_SECURITY_CONFIG_ATTR.search(dump):
        errors.append("manifest omits networkSecurityConfig banning cleartext HTTP traffic")

    stable_found = False
    test_found = False
    with zipfile.ZipFile(apk) as archive, tempfile.TemporaryDirectory():
        dex_entries = [info for info in archive.infolist() if DEX_ENTRY.fullmatch(info.filename)]
        if "classes.dex" not in {info.filename for info in dex_entries}:
            raise ValueError("APK has no primary classes.dex")
        for entry in dex_entries:
            dex = archive.read(entry)
            if STABLE_URL_MARKER in dex:
                stable_found = True
            if TEST_URL_MARKER in dex:
                test_found = True

    if expect_test:
        if not test_found:
            errors.append(f"test APK DEX lacks test index URL {TEST_URL_MARKER.decode()}")
        if stable_found:
            errors.append(
                f"test APK DEX unexpectedly embeds stable URL {STABLE_URL_MARKER.decode()}"
            )
    else:
        if not allow_stripped_stable and not stable_found:
            errors.append(
                f"release/benchmark APK DEX lacks stable index URL {STABLE_URL_MARKER.decode()}"
            )
        if test_found:
            errors.append(
                f"release/benchmark APK DEX contains test index URL {TEST_URL_MARKER.decode()}"
            )
    return errors


def main(args: list[str]) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--expect-test", action="store_true")
    parser.add_argument(
        "--allow-stripped-stable",
        action="store_true",
        help=(
            "Allow benchmark builds where R8 strips unused UpdateConfig strings "
            "while still forbidding test URLs"
        ),
    )
    parser.add_argument("apk", type=Path)
    options = parser.parse_args(args)
    try:
        errors = check(options.apk, options.expect_test, options.allow_stripped_stable)
    except (OSError, RuntimeError, ValueError, zipfile.BadZipFile) as error:
        errors = [str(error)]
    for error in errors:
        print(f"error: {options.apk}: {error}")
    if errors:
        return 1
    channel = "test (.test)" if options.expect_test else "stable"
    print(f"ok: {options.apk} locks updates cleanly to {channel}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
