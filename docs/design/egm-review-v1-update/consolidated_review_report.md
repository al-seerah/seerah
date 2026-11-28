# Consolidated EGM review of v1 updates

**Target** — [v1 content and map updates](../v1-update-spec.md). The first review covered all 401 lines of the recovered draft on `docs/v1-update-spec`, based on `2ad6970`.

## Review coverage

| Reviewer | Status | Baseline |
| --- | --- | --- |
| Comprehension | Completed | Draft and the feature specification standard. |
| Zoom out | Completed | Requirements, engineering, open decisions, and ADRs 0003, 0007 and 0008. |
| Design | Completed | The same ADRs plus the requirements, signing runbook, and relevant implementation contracts. |
| Codebase details | Completed | The ADRs, package tooling, package installer and storage, DataStore, Gradle and release guards. |
| Implementation readiness | Completed | The requirements and ADRs, signing runbook, package installer and verifier, fixtures, Gradle and CI. |

The five reports came from independent fresh contexts in this session. The interrupted review attempts in the prior session are excluded from this table.

## What the reviewers found

The draft connects a static signed index to the existing package installer. The main breaks were in publishing and recovery. The publishing command combined offline private-key use with a network deployment, and its live checks could accept a stale site. The Android worker could also pick up a different file after the user approved a size, or download an already installed file after process death.

| Priority | Reviewers and original scope | Resolution in the revised draft |
| --- | --- | --- |
| Blocker | Zoom out, publishing, lines 224–242. One command used the private key while fetching and deploying over the network. | Separate offline `sign-index` from online `publish-site`. The online process takes signed artifacts and public keys. |
| Blocker | Comprehension, zoom out, design, readiness, publishing, lines 230–243. The first test deployment had no clear stable state. A concurrent or stale deployment could erase the other channel or pass the postcheck. | Bootstrap with a signed test pair and an empty signed stable pair. Lock publication, compare the live pairs with the expected baseline, retain unchanged bytes, and compare the post-deploy bytes with the exact staged set. |
| Blocker | Zoom out, design, codebase details, readiness, signing and verification, lines 229–243 and 298–315. Recovery could not verify the old index using the new ring. The runbook incorrectly promised that old clients could read a compatibility field before verifying the new signer. | Use historical trust for baseline comparison and temporary preservation of an unchanged channel. Test the replacement signer and archives against the revocation build on test first. Promote to stable after full Play rollout. Builds lacking the index signer report a check failure that changes no installed slot. Bring a diverged, unverifiable or exhausted baseline to the owner before deploying. |
| Blocker | All five reviewers, lines 168, 303–305 and 342–366. The draft did not pin approved bytes or explain how to reconcile death just after activation. | Persist bounded signed pairs and the approved plan per channel. Bind partial files to the archive digest and length. Verify the pinned pair on restart and reconcile with the installer before fetching again. Material changes require a new tap. |
| Blocker | Codebase details and readiness, installer, lines 257–267. The first verified manifest was checked, but the map pass could activate a second parsed manifest. | Require the second pass to match the first verified raw manifest and signature. Exercise the expected-version failure on both package kinds. |
| Major | Design, codebase details and readiness, space, lines 342–347. ZIP size does not bound the installation peak. | Limit the network precheck to the remaining archive bytes. Keep the installer's manifest-aware space check and retain the verified archive for a space retry. |
| Major | Comprehension, design, codebase details and readiness, protocol, lines 205–229 and 298–321. Python and Kotlin lacked explicit shared reader rules. | Distinguish the strict authoring schema from both readers, specify known-field rules and test signed malformed and additive input in both languages. |
| Major | Design, codebase details and readiness, promotion, lines 224–242. A matching length did not prove a released asset matched the tested archive. | Use the existing local package verifier, stream the hosted bytes for size and SHA-256, and compare stable package identities with the device-tested test index. |
| Major | Comprehension, zoom out, design and codebase details, channel and check state, lines 31, 168 and 298–326. The floor was unscoped and concurrent successes could commit in the wrong order. | Keep one configured URL and a per-channel store. Serialize acceptance and use the exact signer ID and public-key digest for the effective floor. |
| Major | All five reviewers, delivery and testing, lines 32, 119–142 and 383–390. Unlinked app builds could not validate the update module or the Android 8–13 scheduler. | Define a Hilt-enabled isolated test build, the normal and minified device commands, and separate gates for physical devices and app integration. |
| Major | Design, data restrictions, lines 323–336 and 387–390. The draft asserted OEM behavior and did not show that Data Saver and a separate per-app background setting behave alike. | Specify what the public Android API reports and keep dedicated device cases for both settings and OEM restrictions. Escalate a device that violates the accepted rule before calling the check verified. |
| Nit | Comprehension, zoom out and codebase details, scattered references and paths. | Use the existing `:core:content` contracts and DI, one fixture location, a no-backup directory and direct source links. Condense the speculative file tree and remove the suggested production cleartext switch. |

## Fresh recheck

Three additional reviewers independently checked the first revision. The design reviewer found a conflict between bootstrap and its final locked preflight, plus missing archive immutability and attempt fencing rules. The revised specification now repeats the four-404 assertion under the lock, checks the actual deployment target and archive identities, supports a stable mirror repair without a package promotion, and fences both scheduler callbacks and notification actions. It also states how to leave stable byte-identical during the first emergency deploy and test the new key in the actual revocation build before stable promotion.

The codebase and implementation readiness reviewers identified missing manifest permissions, uncertainty about the minified test host, a map recheck that ran too late, and a digest mismatch risk from regenerated ZIP compression. The revised specification makes the map manifest comparison precede extraction, defines scheduler and API gates, and uses signed fixtures based on the exact served bytes. It sets the test host binding and version assertions explicitly and lists the module, tooling and test files by phase.

A final implementation readiness reviewer checked the host phase. The publishing plan now saves the exact confirmed pairs after deployment, so key recovery can compare live files with an independent local record. The host phase now emits and tests the signed parser cases in Python. The Android phase replays those same cases in Kotlin.

This is a review of the design. Owner approval, implementation, deployment, and the Galaxy A54, Oppo A55 and MatePad device checks are pending. No published assets or live indexes were changed.
