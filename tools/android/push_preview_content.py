#!/usr/bin/env python3
"""Compile a writer's local YAML and publish one batch to the preview app over ADB."""

import argparse
import contextlib
import shlex
import subprocess
import sys
import tempfile
import uuid
from pathlib import Path

REPOSITORY = Path(__file__).resolve().parents[2]
APP_ID = "app.seerah.preview"
DEVICE_ROOT = "no_backup/seerah-d9-content-preview"
PAYLOAD = ("areas", "events", "meta", "places", "routes", "sources", "stories", "texts")


def publish(source: Path, serial: str | None = None) -> str:
    """Compile and transfer the eight files before replacing the app's input pointer."""
    adb = ["adb"] if serial is None else ["adb", "-s", serial]

    def remote(command: str, data=None) -> None:
        subprocess.run(
            [*adb, "shell", "-T", f"run-as {APP_ID} sh -c {shlex.quote(command)}"],
            stdin=data,
            check=True,
        )

    batch = uuid.uuid4().hex
    inbox = f"{DEVICE_ROOT}/inbox/{batch}"
    with tempfile.TemporaryDirectory(prefix="seerah-content-preview-") as directory:
        subprocess.run(
            [
                sys.executable,
                str(REPOSITORY / "tools/validate_content.py"),
                str(source.resolve()),
                "--compile",
                directory,
            ],
            check=True,
        )
        payload = Path(directory) / "data"
        files = [payload / f"{name}.json" for name in PAYLOAD]
        if not all(file.is_file() for file in files):
            raise OSError("Compiler did not produce all eight preview files.")

        remote(f"mkdir -p {inbox}/data")
        try:
            for file in files:
                with file.open("rb") as data:
                    remote(f"cat > {inbox}/data/{file.name}", data)
        except (OSError, subprocess.CalledProcessError):
            with contextlib.suppress(OSError, subprocess.CalledProcessError):
                remote(f"rm -r {inbox}")
            raise

        # The final rename is local to one filesystem. If ADB disconnects during the
        # rename, keep the batch so the pointer stays valid whichever result reached disk.
        pointer = f"{DEVICE_ROOT}/current"
        remote(f"printf %s {batch} > {pointer}.{batch} && mv -f {pointer}.{batch} {pointer}")
    return batch


def main(args: list[str]) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path, help="Local checkout containing content.yaml")
    parser.add_argument("--serial", help="ADB device serial")
    options = parser.parse_args(args)
    try:
        batch = publish(options.source, options.serial)
    except (OSError, subprocess.CalledProcessError) as error:
        print(f"error: preview transfer failed: {error}", file=sys.stderr)
        return 1
    print(f"Preview batch {batch} is ready. Open the preview app or tap Reload preview.")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
