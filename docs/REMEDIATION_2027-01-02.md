# LETHE Android — Post-audit remediation summary (2027-01-02)

**Target:** `C:\Users\noahb\Downloads\Lethe_latest` (Project_LETHE `6e623fe`), Android app `com.projectlethe.app`, `versionName 2.0.0` (versionCode 3), v2/v3 product flow.
**Input audit:** [AUDIT_LEAD_2027-01-02.md](AUDIT_LEAD_2027-01-02.md) (independent conformance & claims audit; read-only on application code).
**Purpose:** concise change log, evidence map, residual limits and reproduction steps for the fixes landed after that audit. Authoritative status: [STATUS.md](STATUS.md); commands/evidence: [TESTING.md](TESTING.md); history: [AUDIT_SUMMARY_V2.md](AUDIT_SUMMARY_V2.md).

## 1. What changed

| Area | Change | Primary evidence |
|---|---|---|
| Ring pin ceremony | **One ring read = one transfer.** `domain/CeremonyGrant` is a one-shot, synchronized grant with no restore. `LetheViewModel` consumes the complete pin (ring, TERA baseline, AOTBC, extra tap) at session start and clears the visible state with `TransferUi.withCeremonyConsumed()`. The pin stays spent on success, cancel, discard and failure. Starting also requires the phone's own ring TERA attestation since the pin (`ownAttestedSincePin`); the peer rejects a counter that has not advanced. `SingleUseChannels` and `RealSessionV2.used` prevent a session object or connection from carrying a second transfer. UI: **Ring pin used** notice and **Read the ring again** button. | `CeremonyGrantTest` 11; `RealSessionHardeningTest` 4; `UiStateTest` `consumingCeremonyClearsTheWholePinAndRequiresAFreshRead`; `OneCeremonyPerTransferInstrumentationTest` 2 (real `LetheViewModel`: pin→start consumes, cancel burns, second start refused, re-pin resets; failed handshake burns the pin and rejects reuse); `RealSessionTest` legacy reuse guard |
| In-app-only viewer | Removed `openDecryptedWith`, the `FileProvider` declaration and `res/xml/file_paths.xml`. New `ui/InAppViewer.kt` renders text, image, PDF, audio, video and hex/binary; it resolves only `cache/opened/<packageId>/` paths, offers no share/export, and text is not selectable. Viewer overlay above the app shell; closing it (or back/leave/lock/duress/delete/app start/Settings) deletes the decrypted cache copy. CoRDe auto-open now uses the viewer. | `VaultInAppOnlyTest` 2 (no FileProvider; no external file VIEW/SEND handler); `LetheViewModel.closeViewer` → `clearOpenedPackage`; `OpenOutcome` "View in Lethe" |
| Screenshot protection | `FLAG_SECURE` restored in `MainActivity` after the auditor found it disabled by a temporary QA edit. Regression test asserts the activity window flag. | `SecureWindowInstrumentationTest` 1 |
| Session hardening | Early wiping of keys/ephemerals on all paths; pre-accept GCM verification of every chunk with a discard sink before ACK/accept; `expectedPeerName` bound to the signed peer identity; TERA record commit ordering; `KeySlot` defensive copies. | `RealSessionHardeningTest` 4; `CoreProtocolTest` `verifyStagedRejectsBadGcmTagEvenWhenTheManifestMatches`; `RealSessionV2Test` |
| UI | Liquid Glass restyle. Main-UI development-phase notes removed; Developer mode and its test bench unchanged. Settings now has a concise **"Security & limits"** card with 8 bullets; Home/Transfer/Vault labels use tap telemetry/AOTBC heuristic, per-chunk key ratchet, and app-enforced not-before gate; Home footer says "Security & limits in Settings". | `SettingsScreen` `SECURITY_LIMITS` (8 items) + `Security & limits` card; HomeScreen/TransferScreen/VaultScreen copy; `docs/screenshots/` |
| Vector bundles | `.gitattributes` pins `*_vectors.json text eol=lf`; the three copies of each bundle are normalized. This fixed the baseline Windows-only `V3SelfTestTest` failure caused by CRLF. | v2 816,305 B `4e109aa6…c053ea`; v3 839,547 B `97436a83…3f44e06` |

Fixes that were already present at HEAD and re-verified by the auditor (not introduced by this pass): v3 FSKE ratchet schedule, replay-cache hardening, AOTBC hard gates + signed extra round, per-tap TERA binding, revocation/recovery, CoRDe reserved-package validation + auto-open, release issuer anchor split, release hardware/biometric policy, debug-signed release (documented limit).

## 2. Verification (current final counts)

| Check | Result |
|---|---|
| JVM unit tests | **164/164 passed**, 17 suites, 0 failures/errors/skipped |
| Instrumentation | **68/68 passed**, 14 classes, API 34 emulator `lethe_api34` (`lethe_api34(AVD) - 14`) |
| Lint | **0 errors, 14 warnings** |
| Debug APK | 23,996,082 B, SHA-256 `942FB9D20983FC304B8EC508993F3C68FF4872CC4B5B165B5FE73420E13C371B` (17:08:11 build, after the UI claims pass) |
| Release APK | 16,404,608 B, SHA-256 `EFB129FD326ABCEB34EBB28B7225DCEC5728C312238F012BA6713DA748202E28` (16:15:25 build, final rebuild after the UI claims pass) |
| Release seed scan | 0 factory-seed hits, 0 debug-test-issuer-key hits, 1 expected release-anchor hit in `classes2.dex` |
| Python v2 reference | **33/33** |
| Python v3 reference | **10/10** |
| Revocation/recovery tool | **130/130** |

APK values are the latest captured artifacts at the time of writing: the debug APK was rebuilt at **2027-01-02 17:08:11 local** after the final UI claims pass ("Security & limits" card and updated labels); the release APK was rebuilt at **2027-01-02 16:15:25 local** after the UI claims pass. Both APKs and the instrumentation APK were rebuilt after the final UI claims pass; the evidence tables above and in `final-apk-sha256.txt` / `final-release-seed-scan.txt` are the final artifacts.

## 3. Evidence map

All under `android/docs/`:

- `AUDIT_LEAD_2027-01-02_FINAL.md` — final independent re-audit addendum: PASS for the scoped final app, no remaining Blocker/High.
- `AUDIT_LEAD_2027-01-02.md` — input audit (not edited by this pass).
- `test-results/final-jvm-tests/TEST-*.xml` — 17 JVM suites (164 tests).
- `test-results/final-instrumentation/TEST-lethe_api34(AVD) - 14-_app-.xml` — merged instrumentation result (68 tests, 14 classes).
- `test-results/final-lint.txt`, `test-results/lint-debug.xml` — lint (0 errors, 14 warnings).
- `test-results/final-apk-sha256.txt` — APK sizes/hashes/build timestamps + final build note.
- `test-results/final-release-seed-scan.txt` — release seed scan.
- `test-results/v2-python-output.txt`, `final-v3-python-output.txt`, `final-revocation-test-output.txt` — 33/33, 10/10, 130/130.
- `STATUS.md`, `TESTING.md`, `CHANGELOG_V2.md`, `AUDIT_SUMMARY_V2.md` — status, commands, change log, historical audit summary.
- `TWO_PHONE_GUIDE.md` — current operator flow (one ring read = one transfer; in-app viewer).
- `TWO_PHONE_REVIEW.md` — now marked as the historical v1 review.

## 4. Residual limits (auditor §7 — not solved, do not claim as solved)

1. **No physical hardware validation:** NTAG215 ring+TERA write/read/attest/rollback, accelerometer AOTBC, NFC flows, Wi-Fi Direct group formation, two-phone transfer, StrongBox/TEE, BiometricPrompt on a real device. Emulator tests cannot cover NFC/Wi-Fi Direct/StrongBox/TEE.
2. **Demo issuer:** the debug factory seed is public test material; the release default anchor has no live private key. Release provisioning requires an operator key and the offline CLI. Release assets still contain public vector-fixture seeds.
3. **Debug-signed release:** both APKs are signed with the debug key; not a production signing chain.
4. **AOTBC remains device-reported:** hard gates and the signed extra round are real checks on signed inputs, but the sender chooses the inputs; not a relay/distance proof; weights uncalibrated.
5. **No formal verification:** Tamarin model is a draft, not parsed/proved; no game-based proofs.
6. **v1/v2 wire caveats:** v1 legacy has empty AAD, unkeyed manifest, random nonces, no FSKE, raw challenge response; v2 fixes those but is not forward-secret; v3 adds a one-way ratchet but retains `chainRoot` in the KeySlot for multi-view — not unrestricted forward secrecy.
7. **No NIST SP 800-88 / physical NAND sanitisation:** logical key invalidation in a cooperating runtime; 64-byte slot overwrite + unlink; journals/NAND/backups/already-viewed plaintext out of scope.
8. **Unsigned app-private `meta.json`:** peer-binding record is not signed; local tamper requires app compromise.
9. **Wrapped-software fallback:** debug-only, explicitly not hardware-backed; release rejects it.
10. **TERA is rollback evidence, not clone prevention:** TOFU, equal counters accepted, simultaneous clone at the current counter can pass, rewritable tag, plain SharedPreferences, identity reset clears counters; not issuer-signed.
11. **CoRDe is procedural:** primary-PIN coercion defeats it; no coercion study; static copy is explicit; deletion non-atomic; decoy exemption uses unsigned `meta.id`.
12. **Revocation is offline/opt-in:** only verifiers holding the current signed list enforce it; un-updated phones accept old rings.
13. **Time-lock is an app-enforced view gate:** the receiver holds the key before `not_before`.
14. **Multi-policy:** extra recipients are carried/signed but the session key is shared only with the pinned peer; `"*"` + concrete label is label-only.
15. **Plaintext already delivered:** the in-app viewer blocks screenshots, share/export and external viewers, but a camera can photograph the screen. The cache copy is cleared on viewer close/leave/lock/duress/delete/app start/Settings, but not on backgrounding while the viewer is open.
16. **No post-quantum cryptography, no energy/side-channel/performance baselines, no user study, no third-party review.** All reviews/audits are internal same-model AI-assisted.
17. **Test gaps:** `OneCeremonyPerTransferInstrumentationTest` covers one-pin-per-transfer at the real `LetheViewModel` layer, but there is no Compose UI end-to-end test of the visible screens or of the viewer overlay; no device test of PDF/audio/video/large-image rendering; no v3 extra-round/CoRDe-auto-open/release-hardware end-to-end device tests. See the auditor report §6.2.

## 5. How to reproduce

From `android/` (Windows):

```powershell
# JVM unit tests -> 164/164, 17 suites
.\gradlew.bat :app:testDebugUnitTest --console=plain

# Instrumentation on a connected API 34 emulator -> 68/68, 14 classes
.\gradlew.bat :app:connectedDebugAndroidTest --console=plain

# Lint -> 0 errors, 14 warnings
.\gradlew.bat :app:lintDebug --console=plain

# Build both APKs
.\gradlew.bat :app:assembleDebug :app:assembleRelease --console=plain

# Python reference and revocation checks -> 33/33, 10/10, 130/130
python tools/check_v2_reference.py
python tools/check_v3_reference.py
python tools/test_revocation.py

# Hash the APKs
Get-FileHash app\build\outputs\apk\debug\app-debug.apk,app\build\outputs\apk\release\app-release.apk -Algorithm SHA256
```

Archive refresh (after a rebuild): copy `app/build/test-results/testDebugUnitTest/TEST-*.xml` to `docs/test-results/final-jvm-tests/`, the instrumentation XML from `app/build/outputs/androidTest-results/connected/debug/` to `docs/test-results/final-instrumentation/`, `app/build/reports/lint-results-debug.txt` to `docs/test-results/final-lint.txt`, and update `final-apk-sha256.txt` plus the tables in `STATUS.md`, `TESTING.md`, this file and the READMEs. Update `final-release-seed-scan.txt` if the release APK changes.

## 6. Notes on this pass

- This summary and the documentation/evidence sync were written by the documentation/evidence role. Application source, build files and `AUDIT_LEAD_2027-01-02.md` were not edited by that role.
- The **"Security & limits"** Settings card (8 bullets) and the updated Home/Transfer/Vault labels are now in the source tree; the debug APK above was built after them, while the release APK was rebuilt at 16:15:25 after the UI claims pass. Both APKs were rebuilt and the hashes are final.
- Earlier top-level files under `docs/test-results/` are pre-fix historical captures; the `final-*` files are the current evidence.
