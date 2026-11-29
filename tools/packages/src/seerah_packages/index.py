"""Offline index signing and the v1 update reader wire contract."""

import hashlib
import ipaddress
import json
import os
import re
import tempfile
from collections.abc import Sequence
from dataclasses import asdict, dataclass
from pathlib import Path
from typing import BinaryIO
from urllib.parse import unquote

from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey
from jsonschema import Draft202012Validator

from .archive import (
    MAX_RELEASE_FILE_BYTES,
    STREAM_CHUNK_BYTES,
    PackageError,
    canonical_manifest_bytes,
    format_utc_timestamp,
    validate_iso_timestamp,
    verify_package,
)
from .signing import (
    RAW_SIGNATURE_BYTES,
    SigningError,
    TrustedKey,
    sign_bytes,
    verify_signature_isolated,
)

CHANNELS = ("test", "stable")
KINDS = ("content", "map")
MAX_SERIAL = 2_147_483_647
MAX_INDEX_BYTES = 256 * 1024
MAX_JSON_DEPTH = 32
INDEX_SCHEMA = Path(__file__).resolve().parents[4] / "content/schema/index.schema.json"
_INDEX_URL = re.compile(
    r"https://(?P<host>[a-z0-9.-]{1,253})(?::(?P<port>[0-9]{1,5}))?"
    r"(?P<path>/(?:[A-Za-z0-9._~!$&'()*+,;=:@/-]|%[A-Fa-f0-9]{2})*)"
)
_DNS_LABEL = re.compile(r"[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")
_TIMESTAMP = re.compile(r"[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z")
SHA256_PATTERN = re.compile(r"[0-9a-f]{64}")


class UpdateIndexError(PackageError):
    """An index, signature, or package configuration failed validation."""


@dataclass(frozen=True)
class PackageEntry:
    """Known package metadata read from a verified index."""

    kind: str
    version: int
    min_app_version: int
    size: int
    sha256: str
    urls: tuple[str, ...]

    @property
    def identity(self) -> tuple[str, int, int, int, str]:
        """Identify package bytes and compatibility independently of their download URLs."""
        return self.kind, self.version, self.min_app_version, self.size, self.sha256


@dataclass(frozen=True)
class SignedIndex:
    """The exact files to preserve or publish, including the signed channel and serial."""

    channel: str
    serial: int
    packages: tuple[PackageEntry, ...]
    raw: bytes
    signature: bytes
    unknown_kinds: tuple[str, ...]


def _unique_object(items: list[tuple[str, object]]) -> dict:
    result = {}
    for name, value in items:
        if name in result:
            raise UpdateIndexError("JSON contains a duplicate object member")
        result[name] = value
    return result


def _reject_constant(_: str) -> None:
    raise UpdateIndexError("JSON contains a non-JSON numeric constant")


def _read_integer_token(token: str) -> int | None:
    # All known integer fields are bounded to 32 bits. Leave larger opaque numbers ignored.
    return int(token) if len(token) <= 11 else None


def _check_json_tree(value: object, depth: int = 0) -> None:
    if isinstance(value, str):
        if any(0xD800 <= ord(character) <= 0xDFFF for character in value):
            raise UpdateIndexError("JSON contains an unpaired Unicode surrogate")
        return
    if not isinstance(value, (dict, list)):
        return
    depth += 1
    if depth > MAX_JSON_DEPTH:
        raise UpdateIndexError(f"JSON nesting exceeds {MAX_JSON_DEPTH} containers")
    if isinstance(value, dict):
        for key, item in value.items():
            _check_json_tree(key, depth)
            _check_json_tree(item, depth)
    else:
        for item in value:
            _check_json_tree(item, depth)


def _parse_json(raw: bytes) -> object:
    try:
        document = json.loads(
            raw.decode("utf-8"),
            object_pairs_hook=_unique_object,
            parse_constant=_reject_constant,
            parse_int=_read_integer_token,
            parse_float=lambda _: None,
        )
    except (ValueError, RecursionError) as exc:
        raise UpdateIndexError("expected valid UTF-8 JSON") from exc
    _check_json_tree(document)
    return document


def _integer(value: object, field: str, maximum: int) -> int:
    if type(value) is not int or not 1 <= value <= maximum:
        raise UpdateIndexError(f"{field} must be an integer in 1..{maximum}")
    return value


def _url(value: object) -> str:
    match = _INDEX_URL.fullmatch(value) if isinstance(value, str) else None
    if match is None:
        raise UpdateIndexError("package URL must be absolute HTTPS with a valid ASCII path")
    host, port, path = match.group("host", "port", "path")
    labels = host.split(".")
    if not all(_DNS_LABEL.fullmatch(label) for label in labels):
        raise UpdateIndexError("package URL has an invalid hostname")
    if labels[-1].isdigit():
        try:
            ipaddress.IPv4Address(host)
        except ValueError as exc:
            raise UpdateIndexError("package URL has an invalid IPv4 address") from exc
    if port is not None and not 1 <= int(port) <= 65535:
        raise UpdateIndexError("package URL has an invalid port")
    if any(unquote(segment) in (".", "..") for segment in path.split("/")):
        raise UpdateIndexError("package URL must not contain dot segments")
    return value


def _urls(values: object) -> tuple[str, ...]:
    if not isinstance(values, list) or not values:
        raise UpdateIndexError("package urls must be a non-empty array")
    urls = tuple(_url(item) for item in values)
    if len(set(urls)) != len(urls):
        raise UpdateIndexError("package urls must be unique")
    return urls


def _entry(item: dict, kind: str) -> PackageEntry:
    digest = item.get("sha256")
    if not isinstance(digest, str) or not SHA256_PATTERN.fullmatch(digest):
        raise UpdateIndexError("package sha256 must be 64 lowercase hex digits")
    return PackageEntry(
        kind,
        _integer(item.get("version"), "version", 1_000_000),
        _integer(item.get("min_app_version"), "min_app_version", MAX_SERIAL),
        _integer(item.get("size"), "size", MAX_RELEASE_FILE_BYTES),
        digest,
        _urls(item.get("urls")),
    )


def _check_producer(document: dict, packages: list[PackageEntry]) -> None:
    schema = json.loads(INDEX_SCHEMA.read_text(encoding="utf-8"))
    error = next(Draft202012Validator(schema).iter_errors(document), None)
    if error is not None:
        field = ".".join(map(str, error.absolute_path)) or "index"
        raise UpdateIndexError(f"{field}: {error.message}")
    kinds = [entry.kind for entry in packages]
    if kinds != sorted(kinds, key=KINDS.index):
        raise UpdateIndexError("producer must list content before map")


def verify_index(
    raw: bytes,
    signature: bytes,
    *,
    trusted_keys: Sequence[TrustedKey],
    expected_channel: str,
    min_serial: int = 1,
    producer: bool = False,
) -> SignedIndex:
    """Verify the exact signed bytes before decoding any fields and apply reader rules."""
    if not 1 <= len(raw) <= MAX_INDEX_BYTES:
        raise UpdateIndexError(f"index.json must contain 1..{MAX_INDEX_BYTES} bytes")
    try:
        key_id = verify_signature_isolated(signature, raw, trusted_keys)
    except SigningError as exc:
        raise UpdateIndexError("index.sig failed Ed25519 verification") from exc
    document = _parse_json(raw)
    if not isinstance(document, dict):
        raise UpdateIndexError("index must be a JSON object")
    if type(document.get("format")) is not int or document["format"] != 1:
        raise UpdateIndexError("unsupported index format")
    channel = document.get("channel")
    if channel not in CHANNELS or channel != expected_channel:
        raise UpdateIndexError(f"expected index channel {expected_channel}")
    serial = _integer(document.get("serial"), "serial", MAX_SERIAL)
    if serial < _integer(min_serial, "min serial", MAX_SERIAL):
        raise UpdateIndexError("index serial is below the requested floor")
    created = document.get("created")
    if not isinstance(created, str) or not _TIMESTAMP.fullmatch(created):
        raise UpdateIndexError("created must be YYYY-MM-DDTHH:MM:SSZ in ASCII")
    validate_iso_timestamp(created)
    if document.get("key_id") != key_id:
        raise UpdateIndexError("index key_id does not match its signing key")
    if not isinstance(document.get("packages"), list):
        raise UpdateIndexError("packages must be an array")
    packages = []
    seen = set()
    unknown = []
    for item in document["packages"]:
        if not isinstance(item, dict) or not isinstance(item.get("kind"), str):
            raise UpdateIndexError("each package requires a string kind")
        kind = item["kind"]
        if kind not in KINDS:
            unknown.append(kind)
            continue
        if kind in seen:
            raise UpdateIndexError(f"duplicate package kind {kind}")
        seen.add(kind)
        packages.append(_entry(item, kind))
    if producer:
        _check_producer(document, packages)
    return SignedIndex(channel, serial, tuple(packages), raw, signature, tuple(unknown))


def read_bounded(path: Path, maximum: int) -> bytes:
    """Read a local protocol file without trusting its size or allocation."""
    with path.open("rb") as stream:
        raw = stream.read(maximum + 1)
    if len(raw) > maximum:
        raise UpdateIndexError(f"{path.name} exceeds its {maximum}-byte limit")
    return raw


def read_pair(directory: Path) -> tuple[bytes, bytes]:
    """Load an exact index pair from a channel directory."""
    return read_bounded(directory / "index.json", MAX_INDEX_BYTES), read_bounded(
        directory / "index.sig", RAW_SIGNATURE_BYTES
    )


def measure_stream(
    stream: BinaryIO, limit: int, copy_to: BinaryIO | None = None
) -> tuple[int, str]:
    """Hash at most the allowed bytes, optionally materializing the same bytes for verification."""
    digest = hashlib.sha256()
    count = 0
    while chunk := stream.read(min(STREAM_CHUNK_BYTES, limit - count + 1)):
        count += len(chunk)
        if count > limit:
            raise UpdateIndexError("archive exceeds its byte limit")
        digest.update(chunk)
        if copy_to is not None:
            copy_to.write(chunk)
    return count, digest.hexdigest()


def _local_entry(path: Path, urls: tuple[str, ...], trusted: Sequence[TrustedKey]) -> PackageEntry:
    # Verify the exact bytes being indexed, even if the source path changes while signing.
    with tempfile.TemporaryDirectory(prefix="seerah-sign-index-") as scratch:
        snapshot = Path(scratch) / "archive.zip"
        if not path.is_file():
            raise UpdateIndexError(f"archive {path} is not a regular file")
        with path.open("rb") as source, snapshot.open("wb") as target:
            size, digest = measure_stream(source, MAX_RELEASE_FILE_BYTES, target)
        manifest = verify_package(snapshot, trusted_keys=trusted)
    return PackageEntry(
        manifest["kind"], manifest["version"], manifest["min_app_version"], size, digest, urls
    )


def create_index(
    config: Path,
    *,
    channel: str,
    serial: int,
    key_id: str,
    private_key: Ed25519PrivateKey,
    trusted_keys: Sequence[TrustedKey],
    created: str | None = None,
) -> SignedIndex:
    """Build and self-verify an offline index from a local JSON archive configuration."""
    document = _parse_json(read_bounded(config, MAX_INDEX_BYTES))
    if not isinstance(document, list) or len(document) > len(KINDS):
        raise UpdateIndexError("package configuration must be an array of up to two entries")
    entries = []
    for item in document:
        if not isinstance(item, dict) or item.keys() != {"archive", "urls"}:
            raise UpdateIndexError("each configuration entry must contain archive and urls")
        archive_name = item["archive"]
        if not isinstance(archive_name, str) or not archive_name or "\x00" in archive_name:
            raise UpdateIndexError("archive must be a relative local file path")
        path = Path(archive_name)
        if path.is_absolute():
            raise UpdateIndexError("archive must be relative to the configuration")
        entries.append(_local_entry(config.parent / path, _urls(item["urls"]), trusted_keys))
    entries.sort(key=lambda entry: KINDS.index(entry.kind))
    raw = canonical_manifest_bytes(
        {
            "format": 1,
            "channel": channel,
            "serial": serial,
            "key_id": key_id,
            "created": format_utc_timestamp() if created is None else created,
            "packages": [asdict(entry) for entry in entries],
        }
    )
    return verify_index(
        raw,
        sign_bytes(private_key, raw),
        trusted_keys=trusted_keys,
        expected_channel=channel,
        producer=True,
    )


def write_pair(directory: Path, pair: SignedIndex) -> None:
    """Write the verified bytes into a clean staging or publication directory."""
    directory.parent.mkdir(parents=True, exist_ok=True)
    if os.path.lexists(directory):
        raise UpdateIndexError(f"index output already exists: {directory}")
    with tempfile.TemporaryDirectory(dir=directory.parent, prefix=".seerah-index-") as scratch:
        staged = Path(scratch)
        (staged / "index.json").write_bytes(pair.raw)
        (staged / "index.sig").write_bytes(pair.signature)
        staged.rename(directory)
