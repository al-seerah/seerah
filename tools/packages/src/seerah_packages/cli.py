"""Command-line interface for ``python3 -m seerah_packages``."""

import argparse
import sys
from collections.abc import Sequence
from pathlib import Path

from .archive import (
    PackageError,
    pack_content,
    pack_map_staging,
    validate_iso_timestamp,
    verify_package,
)
from .index import (
    CHANNELS,
    MAX_INDEX_BYTES,
    create_index,
    read_bounded,
    verify_index,
    write_pair,
)
from .publish import KeyRecovery, PagesSite, publish_site
from .signing import (
    RAW_SIGNATURE_BYTES,
    SigningError,
    generate_keypair,
    load_private_key,
    load_trusted_keys,
    read_passphrase,
    validate_key_id,
)

EXIT_OK = 0
EXIT_FAILED = 1
EXIT_USAGE = 2


class _UsageError(Exception):
    """Raised when command-line arguments are invalid."""


class _Parser(argparse.ArgumentParser):
    def error(self, message: str) -> None:
        raise _UsageError(message)


def _say(message: str) -> None:
    print(message, flush=True)


def _err(message: str) -> None:
    print(f"error: {message}", file=sys.stderr, flush=True)


def _build_parser() -> _Parser:
    parser = _Parser(
        prog="seerah_packages",
        description="Shared host-side packaging, offline signing, and update index publishing.",
    )
    sub = parser.add_subparsers(dest="command", required=True)

    keygen = sub.add_parser("keygen", help="Generate an encrypted Ed25519 keypair.")
    keygen.add_argument(
        "--key-id", required=True, help="Key identifier (^[a-z0-9][a-z0-9-]{0,63}$)."
    )
    keygen.add_argument(
        "--out-dir", type=Path, required=True, help="Output directory for key files."
    )
    keygen.add_argument(
        "--passphrase-fd",
        type=int,
        default=None,
        help="File descriptor to read passphrase from (one line).",
    )

    packing = argparse.ArgumentParser(add_help=False)
    packing.add_argument("--version", type=int, required=True, help="Package version (1..1000000).")
    packing.add_argument(
        "--min-app-version",
        type=int,
        required=True,
        help="Minimum Android app versionCode (>= 1).",
    )
    packing.add_argument(
        "--key", type=Path, required=True, help="Encrypted PKCS#8 private key PEM."
    )
    packing.add_argument("--key-id", required=True, help="Key identifier matching the public key.")
    packing.add_argument(
        "--out", type=Path, required=True, help="Output directory for .zip package."
    )
    packing.add_argument(
        "--created",
        default=None,
        help="UTC timestamp YYYY-MM-DDTHH:MM:SSZ (defaults to current UTC time).",
    )
    packing.add_argument(
        "--passphrase-fd",
        type=int,
        default=None,
        help="File descriptor to read passphrase from (one line).",
    )
    packing.add_argument(
        "--previous-manifest",
        type=Path,
        default=None,
        help="Optional previous manifest.json to enforce strictly increasing version.",
    )
    packing.add_argument(
        "--force",
        action="store_true",
        help="Allow overwriting an existing seerah-map-<version>.zip.",
    )

    pack_map = sub.add_parser(
        "pack-map", parents=[packing], help="Package a production map staging directory"
    )
    pack_map.add_argument("--staging", type=Path, required=True)
    pack_map.add_argument(
        "--allow-local-provenance",
        action="store_true",
        help="Allow local:* image provenance for local testing.",
    )
    content = sub.add_parser(
        "pack-content", parents=[packing], help="Compile and sign approved YAML content"
    )
    content.add_argument("--source", type=Path, required=True)
    content.add_argument("--source-commit")
    content.add_argument("--allow-dirty", action="store_true")
    content.add_argument("--strict-warnings", action="store_true")

    verify = sub.add_parser("verify", help="Verify a signed content or map package ZIP.")
    verify.add_argument("--package", type=Path, required=True, help="Path to package .zip file.")
    verify.add_argument(
        "--public-keys",
        type=Path,
        required=True,
        help="Trusted public key JSON file or directory of *.json files (1..2 keys).",
    )
    verify.add_argument(
        "--expected-kind",
        choices=("content", "map"),
        default=None,
        help="Require manifest.kind to match this package kind.",
    )
    verify.add_argument(
        "--allow-local-provenance",
        action="store_true",
        help="Allow local:* image provenance on map packages.",
    )
    _add_update_commands(sub)
    return parser


def _add_update_commands(sub) -> None:
    sign = sub.add_parser("sign-index", help="Sign an update index offline.")
    sign.add_argument("--channel", choices=CHANNELS, required=True)
    sign.add_argument("--serial", type=int, required=True)
    sign.add_argument("--key", type=Path, required=True)
    sign.add_argument("--key-id", required=True)
    sign.add_argument("--public-keys", type=Path, required=True)
    sign.add_argument("--packages-config", type=Path, required=True)
    sign.add_argument("--out", type=Path, required=True)
    sign.add_argument("--created")
    sign.add_argument("--passphrase-fd", type=int)

    verify = sub.add_parser("verify-index", help="Verify a signed update index.")
    verify.add_argument("--index", type=Path, required=True)
    verify.add_argument("--sig", type=Path, required=True)
    verify.add_argument("--public-keys", type=Path, required=True)
    verify.add_argument("--expected-channel", choices=CHANNELS, required=True)
    verify.add_argument("--min-serial", type=int, default=1)

    publish = sub.add_parser(
        "publish-site", help="Validate or deploy the production update indexes."
    )
    publish.add_argument("--public-keys", type=Path, required=True)
    publish.add_argument("--staged-site", type=Path, required=True)
    baseline = publish.add_mutually_exclusive_group(required=True)
    baseline.add_argument("--baseline-site", type=Path)
    baseline.add_argument("--bootstrap", action="store_true")
    publish.add_argument("--historical-public-keys", type=Path)
    publish.add_argument("--compromised-key-id")
    publish.add_argument("--compromised-key-sha256")
    publish.add_argument("--deploy", action="store_true")
    publish.add_argument("--confirmed-site-out", type=Path)


def _cmd_keygen(args: argparse.Namespace) -> int:
    try:
        validate_key_id(args.key_id)
    except SigningError as exc:
        raise _UsageError(str(exc)) from exc
    passphrase = read_passphrase(args.passphrase_fd, confirm=(args.passphrase_fd is None))
    key_path, pub_path = generate_keypair(args.key_id, args.out_dir, passphrase)
    _say(f"keygen: wrote {key_path} and {pub_path}")
    return EXIT_OK


def _cmd_pack(args: argparse.Namespace) -> int:
    try:
        validate_key_id(args.key_id)
    except SigningError as exc:
        raise _UsageError(str(exc)) from exc
    if not (1 <= args.version <= 1_000_000):
        raise _UsageError(f"--version must be between 1 and 1000000, got {args.version}")
    if args.min_app_version < 1:
        raise _UsageError(f"--min-app-version must be >= 1, got {args.min_app_version}")
    if args.created is not None:
        try:
            validate_iso_timestamp(args.created)
        except PackageError as exc:
            raise _UsageError(str(exc)) from exc

    passphrase = read_passphrase(args.passphrase_fd, confirm=False)
    private_key = load_private_key(args.key, passphrase)
    if args.command == "pack-content":
        out_zip = pack_content(
            source=args.source,
            version=args.version,
            min_app_version=args.min_app_version,
            key_id=args.key_id,
            private_key=private_key,
            out_dir=args.out,
            created=args.created,
            previous_manifest_path=args.previous_manifest,
            strict_warnings=args.strict_warnings,
            allow_dirty=args.allow_dirty,
            source_commit=args.source_commit,
            force=args.force,
        )
        _say(f"pack-content: wrote and verified {out_zip}")
        return EXIT_OK
    out_zip = pack_map_staging(
        staging_dir=args.staging,
        version=args.version,
        min_app_version=args.min_app_version,
        key_id=args.key_id,
        private_key=private_key,
        out_dir=args.out,
        created=args.created,
        previous_manifest_path=args.previous_manifest,
        allow_local_provenance=args.allow_local_provenance,
        force=args.force,
    )
    _say(f"pack-map: wrote and verified {out_zip}")
    return EXIT_OK


def _cmd_verify(args: argparse.Namespace) -> int:
    trusted_keys = load_trusted_keys(args.public_keys)
    manifest = verify_package(
        args.package,
        trusted_keys=trusted_keys,
        expected_kind=args.expected_kind,
        allow_local_provenance=args.allow_local_provenance,
    )
    _say(
        f"verify: ok: {args.package} "
        f"(kind={manifest['kind']}, version={manifest['version']}, "
        f"key_id={manifest['key_id']}, files={len(manifest['files'])})"
    )
    return EXIT_OK


def _cmd_sign_index(args: argparse.Namespace) -> int:
    directory = args.out / "v1" / args.channel
    if directory.exists() or directory.is_symlink():
        raise _UsageError(f"output already exists: {directory}")
    trusted_keys = load_trusted_keys(args.public_keys)
    private_key = load_private_key(args.key, read_passphrase(args.passphrase_fd))
    signed = create_index(
        args.packages_config,
        channel=args.channel,
        serial=args.serial,
        key_id=args.key_id,
        private_key=private_key,
        trusted_keys=trusted_keys,
        created=args.created,
    )
    write_pair(directory, signed)
    _say(f"sign-index: wrote and verified {directory}")
    return EXIT_OK


def _cmd_verify_index(args: argparse.Namespace) -> int:
    signed = verify_index(
        read_bounded(args.index, MAX_INDEX_BYTES),
        read_bounded(args.sig, RAW_SIGNATURE_BYTES),
        trusted_keys=load_trusted_keys(args.public_keys),
        expected_channel=args.expected_channel,
        min_serial=args.min_serial,
    )
    _say(f"verify-index: ok: {signed.channel} serial {signed.serial}")
    return EXIT_OK


def _cmd_publish_site(args: argparse.Namespace) -> int:
    if args.deploy != (args.confirmed_site_out is not None):
        raise _UsageError("--deploy and --confirmed-site-out must be used together")
    recovery_fields = (
        args.historical_public_keys,
        args.compromised_key_id,
        args.compromised_key_sha256,
    )
    recovery = None
    if any(field is not None for field in recovery_fields):
        if args.bootstrap or any(field is None for field in recovery_fields):
            raise _UsageError(
                "recovery requires a baseline and all historical ring and compromised key flags"
            )
        recovery = KeyRecovery(
            load_trusted_keys(args.historical_public_keys),
            args.compromised_key_id,
            args.compromised_key_sha256,
        )
    publish_site(
        PagesSite(),
        staged_site=args.staged_site,
        baseline_site=args.baseline_site,
        public_keys=load_trusted_keys(args.public_keys),
        bootstrap=args.bootstrap,
        recovery=recovery,
        confirmed_site_out=args.confirmed_site_out,
    )
    _say("publish-site: deployment confirmed" if args.deploy else "publish-site: preflight passed")
    return EXIT_OK


def main(argv: Sequence[str] | None = None) -> int:
    """Run the CLI and return an exit code (0 success, 1 check failed, 2 usage error)."""
    parser = _build_parser()
    try:
        args = parser.parse_args(argv)
        if args.command == "keygen":
            return _cmd_keygen(args)
        if args.command in ("pack-map", "pack-content"):
            return _cmd_pack(args)
        if args.command == "verify":
            return _cmd_verify(args)
        if args.command == "sign-index":
            return _cmd_sign_index(args)
        if args.command == "verify-index":
            return _cmd_verify_index(args)
        if args.command == "publish-site":
            return _cmd_publish_site(args)
        raise _UsageError(f"unknown command {args.command!r}")
    except _UsageError as exc:
        _err(str(exc))
        return EXIT_USAGE
    except (PackageError, SigningError) as exc:
        _err(str(exc))
        return EXIT_FAILED
    except OSError as exc:
        _err(f"I/O error: {exc}")
        return EXIT_FAILED
