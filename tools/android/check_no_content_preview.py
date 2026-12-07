#!/usr/bin/env python3
"""Check that the D9 writer's preview is confined to its dedicated Android APK."""

import argparse
import os
import re
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

from check_no_trial_code import components, find_aapt2, read_manifest

APPLICATION_ID = re.compile(r'^\s*A: package="([a-zA-Z0-9_.]+)"', re.MULTILINE)
DEX_ENTRY = re.compile(r"classes(?:[1-9][0-9]*)?\.dex")
RESOURCE_ENTRY = re.compile(
    r"^\s*resource 0x[0-9a-f]+ (?:[\w.]+:)?[\w]+/([\w.]+)(?=\s|$)", re.MULTILINE
)
PREVIEW_RESOURCES = frozenset(
    f"content_preview_{name}"
    for name in ("app_name", "hint", "reload", "loading", "loaded", "failed")
)
MINIFIED_APKS = {"app-release.apk": "release", "app-benchmark.apk": "benchmark"}
PREVIEW_KEEP_RULES = (
    "-keep,allowshrinking class app.seerah.preview.** { *; }",
    "-keep,allowshrinking class app.seerah.content.preview.** { *; }",
)
PREVIEW_META = "app.seerah.preview.CONTENT_PREVIEW"
PREVIEW_PATH = b"seerah-d9-content-preview"
PREVIEW_LOADER = b"Lapp/seerah/content/preview/PreviewContentSource;"
PREVIEW_PACKAGES = (b"Lapp/seerah/preview/", b"Lapp/seerah/content/preview/")
UPDATE_PACKAGE = b"Lapp/seerah/update/"
UPDATE_INITIALIZER = "app.seerah.update.UpdateWorkManagerInitializer"
# MapLibre Native transitively bundles okhttp3 (`HttpRequestImpl`), so `Lokhttp3/` is not banned
# directly; stripping INTERNET and forbidding telemetry/update classes and hosts keeps it offline.
TELEMETRY_PACKAGE = b"Lapp/seerah/telemetry/"
FEEDBACK_GATEWAY = b"Lapp/seerah/di/OkHttpFeedbackGateway;"
PREVIEW_FORBIDDEN_HOSTS = (b"workers.dev", b"seerah-telemetry", b"seerah-updates.pages.dev")
INTERNET_PERMISSION = "android.permission.INTERNET"


def read_resource_names(aapt2: Path, apk: Path) -> set[str]:
    """Read resource entry names, excluding string values and file paths in the dump."""
    result = subprocess.run(
        [str(aapt2), "dump", "resources", str(apk)], capture_output=True, text=True, check=False
    )
    if result.returncode:
        raise RuntimeError(f"aapt2 resource dump failed: {result.stderr.strip()}")
    names = set(RESOURCE_ENTRY.findall(result.stdout))
    if not names:
        raise ValueError("aapt2 printed no resource entries")
    return names


def verify_r8_configuration(apk: Path, configuration: Path | None) -> None:
    """Check the effective keep rules alongside standard minified outputs."""
    variant = MINIFIED_APKS.get(apk.name)
    if configuration is None and variant is not None:
        configuration = (
            apk.resolve().parent.parent.parent / "mapping" / variant / "configuration.txt"
        )
    if configuration is None:
        return
    try:
        rules = {" ".join(line.split()) for line in configuration.read_text().splitlines()}
    except OSError as exc:
        raise RuntimeError(f"cannot read R8 configuration {configuration}: {exc.strerror}") from exc
    missing = [rule for rule in PREVIEW_KEEP_RULES if rule not in rules]
    if missing:
        raise ValueError(f"{configuration} lacks preview-guard.pro rules: {', '.join(missing)}")


def check(apk: Path, expect_preview: bool, r8_configuration: Path | None = None) -> list[str]:
    """Inspect the R8 configuration, manifest, resource table and all packaged DEX files."""
    verify_r8_configuration(apk, r8_configuration)
    aapt2 = find_aapt2(os.environ)
    if aapt2 is None:
        raise RuntimeError("aapt2 not found: set ANDROID_HOME or ANDROID_SDK_ROOT")
    dexdump = aapt2.with_name("dexdump")
    if not dexdump.is_file():
        raise RuntimeError(f"dexdump not found at {dexdump}")

    dump = read_manifest(str(apk), os.environ)
    application_id = APPLICATION_ID.search(dump)
    if application_id is None or not re.search(r"^\s*E: application\b", dump, re.MULTILINE):
        raise ValueError("manifest has no application ID or application element")
    names = components(dump)
    metadata = PREVIEW_META in dump
    preview_id = application_id[1].endswith(".preview")
    resources = read_resource_names(aapt2, apk)
    errors = []
    if expect_preview:
        errors.extend(
            f"resource table lacks {name}" for name in sorted(PREVIEW_RESOURCES - resources)
        )
    else:
        errors.extend(
            f"resource table contains preview resource {name}"
            for name in sorted(resources)
            if name.startswith("content_preview_")
        )
    if not expect_preview:
        if preview_id:
            errors.append(f"manifest application ID {application_id[1]} has the preview suffix")
        if metadata:
            errors.append(f"manifest declares {PREVIEW_META}")
        errors.extend(
            f"manifest declares preview component {name}"
            for name in names
            if name.startswith(("app.seerah.preview.", "app.seerah.content.preview."))
        )
    elif UPDATE_INITIALIZER in dump:
        errors.append("preview manifest declares the update initializer")
    if expect_preview and INTERNET_PERMISSION in dump:
        errors.append("preview manifest declares android.permission.INTERNET")

    loader_found = False
    inbox_found = False
    with zipfile.ZipFile(apk) as archive, tempfile.TemporaryDirectory() as directory:
        dex_entries = [info for info in archive.infolist() if DEX_ENTRY.fullmatch(info.filename)]
        file_names = {info.filename for info in dex_entries}
        if "classes.dex" not in file_names or len(file_names) != len(dex_entries):
            raise ValueError("APK has no primary DEX or contains duplicate DEX files")
        for entry in dex_entries:
            dex = archive.read(entry)
            target = Path(directory) / entry.filename
            target.write_bytes(dex)
            result = subprocess.run(
                [str(dexdump), "-c", str(target)], capture_output=True, check=False
            )
            if result.returncode != 0:
                detail = result.stderr.decode(errors="replace").strip()
                raise RuntimeError(f"{entry.filename}: dexdump failed: {detail}")
            # DEX encodes these ASCII descriptor/path prefixes verbatim in its string data.
            if expect_preview:
                loader_found |= PREVIEW_LOADER in dex
                inbox_found |= PREVIEW_PATH in dex
                if UPDATE_PACKAGE in dex:
                    errors.append(f"{entry.filename}: contains update code")
                if TELEMETRY_PACKAGE in dex:
                    errors.append(f"{entry.filename}: contains telemetry code")
                if FEEDBACK_GATEWAY in dex:
                    errors.append(f"{entry.filename}: contains OkHttp feedback gateway")
                for host in PREVIEW_FORBIDDEN_HOSTS:
                    if host in dex:
                        errors.append(
                            f"{entry.filename}: contains forbidden host marker {host.decode()}"
                        )
            else:
                for marker in (*PREVIEW_PACKAGES, PREVIEW_PATH):
                    if marker in dex:
                        errors.append(f"{entry.filename}: contains {marker.decode()}")
    if expect_preview and not all((preview_id, metadata, loader_found, inbox_found)):
        errors.append(
            "preview APK lacks its application ID suffix, manifest marker, loader or inbox path"
        )
    return errors


def main(args: list[str]) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--expect-preview", action="store_true")
    parser.add_argument(
        "--r8-configuration",
        type=Path,
        help="Effective configuration.txt for a copied or renamed minified APK",
    )
    parser.add_argument("apk", type=Path)
    options = parser.parse_args(args)
    try:
        errors = check(options.apk, options.expect_preview, options.r8_configuration)
    except (OSError, RuntimeError, ValueError, zipfile.BadZipFile) as error:
        errors = [str(error)]
    for error in errors:
        print(f"error: {options.apk}: {error}")
    if errors:
        return 1
    expectation = (
        "contains the local content preview"
        if options.expect_preview
        else "contains no content preview"
    )
    print(f"ok: {options.apk} {expectation}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
