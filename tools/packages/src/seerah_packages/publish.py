"""Validate and deploy the two public update index channels without private keys."""

import hashlib
import json
import os
import re
import subprocess
import tempfile
import time
from collections.abc import Iterator, Sequence
from contextlib import contextmanager, nullcontext
from dataclasses import dataclass
from http.client import HTTPException
from pathlib import Path
from typing import Protocol
from urllib.error import HTTPError, URLError
from urllib.parse import urljoin, urlsplit
from urllib.request import HTTPRedirectHandler, Request, build_opener

from .archive import PackageError, verify_package
from .index import (
    CHANNELS,
    MAX_INDEX_BYTES,
    MAX_SERIAL,
    SHA256_PATTERN,
    PackageEntry,
    SignedIndex,
    measure_stream,
    read_pair,
    verify_index,
    write_pair,
)
from .signing import RAW_SIGNATURE_BYTES, TrustedKey

PROJECT = "seerah-updates"
ORIGIN = f"https://{PROJECT}.pages.dev"
OWNED_FILES = ("index.json", "index.sig")
HEADERS = "/v1/*\n  Cache-Control: no-store\n  X-Content-Type-Options: nosniff\n"
USER_AGENT = "Seerah-Publisher/1"
REQUEST_TIMEOUT = 30
POLL_TIMEOUT = 90
POLL_DELAY = 2

PairBytes = tuple[bytes, bytes]


class PublishError(PackageError):
    """The public index deployment could not be validated or confirmed."""


class UpdateSite(Protocol):
    """The public reads, release checks and production deploy used by publication."""

    def read(self, channel: str, filename: str) -> bytes | None:
        """Return bounded live bytes or None for HTTP 404."""

    def validate_asset(
        self, url: str, entry: PackageEntry, package_keys: Sequence[TrustedKey] | None
    ) -> None:
        """Verify hosted bytes and, when requested, the archive's package signature."""

    def prepare_deploy(self) -> str:
        """Verify the production project and return its production branch."""

    def deploy(self, site: Path, branch: str) -> None:
        """Deploy the staged site to the verified branch."""


@dataclass(frozen=True)
class KeyRecovery:
    """Historical verification material for an explicit compromised-key transition."""

    keys: Sequence[TrustedKey]
    compromised_id: str
    compromised_sha256: str


class _NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


class PagesSite:
    """Cloudflare Pages transport and Wrangler adapter for the canonical production project."""

    def __init__(self) -> None:
        self._opener = build_opener(_NoRedirect())
        self._credentials: tuple[str, str] | None = None

    @contextmanager
    def _response(
        self, url: str, *, mirrors: bool = False, headers: dict[str, str] | None = None
    ) -> Iterator:
        for hop in range(6):
            request = Request(
                url,
                headers={
                    "Accept-Encoding": "identity",
                    "User-Agent": USER_AGENT,
                    **(headers or {}),
                },
            )
            try:
                response = self._opener.open(request, timeout=REQUEST_TIMEOUT)
            except HTTPError as exc:
                with exc:
                    if exc.code == 404 and not mirrors:
                        yield None
                        return
                    location = exc.headers.get("Location")
                    if not mirrors or exc.code not in (301, 302, 303, 307, 308) or not location:
                        raise PublishError(
                            f"HTTP {exc.code} from {urlsplit(url).hostname}"
                        ) from None
                if hop == 5:
                    break
                url = _package_redirect(url, location)
                continue
            except (URLError, OSError, HTTPException):
                raise PublishError(f"HTTPS request failed for {urlsplit(url).hostname}") from None
            with response:
                if (
                    response.status != 200
                    or response.headers.get("Content-Encoding", "identity").lower() != "identity"
                ):
                    raise PublishError(
                        "expected a complete HTTP 200 response with identity encoding"
                    )
                yield response
                return
        raise PublishError("archive request exceeded five HTTPS redirects")

    def read(self, channel: str, filename: str) -> bytes | None:
        maximum = MAX_INDEX_BYTES if filename == "index.json" else RAW_SIGNATURE_BYTES
        with self._response(f"{ORIGIN}/v1/{channel}/{filename}") as response:
            return None if response is None else _read_response(response, maximum, filename)

    def validate_asset(
        self, url: str, entry: PackageEntry, package_keys: Sequence[TrustedKey] | None
    ) -> None:
        if package_keys is None:
            with self._response(url, mirrors=True) as response:
                _measure_asset(response, entry)
            return
        with tempfile.TemporaryDirectory(prefix="seerah-recovery-asset-") as scratch:
            path = Path(scratch) / "archive.zip"
            with self._response(url, mirrors=True) as response, path.open("wb") as target:
                _measure_asset(response, entry, target)
            manifest = verify_package(path, trusted_keys=package_keys, expected_kind=entry.kind)
            if (manifest["version"], manifest["min_app_version"]) != (
                entry.version,
                entry.min_app_version,
            ):
                raise PublishError("recovery archive manifest does not match its index entry")

    def prepare_deploy(self) -> str:
        account = os.environ.get("CLOUDFLARE_ACCOUNT_ID", "")
        token = os.environ.get("CLOUDFLARE_API_TOKEN", "")
        if not re.fullmatch(r"[0-9a-fA-F]{32}", account) or not token:
            raise PublishError("set CLOUDFLARE_ACCOUNT_ID and CLOUDFLARE_API_TOKEN")
        url = f"https://api.cloudflare.com/client/v4/accounts/{account}/pages/projects/{PROJECT}"
        with self._response(url, headers={"Authorization": f"Bearer {token}"}) as response:
            if response is None:
                raise PublishError(
                    "Cloudflare Pages project was not found in the specified account"
                )
            raw = _read_response(response, 1024 * 1024, "Cloudflare project response")
        branch = _production_branch(raw)
        self._credentials = account, token
        return branch

    def deploy(self, site: Path, branch: str) -> None:
        if self._credentials is None:
            raise PublishError("verify the production project before calling Wrangler")
        account, token = self._credentials
        try:
            subprocess.run(
                [
                    "wrangler",
                    "pages",
                    "deploy",
                    str(site),
                    f"--project-name={PROJECT}",
                    f"--branch={branch}",
                ],
                cwd=site.parent,
                env={**os.environ, "CLOUDFLARE_ACCOUNT_ID": account, "CLOUDFLARE_API_TOKEN": token},
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
                check=True,
                timeout=180,
            )
        except (OSError, subprocess.SubprocessError):
            raise PublishError("Wrangler did not confirm the production deployment") from None


def _package_redirect(previous: str, location: str) -> str:
    if not location.isascii() or any(ord(char) <= 32 or ord(char) == 127 for char in location):
        raise PublishError("archive redirect contains invalid URL characters")
    try:
        target = urljoin(previous, location)
        parsed = urlsplit(target)
        if (
            parsed.scheme != "https"
            or not parsed.hostname
            or parsed.username is not None
            or parsed.password is not None
            or "\\" in target
            or "#" in target
            or parsed.port == 0
        ):
            raise ValueError
    except ValueError:
        raise PublishError(
            "archive redirect must use HTTPS without user info or a fragment"
        ) from None
    return target


def _read_response(response, maximum: int, label: str) -> bytes:
    try:
        raw = response.read(maximum + 1)
    except (OSError, HTTPException):
        raise PublishError(f"could not read {label}") from None
    if len(raw) > maximum:
        raise PublishError(f"{label} exceeds its {maximum}-byte limit")
    return raw


def _measure_asset(response, entry: PackageEntry, target=None) -> None:
    try:
        measured = measure_stream(response, entry.size, target)
    except (OSError, HTTPException):
        raise PublishError(f"could not read {entry.kind} archive bytes") from None
    if measured != (entry.size, entry.sha256):
        raise PublishError(
            f"hosted {entry.kind} archive does not match the signed size and SHA-256"
        )


def _production_branch(raw: bytes) -> str:
    try:
        document = json.loads(raw)
        project = document["result"]
        branch = project["production_branch"]
        if (
            document["success"] is not True
            or project["name"] != PROJECT
            or project["subdomain"] != urlsplit(ORIGIN).hostname
            or not isinstance(branch, str)
            or not branch
            or branch.startswith("-")
            or any(ord(char) <= 32 or ord(char) == 127 for char in branch)
        ):
            raise ValueError
    except (TypeError, KeyError, ValueError):
        raise PublishError(
            "Cloudflare API did not identify the canonical production project"
        ) from None
    return branch


def _capture_live(site: UpdateSite, *, bootstrap: bool) -> dict[str, PairBytes]:
    files = {
        channel: tuple(site.read(channel, filename) for filename in OWNED_FILES)
        for channel in CHANNELS
    }
    if bootstrap:
        if any(raw is not None for pair in files.values() for raw in pair):
            raise PublishError("bootstrap requires all four live index files to return 404")
        return {}
    pairs = {}
    for channel, (raw, signature) in files.items():
        if raw is None or signature is None:
            raise PublishError(f"missing live {channel} index pair")
        pairs[channel] = raw, signature
    return pairs


def _verify_pair(
    blobs: PairBytes,
    channel: str,
    target: Sequence[TrustedKey],
    historical: Sequence[TrustedKey] | None = None,
    *,
    producer: bool = False,
) -> SignedIndex:
    try:
        return verify_index(
            *blobs, trusted_keys=target, expected_channel=channel, producer=producer
        )
    except PackageError:
        if historical is None:
            raise
    return verify_index(*blobs, trusted_keys=historical, expected_channel=channel)


def _load_staged(root: Path, keys: Sequence[TrustedKey]) -> dict[str, SignedIndex]:
    if not root.is_dir():
        raise PublishError("staged site must be a directory containing signed pairs")
    staged = {}
    for channel in CHANNELS:
        directory = root / "v1" / channel
        if directory.exists():
            staged[channel] = _verify_pair(read_pair(directory), channel, keys, producer=True)
    return staged


def _check_recovery(recovery: KeyRecovery, target: Sequence[TrustedKey]) -> None:
    if not SHA256_PATTERN.fullmatch(recovery.compromised_sha256):
        raise PublishError("compromised key fingerprint must be a lowercase SHA-256")

    def has_compromised_bytes(key: TrustedKey) -> bool:
        return hashlib.sha256(key.public_key_bytes).hexdigest() == recovery.compromised_sha256

    known_compromise = any(
        key.key_id == recovery.compromised_id and has_compromised_bytes(key)
        for key in recovery.keys
    )
    target_retains_compromise = any(
        key.key_id == recovery.compromised_id or has_compromised_bytes(key) for key in target
    )
    if target_retains_compromise or not known_compromise:
        raise PublishError(
            "the historical ring must contain the compromised key and the target must exclude "
            "its ID and fingerprint"
        )


def _by_kind(pair: SignedIndex) -> dict[str, PackageEntry]:
    return {entry.kind: entry for entry in pair.packages}


def _check_transition(previous: SignedIndex, changed: SignedIndex) -> set[str]:
    if previous.serial == MAX_SERIAL or changed.serial != previous.serial + 1:
        raise PublishError(f"{changed.channel} serial must increase by one")
    old = _by_kind(previous)
    new = _by_kind(changed)
    if previous.unknown_kinds or not old.keys() <= new.keys():
        raise PublishError(f"publication would drop packages from {changed.channel}")
    promotions = set()
    for kind, entry in new.items():
        before = old.get(kind)
        if before is not None and entry.identity == before.identity:
            continue
        if before is not None and entry.version <= before.version:
            raise PublishError(
                f"{kind} package versions must increase when package identity changes"
            )
        promotions.add(kind)
    return promotions


def _check_promotion(
    staged: SignedIndex, test: SignedIndex, promotions: set[str], *, recovery: bool
) -> None:
    test_entries = _by_kind(test)
    for entry in staged.packages:
        if entry.kind not in promotions and not recovery:
            continue
        test_entry = test_entries.get(entry.kind)
        if test_entry is None or entry.identity != test_entry.identity:
            raise PublishError(f"stable {entry.kind} must match the published test archive")


def _plan(
    staged: dict[str, SignedIndex],
    baseline: dict[str, SignedIndex],
    *,
    bootstrap: bool,
    recovery: bool,
) -> dict[str, SignedIndex]:
    if bootstrap:
        if staged.keys() != set(CHANNELS) or any(pair.serial != 1 for pair in staged.values()):
            raise PublishError("bootstrap needs signed test and stable pairs at serial 1")
        if staged["stable"].packages:
            raise PublishError("bootstrap stable index must be empty")
        return staged
    if len(staged) != 1:
        raise PublishError("stage exactly one signed channel per publication")
    changed = next(iter(staged.values()))
    promotions = _check_transition(baseline[changed.channel], changed)
    if changed.channel == "stable":
        _check_promotion(changed, baseline["test"], promotions, recovery=recovery)
    return baseline | staged


def _check_immutable_assets(indexes: Sequence[SignedIndex]) -> None:
    urls = {}
    versions = {}
    for pair in indexes:
        for entry in pair.packages:
            release_id = entry.kind, entry.version
            if versions.setdefault(release_id, entry.identity) != entry.identity:
                raise PublishError(
                    "one package version must describe identical bytes across channels"
                )
            archive_bytes = entry.size, entry.sha256
            for url in entry.urls:
                if urls.setdefault(url, archive_bytes) != archive_bytes:
                    raise PublishError(
                        "an existing archive URL cannot be remapped to different bytes"
                    )


def _check_assets(
    site: UpdateSite,
    staged: dict[str, SignedIndex],
    baseline: dict[str, SignedIndex],
    recovery_keys: Sequence[TrustedKey] | None,
) -> None:
    _check_immutable_assets([*baseline.values(), *staged.values()])
    for channel, pair in staged.items():
        previous = _by_kind(baseline[channel]) if channel in baseline else {}
        for entry in pair.packages:
            old = previous.get(entry.kind)
            already_checked = old.urls if old is not None and old.identity == entry.identity else ()
            for offset, url in enumerate(entry.urls):
                if recovery_keys is not None or url not in already_checked:
                    site.validate_asset(url, entry, recovery_keys if offset == 0 else None)


def _blobs(indexes: dict[str, SignedIndex]) -> dict[str, PairBytes]:
    return {channel: (pair.raw, pair.signature) for channel, pair in indexes.items()}


@contextmanager
def _deployment_lock() -> Iterator[None]:
    try:
        import fcntl
    except ImportError:
        raise PublishError("live publication requires a POSIX host with file locking") from None
    cache = Path.home() / ".seerah-publish"
    cache.mkdir(mode=0o700, exist_ok=True)
    with (cache / f"{PROJECT}.lock").open("a") as lock:
        try:
            fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except BlockingIOError:
            raise PublishError(
                "another publication already holds the local deployment lock"
            ) from None
        yield


def _wait_for_live(site: UpdateSite, expected: dict[str, PairBytes]) -> None:
    deadline = time.monotonic() + POLL_TIMEOUT
    while True:
        try:
            if _capture_live(site, bootstrap=False) == expected:
                return
        except PublishError:
            pass
        if time.monotonic() >= deadline:
            raise PublishError("both live pairs did not match the staged bytes before timeout")
        time.sleep(POLL_DELAY)


def _write_site(root: Path, indexes: dict[str, SignedIndex]) -> None:
    for channel, pair in indexes.items():
        write_pair(root / "v1" / channel, pair)


def _save_confirmation(destination: Path, indexes: dict[str, SignedIndex]) -> None:
    destination.parent.mkdir(parents=True, exist_ok=True)
    if os.path.lexists(destination):
        raise PublishError("confirmation directory already exists")
    with tempfile.TemporaryDirectory(
        dir=destination.parent, prefix=".seerah-confirmed-"
    ) as scratch:
        root = Path(scratch)
        _write_site(root, indexes)
        root.rename(destination)


def _deploy_transaction(
    site: UpdateSite,
    final: dict[str, SignedIndex],
    base_bytes: dict[str, PairBytes],
    *,
    bootstrap: bool,
    confirmed_site_out: Path,
) -> None:
    if os.path.lexists(confirmed_site_out):
        raise PublishError("confirmation directory already exists")
    branch = site.prepare_deploy()
    with tempfile.TemporaryDirectory(prefix="seerah-update-site-") as scratch:
        root = Path(scratch) / "site"
        _write_site(root, final)
        (root / "_headers").write_text(HEADERS, encoding="utf-8")
        if _capture_live(site, bootstrap=bootstrap) != base_bytes:
            raise PublishError("live index pairs changed after validation; prepare a new baseline")
        try:
            site.deploy(root, branch)
            # Final bytes were already verified under the appropriate ring. Exact equality
            # with both verified signatures proves the fetched pairs without re-parsing them.
            _wait_for_live(site, _blobs(final))
        except (OSError, PublishError) as exc:
            raise PublishError(f"deployment unconfirmed: {exc}") from exc
        try:
            _save_confirmation(confirmed_site_out, final)
        except (OSError, PublishError) as exc:
            raise PublishError(
                "deployment confirmed but the local publication record failed"
            ) from exc


def publish_site(
    site: UpdateSite,
    *,
    staged_site: Path,
    baseline_site: Path | None,
    public_keys: Sequence[TrustedKey],
    bootstrap: bool = False,
    recovery: KeyRecovery | None = None,
    confirmed_site_out: Path | None = None,
) -> None:
    """Validate a public deployment and deploy only when a confirmation destination is set."""
    if bootstrap == (baseline_site is not None) or (bootstrap and recovery is not None):
        raise PublishError("provide a baseline site for normal/recovery use or choose bootstrap")
    historical = None
    if recovery is not None:
        _check_recovery(recovery, public_keys)
        historical = recovery.keys
    staged = _load_staged(staged_site, public_keys)
    base_bytes = (
        {channel: read_pair(baseline_site / "v1" / channel) for channel in CHANNELS}
        if baseline_site is not None
        else {}
    )
    baseline = {
        channel: _verify_pair(pair, channel, public_keys, historical)
        for channel, pair in base_bytes.items()
    }
    final = _plan(staged, baseline, bootstrap=bootstrap, recovery=recovery is not None)
    if recovery is not None and "stable" in staged:
        # Stable may promote only after test is already served under the target key.
        _verify_pair(base_bytes["test"], "test", public_keys)
    lock = _deployment_lock() if confirmed_site_out is not None else nullcontext()
    with lock:
        if _capture_live(site, bootstrap=bootstrap) != base_bytes:
            raise PublishError("live index pairs do not match the supplied baseline")
        _check_assets(site, staged, baseline, public_keys if recovery is not None else None)
        if confirmed_site_out is not None:
            _deploy_transaction(
                site,
                final,
                base_bytes,
                bootstrap=bootstrap,
                confirmed_site_out=confirmed_site_out,
            )
