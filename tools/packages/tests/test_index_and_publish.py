"""Verify offline update signing and exercise publication against a simulated live site."""

import hashlib
import io
import json
import os
from contextlib import contextmanager
from dataclasses import asdict
from pathlib import Path
from urllib.error import HTTPError

import pytest
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey
from seerah_packages import archive, index, publish, signing
from seerah_packages.cli import main

CONTENT_FIXTURES = (
    Path(__file__).resolve().parents[3] / "android/core/content/src/test/resources/fixtures"
)
CREATED = "2026-01-01T00:00:00Z"


def _key(key_id):
    private = Ed25519PrivateKey.generate()
    return private, signing.TrustedKey(key_id, signing.public_key_bytes_from_private(private))


def _pair(channel, serial, key, *entries):
    private, public = key
    raw = archive.canonical_manifest_bytes(
        {
            "format": 1,
            "channel": channel,
            "serial": serial,
            "key_id": public.key_id,
            "created": CREATED,
            "packages": [asdict(entry) for entry in entries],
        }
    )
    return index.verify_index(
        raw,
        signing.sign_bytes(private, raw),
        trusted_keys=[public],
        expected_channel=channel,
        producer=True,
    )


def _entry(version, *, url=None, content=None):
    body = content if content is not None else f"archive {version}".encode()
    return index.PackageEntry(
        "content",
        version,
        1,
        len(body),
        hashlib.sha256(body).hexdigest(),
        (url or f"https://releases.example/content-{version}.zip",),
    ), body


def _site_files(root, *pairs):
    for signed in pairs:
        index.write_pair(root / "v1" / signed.channel, signed)
    return root


class FakeSite:
    def __init__(self, *pairs):
        self.live = {}
        for pair in pairs:
            self._set(pair.channel, pair.raw, pair.signature)
        self.assets = {}
        self.asset_checks = []
        self.deploys = []
        self.before_deploy = lambda: None
        self.update_live = True

    def _set(self, channel, raw, signature):
        self.live[channel, "index.json"] = raw
        self.live[channel, "index.sig"] = signature

    def read(self, channel, filename):
        return self.live.get((channel, filename))

    def validate_asset(self, url, entry, package_keys):
        self.asset_checks.append((url, package_keys))
        publish._measure_asset(io.BytesIO(self.assets[url]), entry)

    def prepare_deploy(self):
        self.before_deploy()
        return "production"

    def deploy(self, site, branch):
        assert (site / "_headers").read_text(encoding="utf-8") == publish.HEADERS
        assert sorted(p.name for p in site.iterdir()) == ["_headers", "v1"]
        pairs = {channel: index.read_pair(site / "v1" / channel) for channel in index.CHANNELS}
        self.deploys.append((branch, pairs))
        if self.update_live:
            for channel, (raw, signature) in pairs.items():
                self._set(channel, raw, signature)


@pytest.fixture
def key():
    return _key("fixture-2026")


@pytest.fixture
def local_lock(tmp_path, monkeypatch):
    monkeypatch.setattr(publish.Path, "home", lambda: tmp_path)


def test_sign_index_cli_and_verify(tmp_path, capsys):
    key_id = "index-signing-test"
    private_path, public_path = signing.generate_keypair(key_id, tmp_path / "keys", b"test-only")
    # Use the same trust ring for archives and index as a planned dual-key rotation.
    fixture_ring = json.loads((CONTENT_FIXTURES / "trusted-keys.json").read_bytes())
    ring = tmp_path / "ring.json"
    ring.write_text(
        json.dumps({"keys": [*fixture_ring["keys"], json.loads(public_path.read_bytes())]})
    )
    original = CONTENT_FIXTURES / "valid-content-v1.zip"
    config = tmp_path / "packages.json"
    config.write_text(
        json.dumps(
            [
                {
                    "archive": os.path.relpath(original, tmp_path),
                    "urls": ["https://releases.example/content.zip"],
                }
            ]
        )
    )
    phrase = tmp_path / "passphrase"
    phrase.write_bytes(b"test-only\n")
    out = tmp_path / "signed"
    with phrase.open("rb") as stream:
        assert (
            main(
                [
                    "sign-index",
                    "--key",
                    str(private_path),
                    "--key-id",
                    key_id,
                    "--public-keys",
                    str(ring),
                    "--packages-config",
                    str(config),
                    "--out",
                    str(out),
                    "--channel",
                    "test",
                    "--serial",
                    "3",
                    "--created",
                    CREATED,
                    "--passphrase-fd",
                    str(stream.fileno()),
                ]
            )
            == 0
        )
    channel = out / "v1/test"
    raw, signature = index.read_pair(channel)
    assert len(signature) == 64
    document = json.loads(raw)
    assert document["packages"][0]["sha256"] == hashlib.sha256(original.read_bytes()).hexdigest()
    assert document["packages"][0]["size"] == original.stat().st_size
    args = [
        "verify-index",
        "--index",
        str(channel / "index.json"),
        "--sig",
        str(channel / "index.sig"),
        "--public-keys",
        str(ring),
    ]
    assert main([*args, "--expected-channel", "test", "--min-serial", "3"]) == 0
    assert main([*args, "--expected-channel", "test", "--min-serial", "4"]) == 1
    assert main([*args, "--expected-channel", "stable"]) == 1
    (channel / "index.json").write_bytes(b"invalid UTF-8 \xff")
    assert main([*args, "--expected-channel", "test"]) == 1
    assert "index.sig failed Ed25519 verification" in capsys.readouterr().err


def test_signer_refuses_invalid_local_archive(tmp_path, key):
    (tmp_path / "invalid.zip").write_bytes(b"not an archive")
    config = tmp_path / "packages.json"
    config.write_text('[{"archive":"invalid.zip","urls":["https://releases.example/archive.zip"]}]')
    with pytest.raises(archive.PackageError):
        index.create_index(
            config,
            channel="test",
            serial=1,
            key_id=key[1].key_id,
            private_key=key[0],
            trusted_keys=[key[1]],
        )


def test_reader_accepts_future_fields_and_producer_refuses_them(key):
    pair = _pair("test", 1, key)
    raw = pair.raw.replace(b'"serial": 1', b'"future": {"key": null}, "serial": 1')
    signature = signing.sign_bytes(key[0], raw)
    kwargs = {"trusted_keys": [key[1]], "expected_channel": "test"}
    assert index.verify_index(raw, signature, **kwargs).serial == 1
    with pytest.raises(index.UpdateIndexError, match="Additional properties"):
        index.verify_index(raw, signature, producer=True, **kwargs)


def test_bootstrap_deploys_both_pairs_and_retains_exact_confirmation(tmp_path, key, local_lock):
    content, body = _entry(1)
    test = _pair("test", 1, key, content)
    stable = _pair("stable", 1, key)
    stage = _site_files(tmp_path / "signed", test, stable)
    confirmed = tmp_path / "receipt"
    site = FakeSite()
    site.assets[content.urls[0]] = body
    publish.publish_site(
        site,
        staged_site=stage,
        baseline_site=None,
        public_keys=[key[1]],
        bootstrap=True,
        confirmed_site_out=confirmed,
    )
    assert site.deploys == [
        (
            "production",
            {
                "test": (test.raw, test.signature),
                "stable": (stable.raw, stable.signature),
            },
        )
    ]
    assert index.read_pair(confirmed / "v1/stable") == (stable.raw, stable.signature)


def test_bootstrap_rechecks_absence_under_lock(tmp_path, key, local_lock):
    stage = _site_files(tmp_path / "signed", _pair("test", 1, key), _pair("stable", 1, key))
    site = FakeSite()
    site.before_deploy = lambda: site.live.update({("test", "index.json"): b"appeared"})
    with pytest.raises(publish.PublishError, match="all four.*404"):
        publish.publish_site(
            site,
            staged_site=stage,
            baseline_site=None,
            public_keys=[key[1]],
            bootstrap=True,
            confirmed_site_out=tmp_path / "receipt",
        )
    assert site.deploys == []


def test_pending_concurrent_deploy_fails_before_mutation(tmp_path, key, local_lock):
    stage = _site_files(tmp_path / "signed", _pair("test", 1, key), _pair("stable", 1, key))
    site = FakeSite()
    with publish._deployment_lock(), pytest.raises(publish.PublishError, match="deployment lock"):
        publish.publish_site(
            site,
            staged_site=stage,
            baseline_site=None,
            public_keys=[key[1]],
            bootstrap=True,
            confirmed_site_out=tmp_path / "receipt",
        )
    assert site.deploys == []


def test_test_deploy_preserves_stable_and_rejects_stale_live_cdn(
    tmp_path,
    monkeypatch,
    key,
    local_lock,
):
    v1, _ = _entry(1)
    v2, body = _entry(2)
    test, stable = (_pair(channel, 2, key, v1) for channel in index.CHANNELS)
    updated = _pair("test", 3, key, v2)
    base = _site_files(tmp_path / "base", test, stable)
    stage = _site_files(tmp_path / "stage", updated)
    site = FakeSite(test, stable)
    site.assets[v2.urls[0]] = body
    site.update_live = False
    monkeypatch.setattr(publish, "POLL_TIMEOUT", 0)
    with pytest.raises(publish.PublishError, match="unconfirmed"):
        publish.publish_site(
            site,
            staged_site=stage,
            baseline_site=base,
            public_keys=[key[1]],
            confirmed_site_out=tmp_path / "receipt",
        )
    assert site.deploys[0][1]["stable"] == (stable.raw, stable.signature)
    assert not (tmp_path / "receipt").exists()


@pytest.mark.parametrize("partial", [False, True])
def test_preflight_rejects_stale_or_partial_baseline(tmp_path, key, partial):
    test, stable = (_pair(channel, 2, key) for channel in index.CHANNELS)
    base = _site_files(tmp_path / "base", test, stable)
    stage = _site_files(tmp_path / "stage", _pair("test", 3, key))
    site = FakeSite(_pair("test", 3, key), stable)
    if partial:
        del site.live["stable", "index.sig"]
    with pytest.raises(publish.PublishError, match="missing live stable|do not match"):
        publish.publish_site(site, staged_site=stage, baseline_site=base, public_keys=[key[1]])


def test_stable_can_promote_only_live_test_bytes(tmp_path, key):
    v1, _ = _entry(1)
    v2, _ = _entry(2)
    test = _pair("test", 2, key, v1)
    stable = _pair("stable", 1, key)
    base = _site_files(tmp_path / "base", test, stable)
    stage = _site_files(tmp_path / "stage", _pair("stable", 2, key, v2))
    site = FakeSite(test, stable)
    with pytest.raises(publish.PublishError, match="must match the published test archive"):
        publish.publish_site(site, staged_site=stage, baseline_site=base, public_keys=[key[1]])


def test_stable_promotion_rechecks_remote_digest(tmp_path, key):
    package, body = _entry(1)
    test = _pair("test", 2, key, package)
    stable = _pair("stable", 1, key)
    base = _site_files(tmp_path / "base", test, stable)
    stage = _site_files(tmp_path / "stage", _pair("stable", 2, key, package))
    site = FakeSite(test, stable)
    site.assets[package.urls[0]] = b"x" * len(body)
    with pytest.raises(publish.PublishError, match="SHA-256"):
        publish.publish_site(site, staged_site=stage, baseline_site=base, public_keys=[key[1]])
    site.assets[package.urls[0]] = body
    publish.publish_site(site, staged_site=stage, baseline_site=base, public_keys=[key[1]])
    assert site.deploys == []


def test_stable_mirror_repair_is_independent_of_newer_test(tmp_path, key):
    stable_v1, body = _entry(1)
    test_v2, _ = _entry(2)
    new_mirror, _ = _entry(1, url="https://mirror.example/content.zip")
    test = _pair("test", 2, key, test_v2)
    stable = _pair("stable", 1, key, stable_v1)
    base = _site_files(tmp_path / "base", test, stable)
    stage = _site_files(tmp_path / "stage", _pair("stable", 2, key, new_mirror))
    site = FakeSite(test, stable)
    site.assets[new_mirror.urls[0]] = body
    publish.publish_site(site, staged_site=stage, baseline_site=base, public_keys=[key[1]])
    assert site.asset_checks == [(new_mirror.urls[0], None)]


@pytest.mark.parametrize("case", ["reuse-url", "same-version", "missing-kind", "skip-serial"])
def test_refuses_to_rewrite_history(tmp_path, key, case):
    previous, _ = _entry(1)
    test, stable = (_pair(channel, 2, key, previous) for channel in index.CHANNELS)
    base = _site_files(tmp_path / "base", test, stable)
    if case == "reuse-url":
        replacement, _ = _entry(2, url=previous.urls[0])
    else:
        replacement, _ = _entry(1, content=b"changed bytes")
    entries = () if case == "missing-kind" else (replacement,)
    serial = 4 if case == "skip-serial" else 3
    stage = _site_files(tmp_path / "stage", _pair("test", serial, key, *entries))
    with pytest.raises(publish.PublishError, match="remapped|versions|drop|serial"):
        publish.publish_site(
            FakeSite(test, stable),
            staged_site=stage,
            baseline_site=base,
            public_keys=[key[1]],
        )


def test_planned_rotation_keeps_historical_stable_under_overlapping_ring(tmp_path, key):
    next_key = _key("next-2026")
    test, stable = (_pair(channel, 1, key) for channel in index.CHANNELS)
    base = _site_files(tmp_path / "base", test, stable)
    stage = _site_files(tmp_path / "stage", _pair("test", 2, next_key))
    publish.publish_site(
        FakeSite(test, stable),
        staged_site=stage,
        baseline_site=base,
        public_keys=[key[1], next_key[1]],
    )


def test_recovery_publishes_test_then_stable_with_revocation_ring(tmp_path, key, local_lock):
    next_key = _key("emergency-2026")
    previous, _ = _entry(1)
    repaired, body = _entry(2)
    test, stable = (_pair(channel, 1, key, previous) for channel in index.CHANNELS)
    base = _site_files(tmp_path / "last-confirmed", test, stable)
    staged_test = _site_files(tmp_path / "test-stage", _pair("test", 2, next_key, repaired))
    staged_stable = _site_files(tmp_path / "stable-stage", _pair("stable", 2, next_key, repaired))
    site = FakeSite(test, stable)
    site.assets[repaired.urls[0]] = body
    recovery = publish.KeyRecovery(
        [key[1]], key[1].key_id, hashlib.sha256(key[1].public_key_bytes).hexdigest()
    )
    args = {"public_keys": [next_key[1]], "recovery": recovery}
    with pytest.raises(archive.PackageError):
        publish.publish_site(site, staged_site=staged_stable, baseline_site=base, **args)
    intermediate = tmp_path / "test-confirmed"
    publish.publish_site(
        site,
        staged_site=staged_test,
        baseline_site=base,
        confirmed_site_out=intermediate,
        **args,
    )
    assert index.read_pair(intermediate / "v1/stable") == (stable.raw, stable.signature)
    publish.publish_site(
        site,
        staged_site=staged_stable,
        baseline_site=intermediate,
        confirmed_site_out=tmp_path / "stable-confirmed",
        **args,
    )
    assert len(site.deploys) == 2
    assert site.asset_checks == [(repaired.urls[0], [next_key[1]])] * 2


@pytest.mark.parametrize("location", ["http://mirror.example/a", "https://user@mirror.example/a"])
def test_archive_transport_rejects_unsafe_redirects(location, monkeypatch):
    class Opener:
        def open(self, request, timeout):
            raise HTTPError(request.full_url, 302, "redirect", {"Location": location}, None)

    site = publish.PagesSite()
    monkeypatch.setattr(site, "_opener", Opener())
    entry, _ = _entry(1)
    with pytest.raises(publish.PublishError, match="redirect must use HTTPS"):
        site.validate_asset(entry.urls[0], entry, None)


def test_recovery_checks_the_actual_hosted_package_signature(monkeypatch, key):
    archive_path = CONTENT_FIXTURES / "valid-content-v1.zip"
    entry, body = _entry(1, content=archive_path.read_bytes())
    site = publish.PagesSite()

    @contextmanager
    def response(url, *, mirrors):
        assert mirrors and url == entry.urls[0]
        yield io.BytesIO(body)

    monkeypatch.setattr(site, "_response", response)
    site.validate_asset(
        entry.urls[0], entry, signing.load_trusted_keys(CONTENT_FIXTURES / "trusted-keys.json")
    )
    with pytest.raises(archive.PackageError, match="signature verification"):
        site.validate_asset(entry.urls[0], entry, [key[1]])


def test_recovery_rejects_compromised_public_bytes_under_a_new_id(key):
    trusted_key = key[1]
    renamed = signing.TrustedKey("renamed", trusted_key.public_key_bytes)
    recovery = publish.KeyRecovery(
        [trusted_key], trusted_key.key_id, hashlib.sha256(trusted_key.public_key_bytes).hexdigest()
    )
    with pytest.raises(publish.PublishError, match="target must exclude"):
        publish._check_recovery(recovery, [renamed])


def test_recovery_rejects_fresh_public_bytes_under_the_compromised_id(key):
    trusted_key = key[1]
    replacement = _key(trusted_key.key_id)[1]
    assert replacement.public_key_bytes != trusted_key.public_key_bytes
    recovery = publish.KeyRecovery(
        [trusted_key], trusted_key.key_id, hashlib.sha256(trusted_key.public_key_bytes).hexdigest()
    )
    with pytest.raises(publish.PublishError, match="target must exclude"):
        publish._check_recovery(recovery, [replacement])


def test_cloudflare_adapter_checks_and_uses_actual_production_branch(monkeypatch, tmp_path):
    site = publish.PagesSite()
    monkeypatch.setenv("CLOUDFLARE_ACCOUNT_ID", "a" * 32)
    monkeypatch.setenv("CLOUDFLARE_API_TOKEN", "test-token")
    project = {"name": publish.PROJECT, "subdomain": "wrong.pages.dev", "production_branch": "prod"}
    calls = []

    @contextmanager
    def response(url, *, headers):
        assert "/accounts/" + "a" * 32 + "/pages/projects/seerah-updates" in url
        assert headers == {"Authorization": "Bearer test-token"}
        yield io.BytesIO(json.dumps({"success": True, "result": project}).encode())

    def run(args, **kwargs):
        calls.append(args)
        assert kwargs["env"]["CLOUDFLARE_ACCOUNT_ID"] == "a" * 32

    monkeypatch.setattr(site, "_response", response)
    monkeypatch.setattr(publish.subprocess, "run", run)
    with pytest.raises(publish.PublishError, match="canonical production project"):
        site.prepare_deploy()
    project["subdomain"] = "seerah-updates.pages.dev"
    site.deploy(tmp_path / "site", site.prepare_deploy())
    assert calls[0][-2:] == ["--project-name=seerah-updates", "--branch=prod"]


def test_pages_site_sends_explicit_user_agent(monkeypatch):
    seen = []

    class Opener:
        def open(self, request, timeout):
            seen.append(request)
            raise HTTPError(request.full_url, 404, "not found", {}, None)

    site = publish.PagesSite()
    monkeypatch.setattr(site, "_opener", Opener())
    assert site.read("test", "index.json") is None
    assert len(seen) == 1
    assert seen[0].get_header("User-agent") == publish.USER_AGENT
    assert seen[0].get_header("Accept-encoding") == "identity"
