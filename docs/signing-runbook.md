# Package Signing, Key Rotation, and Compromise Runbook

Operational runbook for generating, storing, rotating, and revoking the offline Ed25519 keys that sign Seerah `content` and `map` packages ([ADR 0007](adr/0007-content-formats-compatibility-and-signing.md), [ADR 0008](adr/0008-update-hosting-and-index.md), [ADR 0009](adr/0009-map-data-pipeline.md), [v1 map pipeline specification](design/v1-map-pipeline-spec.md)).

---

## 1. Key Format and Wire Contract

- **Algorithm:** Ed25519 (RFC 8032 pure EdDSA).
- **Private key file (`<key_id>.key.pem`):** PKCS#8 encrypted PEM, file mode `0600`, encrypted with a strong owner passphrase (`BestAvailableEncryption`). Unencrypted private keys are refused by [tools/packages](../tools/packages/README.md) and blocked from git by `detect-private-key`.
- **Public key file (`<key_id>.pub.json`):**

  ```json
  {
    "algorithm": "Ed25519",
    "key_id": "seerah-2026-01",
    "public_key_base64": "<standard padded Base64 of raw 32-byte public key>",
    "tink_variant": "NO_PREFIX"
  }
  ```

- **Google Tink Android compatibility (`tink-android`):**
  - `tink_variant: "NO_PREFIX"` corresponds to `Ed25519Parameters.Variant.NO_PREFIX` (`OutputPrefixType.RAW`): raw 32-byte public key and raw 64-byte signature (`manifest.sig`) over the exact bytes of `manifest.json`.
  - **Isolated single-key verification rule:** On Android (and in `seerah_packages.signing.verify_signature_isolated`), each trusted `(key_id, public_key_bytes)` entry in the app's trusted keyring (`1..2` keys) **must** be wrapped in its own **isolated single-key `KeysetHandle` / `PublicKeyVerify` instance**. Verify `manifest.sig` against raw `manifest.json` bytes **before** parsing `manifest.json`, record which single `verifying_key_id` succeeded, parse `manifest.json`, and assert `manifest.key_id == verifying_key_id`.

---

## 2. Generating a New Keypair (`keygen`)

Run on the owner's workstation outside any container, targeting an offline directory outside all git checkouts (for example `~/.config/seerah-keys/` on an encrypted volume, backed up to an offline encrypted USB drive):

```sh
PYTHONPATH=tools/packages/src python3 -m seerah_packages keygen \
  --key-id seerah-2026-01 \
  --out-dir ~/.config/seerah-keys
```

1. Enter and confirm a high-entropy passphrase when prompted.
2. Verify that `~/.config/seerah-keys/seerah-2026-01.key.pem` has mode `0600` and never leaves the owner's encrypted storage.
3. Wrap only the public key JSON object (`seerah-2026-01.pub.json`) inside `{"keys": [...]}` in [trusted_package_keys.json](../android/core/content/src/main/res/raw/trusted_package_keys.json) when embedding it in the Android client (before the key ceremony, Android keeps `{"keys": []}` as a fail-closed placeholder, whereas host `signing.py verify` requires 1 or 2 keys; embed real keys before shipping beta APKs).

---

## 3. Signing and Verifying a Production Map Package (`pack-map` & `verify`)

After `python3 tools/map/run.py -- build --coverage coverage` stages `map-data/dist/map-staging-<fp8>/`:

```sh
PYTHONPATH=tools/packages/src python3 -m seerah_packages pack-map \
  --staging map-data/dist/map-staging-<fp8> \
  --version 1 \
  --min-app-version 1 \
  --key ~/.config/seerah-keys/seerah-2026-01.key.pem \
  --key-id seerah-2026-01 \
  --out map-data/dist/packages
```

When publishing a new map version (`N > 1`), pass `--previous-manifest <path-to-previous-manifest.json>` so `pack-map` enforces `version > previous.version` before signing.

Verify any package against the trusted public key(s):

```sh
PYTHONPATH=tools/packages/src python3 -m seerah_packages verify \
  --package map-data/dist/packages/seerah-map-1.zip \
  --public-keys ~/.config/seerah-keys/seerah-2026-01.pub.json \
  --expected-kind map
```

---

## 4. Planned Key Rotation (`current` + `next`)

The trusted keyring holds at most **2 keys** (`current` and `next`, per [ADR 0007](adr/0007-content-formats-compatibility-and-signing.md) decision 9):

1. **Generate `next`:** Run `keygen --key-id seerah-<year>-<seq>` to create the new keypair.
2. **Ship dual-key app release:** Add `next`'s `.pub.json` alongside `current`'s `.pub.json` inside `{"keys": [...]}` in [trusted_package_keys.json](../android/core/content/src/main/res/raw/trusted_package_keys.json) (`2` keys total) and ship an app update. Continue signing packages with `current` while users update.
3. **Switch signing to `next`:** Once the minimum supported `min_app_version` includes `next`, sign new packages with `--key-id <next>`.
4. **Retire old key:** Before the subsequent app release removes the old `current` public key, confirm that both channel indexes and all packages they list verify with `next`. Apps that have yet to receive a build containing `next` cannot verify an index signed only by it.

---

## 5. Key Compromise Recovery (Emergency Revocation & Floor Reset)

If a private key (`<compromised_key_id>`) is ever leaked or suspected of compromise ([ADR 0007](adr/0007-content-formats-compatibility-and-signing.md) decision 9, [ADR 0008](adr/0008-update-hosting-and-index.md#consequences)):

1. **Generate a replacement key (`<new_key_id>`)** immediately on a clean workstation if a pre-staged `next` key is not already isolated from the compromise.
2. **Prepare clean package releases.** Rebuild the latest clean `content` and `map` packages from the approved commits. Sign each with `<new_key_id>` as the next version of its kind, passing the last published manifest to `--previous-manifest`. Upload the new assets before publishing any index. Leave all existing release assets in place. If the replacement key first ships in the emergency build, set `--min-app-version` to that build's version code.
3. **Build the emergency app update** with the replacement key and without `<compromised_key_id>`. The app ignores a stored index serial and an installed package version for the purpose of floor comparisons when their signing key ID and fingerprint are absent from its current trusted ring.
4. **Verify and publish the replacement indexes.** Use the same rollout order as [ADR 0008](adr/0008-update-hosting-and-index.md) decisions 10 and 11. Publish to `test` and test with the revocation build on the owner's devices. Wait for the required app version and revocation build to reach full Play rollout before listing the packages on `stable`. A build that has never trusted the replacement index signer reports a failed check. The failed check changes no installed slot. The [update specification](design/v1-update-spec.md#publishing-transaction) describes the proposed recovery workflow and the retained publication record it needs.

## 6. Publish test and stable indexes

Run the packaging CLI from the repository root. The app's public keyring JSON is available at `android/core/content/src/main/res/raw/trusted_package_keys.json`. Use the copy from the build that will read the index. Complete the key setup in this runbook before using that ring for production.

### Stage a signed channel offline

1. Build and verify the package ZIPs for the channel. Upload new immutable assets to the package repository's GitHub Releases. Keep old releases available.
2. For an existing site, keep both live index pairs locally in `v1/test/` and `v1/stable/`. Use the previous confirmed publication record or fetch and verify both pairs over HTTPS with `verify-index`. Pass those exact bytes as the baseline. Use the baseline serial plus one for the channel you are changing.
3. Prepare a JSON array with one object per package listed in the new channel. Include previously listed package kinds even if their archives and mirrors are unchanged. Each archive path is relative to the configuration file. Supply the immutable HTTPS release asset and any additional mirrors in download order.

   ```json
   [
     {
       "archive": "packages/seerah-content-2.zip",
       "urls": ["https://github.com/al-seerah/seerah-packages/releases/download/content-2/seerah-content-2.zip"]
     }
   ]
   ```

4. On the signing machine, create the signed pair. `sign-index` verifies a temporary snapshot of each archive and hashes that same snapshot. Allow scratch space for the largest archive.

   ```sh
   export PYTHONPATH=tools/packages/src:tools/content/src
   python3 -m seerah_packages sign-index \
     --channel test --serial 2 --packages-config release-config.json \
     --key ~/.config/seerah-keys/seerah-2026-01.key.pem \
     --key-id seerah-2026-01 --public-keys public-ring.json --out signed-site
   ```

For the first publication, sign both pairs at serial `1` into the same staging root. Put the first packages on `test` and sign `stable` with an empty array `[]`. Run publication in `--bootstrap` mode. This mode requires all four canonical paths to return HTTP 404, including on the locked pre-deploy check.

### Validate and publish

Use one POSIX workstation and one deploy path for the `seerah-updates` Pages project. Copy the signed pairs and public ring to that workstation. A normal staged root holds one changed channel. The publisher copies the other pair byte-for-byte from the validated baseline.

```sh
export PYTHONPATH=tools/packages/src:tools/content/src
python3 -m seerah_packages publish-site \
  --public-keys public-ring.json --staged-site signed-site \
  --baseline-site previous-confirmed
```

The default command performs network preflight and verifies the exact size and SHA-256 of newly listed hosted archive bytes, including new mirrors. For a stable promotion it also matches the changed package identities against the live test index. To deploy, install Wrangler and supply `CLOUDFLARE_ACCOUNT_ID` and a scoped `CLOUDFLARE_API_TOKEN` with Pages project read and deploy access. Add `--deploy --confirmed-site-out next-confirmed` to the command. Choose a new local record directory each time. Use `--bootstrap` in place of `--baseline-site` on the first deploy.

The publisher verifies the production project and branch before deployment. It locks locally, repeats the live check before deploying, and records confirmation only when all four live files exactly match the selected site. Retain each confirmed record with the testing and rollout notes. If the deploy is unconfirmed, check Cloudflare and compare the four live files with the intended staged pairs, including the unchanged channel. Keep the old receipt and the staged files until the outcome is known. If all intended files are live and verified, retain those exact pairs as the new confirmed record before preparing another index.

Test the new archive identities from the live `test` channel on the owner devices. Before listing those identities in `stable`, confirm that the required app version has reached full Play rollout. Stable mirror-only repairs can keep the same released package even if test has moved on.

### Recover a compromised index signer

Use the last locally retained confirmation as the baseline. For each recovery deploy, pass `--historical-public-keys`, `--compromised-key-id`, and `--compromised-key-sha256` containing the SHA-256 of the compromised raw 32-byte public key. Pass the revocation build's embedded public ring as `--public-keys`. The publisher rejects that ring if any entry uses the compromised key ID or public key fingerprint. The publisher checks the changed archives against that ring. Deploy test first and keep the old stable pair during device tests and rollout. Then run recovery for stable using the newly confirmed two-channel baseline. Stop for an owner decision if the retained record is missing, its live bytes differ, a required signature fails, or the serial is exhausted.
