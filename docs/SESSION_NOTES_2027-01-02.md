# LETHE Android — Session Notes, Findings and Handover

**Date:** 2027-01-02 (Asia/Calcutta)
**Author:** Lead agent (orchestrated session)
**Final app tree:** `C:\Users\noahb\Downloads\Lethe_latest\android`
**Target repo:** https://github.com/NoahxCS/Lethe-Android-App
**App:** `com.projectlethe.app`, `versionName 2.0.0`, `versionCode 3`, v2/v3 product flow
**Source of truth:** `The-Peacemaker/Project_LETHE` at `6e623fe` (2 Jan 2027), plus the
post-audit remediation working tree described here.

---

## 0. TL;DR

- The app in `C:\Users\noahb\Downloads\Lethe` was the **outdated v0.2.0-poc** app
  (`com.noahx.lethe`). The user pointed at the newer
  `The-Peacemaker/Project_LETHE` repo, which is now a Kotlin v2/v3 app
  (`com.projectlethe.app`). All work was done against that latest tree, cloned to
  `C:\Users\noahb\Downloads\Lethe_latest`.
- The latest app is a **v2/v3 successor**, not the paper's v1 wire artifact. The
  paper's claimed mechanisms are implemented (in a stronger composition); the
  product does not reproduce the v1 bytes. The v1 core/tests remain for
  reference and still pass 15/15 + 15/15.
- Both user-reported defects were reproducible in the latest HEAD and are fixed:
  1. **One ceremony/ring pin = one file transfer.** The pin is consumed at
     session start; success/cancel/failure/discard burn it; a fresh NFC read is
     required for another transfer. The own-ring TERA attestation gate is also
     enforced.
  2. **Files open only inside LETHE.** `openDecryptedWith`, the FileProvider,
     `file_paths.xml` and external file intents are removed. A new in-app viewer
     renders text/image/PDF/audio/video/hex; closing it deletes the decrypted
     cache copy.
- The whole app was restyled in an Apple Liquid Glass direction; main-UI
  development-phase notes were removed while Developer mode is unchanged. A
  concise product-level **"Security & limits"** card was kept in Settings
  because removing every limit would overclaim.
- Final verification: **164/164 JVM tests, 68/68 instrumentation tests on API 34,
  lint 0 errors/14 warnings, Python v2 33/33, v3 10/10, revocation 130/130**.
  Release seed scan: 0 factory-seed hits, 0 debug-test-issuer hits, 1 expected
  release-anchor hit.
- Independent audit: original report `docs/AUDIT_LEAD_2027-01-02.md`; final
  re-audit addendum `docs/AUDIT_LEAD_2027-01-02_FINAL.md` = **PASS for the
  scoped final app, no remaining Blocker or High**.
- The final app, docs, evidence, tests and this note are pushed to
  `https://github.com/NoahxCS/Lethe-Android-App`; release tag `v2.0.0` carries
  the debug and release APKs.

---

## 1. Source of truth and where things are

| Item | Location |
|---|---|
| Latest upstream source | `https://github.com/The-Peacemaker/Project_LETHE` @ `6e623fe` (2 Jan 2027) |
| Cloned latest repo (working tree) | `C:\Users\noahb\Downloads\Lethe_latest` |
| Final Android app | `C:\Users\noahb\Downloads\Lethe_latest\android` |
| Target GitHub repo | `https://github.com/NoahxCS/Lethe-Android-App` |
| Old/outdated workspace | `C:\Users\noahb\Downloads\Lethe` (v0.2.0-poc; its tracked contents are replaced by the latest app when the target repo is updated) |
| Final APKs | `android/app/build/outputs/apk/debug/app-debug.apk`, `android/app/build/outputs/apk/release/app-release.apk` |
| Audit reports | `android/docs/AUDIT_LEAD_2027-01-02.md` (snapshot), `android/docs/AUDIT_LEAD_2027-01-02_FINAL.md` (PASS addendum) |
| Remediation log | `android/docs/REMEDIATION_2027-01-02.md` |
| Status / limits | `android/docs/STATUS.md` |
| Testing / evidence | `android/docs/TESTING.md`, `android/docs/test-results/` |
| v2 protocol | `android/docs/PROTOCOL_V2.md` |
| v3 protocol addendum | `android/docs/PROTOCOL_V3.md` |
| Security / threat model | `android/docs/SECURITY_V2.md`, `android/docs/THREAT_MODEL_V2.md` |
| Architecture | `android/docs/ARCHITECTURE_V2.md` |
| Screens | `android/docs/screenshots/` (new set; v1 screenshots under `v1-legacy/`) |
| Handover notes | this file (copied to `android/docs/SESSION_NOTES_2027-01-02.md`) |

The old workspace's tracked app was replaced in the target repo. The old local
`_reference`, `_upstream` and `_tools` folders are not part of the target repo;
they are research/build scratch from the old project and can be ignored.

---

## 2. User requests (this session)

1. Check whether the latest app does everything the paper claims without failing
   or oversights.
2. Fix: after the first ceremony, going Home and re-entering file sharing must
   not allow another transfer without re-authentication. One ceremony = one file
   transfer only.
3. Fix: a transferred file must be viewable only inside the app, not opened in
   external apps.
4. Use an Apple Liquid Glass theme for the whole app; polished, refined,
   billion-dollar-company feel.
5. Remove development-phase notes; leave Developer mode as it is.
6. Orchestrate multiple agents with assigned roles, keep finding/fixing problems
   until claims are matched and settled.
7. Save notes/findings/done/not-done/drawbacks to the working folder.
8. Push the app to and update `https://github.com/NoahxCS/Lethe-Android-App`.

---

## 3. Findings (confirmed defects, oversights, and audit findings)

### 3.1 One ceremony / ring pin could be reused (user-reported — real)

**Latest HEAD evidence:** `TransferUi.peerRing` (plus TERA/AOTBC pin fields) was
kept in the ViewModel across navigation, `cancelTransfer()`, `discardReceived()`
and `resetLinkUi()`. After the first transfer, going Home and returning to the
Transfer screen still had the pinned peer ring, so another file could be sent
without a fresh ring tap. `RealSessionV2` re-ran Tap1/Tap2 with fresh ephemeral
keys, but the OOB ring pin/ceremony was not consumed.

**Fix:**
- New `domain/CeremonyGrant` (pure, synchronized, one-shot, no restore).
- `TransferUi.withCeremonyConsumed()` clears the ring, TERA baseline, AOTBC,
  extra-tap fields and own-attestation flag and sets `pinConsumed = true`.
- `LetheViewModel` consumes the complete snapshot at session start (before any
  link/key work); success, cancel, discard and failure all leave it spent.
- Starting also requires `ownAttestedSincePin` (own-ring TERA counter advanced
  since the peer pin), because the peer rejects a non-advancing counter.
- `SingleUseChannels` (one transfer per connection) and `RealSessionV2.used`
  (one transfer per session object) stop reuse at the transport layer.
- UI: "Ring pin used" notice, primary "Read the ring again" button, and
  "Start another transfer" text noting a fresh ring read is required.

**Tests:** `CeremonyGrantTest` (11), `UiStateTest`
`consumingCeremonyClearsTheWholePinAndRequiresAFreshRead`, `RealSessionHardeningTest`
(4), and `OneCeremonyPerTransferInstrumentationTest` (2, real `LetheViewModel`:
attestation gate does not spend the pin; start consumes it; cancel burns it;
second start refused; re-pin resets; failed handshake burns it). The ViewModel
test is order-independent via `ensureUsableDebugDevice()` (repairs the ring or
resets the debug identity after other tests rotate it).

### 3.2 External file opening (user-reported — real)

**Latest HEAD evidence:** `openDecryptedWith` in `ui/UiFormat.kt` built a
FileProvider URI and launched `Intent.ACTION_VIEW` + chooser; `VaultScreen`
called it from `ViewOutcomeCard`; manifest declared a `FileProvider`; `file_paths.xml`
exposed `cache/opened/`. The decrypted cache copy also remained until manual
clear.

**Fix:**
- Deleted `openDecryptedWith`; removed `FileProvider` from the manifest and
  deleted `res/xml/file_paths.xml`.
- New `ui/InAppViewer.kt`: `ViewerUi` + `InAppViewer`; renders text/JSON/XML/
  CSV/MD/log, images (sampled, zoom/pan), PDF via `PdfRenderer`, audio via
  `MediaPlayer`, video via `VideoView`, and a bounded hex/metadata fallback.
  No WebView, no share/export, no clipboard copy-out; path resolution is
  restricted to `cache/opened/<packageId>/`.
- Viewer is an overlay above the Scaffold; Back closes it first; `closeViewer`
  clears the outcome and calls `VaultStoreV2.clearOpenedPackage(packageId)`.
- CoRDe duress auto-open now lands in the in-app viewer.
- `FLAG_SECURE` is set in `MainActivity` (screenshots/recording blocked) and has
  a regression test. Settings copy says files open only in LETHE's in-app
  viewer; the cache copy is deleted on viewer close, lock/duress, delete, app
  start and Settings clear; a camera can still photograph the screen.

**Tests:** `VaultInAppOnlyTest` (2: no FileProvider authority; LETHE is not a
handler for external file VIEW/SEND), `SecureWindowInstrumentationTest` (1).

### 3.3 Latest repo failed one of its own JVM tests at baseline

`V3SelfTestTest.v2VectorHashUnchangedAndV3VectorHashDeterministic` failed on
Windows because `.gitattributes` used `* text=auto`, so `lethe_v*_vectors.json`
was checked out CRLF (816,488 B) instead of the LF bytes whose SHA-256 is
hard-coded (816,305 B). **Fix:** added `*_vectors.json text eol=lf` to
`android/.gitattributes` and normalized all nine vector copies to LF. v2 SHA-256
`4e109aa6156e6f3133a962836d48890d87c43d651331a6c86c1a743079c053ea`,
v3 `97436a83ea42f1cc0b5156b0eb16a77aa2e7975ecf53d74b4c4a9a6243f44e06`.
This is a real cross-platform reproducibility bug in the latest repo.

### 3.4 Session / key lifecycle gaps

The latest session engine had avoidable key/ephemeral lifetimes on early
exceptions. **Fixed by session-security:**
- `RealSessionV2` sender aborts/wipes the handshake ephemeral on every
  send/receive/extra-round failure; receiver wipes derived keys on Tap2/extra
  failure; `LetheDeviceV2.abortHandshake()` clears pending-extra state and wipes
  the ephemeral; pending-extra TERA commit happens only after key derivation.
- Legacy v1 `RealSession` got the same single-use/channel guard, expected-peer
  name warning and pre-accept GCM verification via `FileTransfer.verifyStaged`.
- `KeySlot.load` and `SealedKeySlotStore.persist` wipe transient raw-key copies.
- Pre-accept GCM verification is present and tested (a malformed flight cannot
  burn the receiver's only view); replay memory is persisted for both roles;
  TERA counter monotonic/pinned checks and the AOTBC extra round are in place.

### 3.5 `FLAG_SECURE` regression (found by the auditor)

During visual QA a temporary debug build disabled `FLAG_SECURE` for screenshot
capture. The independent auditor caught the `TEMP QA` comment and the
contradiction with Settings copy. **Fix:** restored
`window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)`, removed the TEMP QA
marker and duplicate comment, added `SecureWindowInstrumentationTest`, rebuilt
both APKs, and re-ran the tests. The delivered source has the flag set.

### 3.6 Claims/transparency after the restyle

The auditor's C-1/C-2 findings: removing every honest-limit surface from the
main UI would overclaim, and labels like "proximity", "FSKE ratchet" and
"time-lock · decryption is refused" overstated AOTBC, FSKE and the not-before
gate. **Fix:**
- Settings has a non-Developer **"Security & limits"** card with 8 bullets:
  research build/not formally verified; AOTBC is device-reported heuristic;
  TERA is not clone prevention; v3 chain root retained for multi-view;
  not-before is an app-enforced gate and the receiver already holds the key;
  CoRDe is procedural; hardware untested + public debug issuer + debug-signed
  release; key destruction is not NAND sanitisation and the screen can be
  photographed.
- Home/Transfer/Vault labels now say "tap telemetry (AOTBC) heuristic, not a
  relay or distance proof", "per-chunk key ratchet" (with chain-root caveat in
  the card), and "app-enforced not-before gate". Home footer points to
  "Security & limits in Settings".
- Developer mode and its test bench are unchanged.

**Decision:** the card is a product-level safety/claims disclosure, not a
development-phase note. If the user wants zero limits in the UI, that is a
deliberate tradeoff to revisit; the auditor recommended keeping it.

### 3.7 Stale docs/evidence

The latest repo's docs carried pre-v3/pre-fix statements (no ratchet, CoRDe not
auto-open, no FLAG_SECURE, FileProvider/external viewer, decrypted cache remains,
release pins the test key, no recovery, DEFAULT_AOTBC) and old counts
(146/63). **Fix:** updated READMEs, STATUS, TESTING, CHANGELOG, TWO_PHONE_GUIDE,
TWO_PHONE_REVIEW (historical v1 banner), AUDIT_SUMMARY, SECURITY_V2,
THREAT_MODEL_V2, ARCHITECTURE_V2, PROTOCOL_V2, HARDWARE_TEST_GUIDE,
EVALUATION_PLAN_V2, PATENT_DISCLOSURE_V2; added `PROTOCOL_V3.md` (normative v3
addendum), `REMEDIATION_2027-01-02.md`, `AUDIT_LEAD_2027-01-02.md` and the
`AUDIT_LEAD_2027-01-02_FINAL.md` PASS addendum; added historical banners to the
v1 docs and old audit reports; archived JVM/instrumentation XML, lint, APK
hashes and release seed scan under `docs/test-results/`.

### 3.8 Test coverage gaps (closed vs still disclosed)

- **Closed:** one-pin lifecycle at grant/state/session/ViewModel layers;
  `FLAG_SECURE`; manifest-level in-app-only; release seed scan; vector hash.
- **Still disclosed:** no full Compose UI test of Home→Transfer→DONE→second
  attempt; no Compose test that drives the in-app viewer overlay; viewer media
  paths (PDF/audio/video/large images) are not device-tested; no physical
  NFC/Wi-Fi Direct/TEE/StrongBox/BiometricPrompt run; no two-phone hardware
  run; no Tamarin/formal proof.

---

## 4. What was done (change summary)

### App behavior
- One-shot `CeremonyGrant` + `withCeremonyConsumed` + ViewModel integration +
  own-TERA gate + `SingleUseChannels`/session guard.
- In-app-only `InAppViewer`; removed FileProvider/openDecryptedWith/file_paths;
  viewer-close cache deletion; CoRDe auto-open into the viewer.
- `FLAG_SECURE` restored + regression test.
- Session hardening (key/ephemeral wipe, pre-accept GCM, expectedPeerName, TERA
  commit ordering, KeySlot copies).
- Vector LF normalization.

### UI
- Apple Liquid Glass theme: graphite/navy aurora backdrop, frosted glass panels,
  specular borders, floating glass navigation, clean system sans typography,
  pill buttons, new launcher icon, edge-to-edge.
- Restyled Home, Transfer, Vault/Package, Device & ring, NFC, Settings,
  Developer (theme only), InAppViewer.
- Removed main-UI dev-phase notes (POC/claim-ledger/research banners/test
  counts/emulator notes); kept Developer mode intact.
- Added Settings "Security & limits" card and corrected overstrong labels.

### Tests and evidence
- New JVM: `CeremonyGrantTest` (11), `RealSessionHardeningTest` (4), new
  `UiStateTest` case, new `CoreProtocolTest` `verifyStaged` case.
- New instrumentation: `VaultInAppOnlyTest` (2),
  `OneCeremonyPerTransferInstrumentationTest` (2),
  `SecureWindowInstrumentationTest` (1).
- Evidence archived under `docs/test-results/`:
  `final-jvm-tests/` (17 XML files), `final-instrumentation/` (68 tests),
  `final-lint.txt`, `final-apk-sha256.txt`, `final-release-seed-scan.txt`.
- Python reference checks re-run: v2 33/33, v3 10/10, revocation 130/130.

### Documentation
- `STATUS.md`: new 2027-01-02 post-audit remediation section, current
  implemented-vs-limits table, residual limits, final counts/hashes.
- `TESTING.md`: current commands/counts/suites, new tests, evidence map.
- `REMEDIATION_2027-01-02.md`: change log, evidence map, residual limits.
- `PROTOCOL_V3.md`: normative v3 addendum (FSKE ratchet schedule, AOTBC extra
  round, per-tap TERA, revocation, release policy, app-layer controls).
- `SECURITY_V2.md` / `THREAT_MODEL_V2.md` / `ARCHITECTURE_V2.md` /
  `PROTOCOL_V2.md` / `HARDWARE_TEST_GUIDE.md` / `EVALUATION_PLAN_V2.md` /
  `PATENT_DISCLOSURE_V2.md`: current-state updates and v3 addenda.
- `README.md` (root and app), `CHANGELOG_V2.md`, `TWO_PHONE_GUIDE.md`,
  `TWO_PHONE_REVIEW.md` (historical v1 banner), `AUDIT_SUMMARY_V2.md`.
- New screenshots: `docs/screenshots/01-home.png`,
  `02-two-phone-transfer.png`, `03-vault-empty.png`, `04-device-ring.png`,
  `05-settings-security-limits.png`, `06-developer-testbench.png`; v1
  screenshots moved to `docs/screenshots/v1-legacy/`.

---

## 5. Verification evidence (final tree)

| Check | Result |
|---|---|
| JVM unit tests | **164/164 passed**, 17 suites, 0 failures/errors/skipped |
| Android instrumentation (API 34 emulator `lethe_api34`) | **68/68 passed**, 14 classes, 0 failures/errors/skipped |
| Android lint | **0 errors, 14 warnings** |
| Python v2 reference | **33/33 passed** |
| Python v3 reference | **10/10 passed** |
| Revocation/recovery tool tests | **130/130 passed** |
| Legacy root v1 tests | `lethe_self_test.py` 15/15, `lethe_attacks.py` 15/15, `self_test.py` pass, `attacks.py` pass |
| Debug APK | 23,996,082 B, SHA-256 `942FB9D20983FC304B8EC508993F3C68FF4872CC4B5B165B5FE73420E13C371B` |
| Release APK | 16,404,608 B, SHA-256 `EFB129FD326ABCEB34EBB28B7225DCEC5728C312238F012BA6713DA748202E28` |
| AndroidTest APK | 1,229,938 B, SHA-256 `873FCBC34A6901989E04B22ED30452CA2516CA6C96FE8F427D967F56220995AB` |
| Release seed scan | 0 factory-seed hex/raw hits; 0 debug-test-issuer-pub hex/raw hits; 1 expected release-anchor (`8fe343fc…4cb09f44`) hit in `classes2.dex` |
| Independent final re-audit | **PASS for the scoped final app; no remaining Blocker or High** |
| Vector bundles | v2 816,305 B SHA-256 `4e109aa6…c053ea`; v3 839,547 B SHA-256 `97436a83…3f44e06`; LF-pinned |

**Commands (from `android/`):**
```powershell
.\gradlew.bat :app:testDebugUnitTest --console=plain
.\gradlew.bat :app:connectedDebugAndroidTest --console=plain   # API 34 emulator
.\gradlew.bat :app:lintDebug --console=plain
.\gradlew.bat :app:assembleDebug :app:assembleRelease --console=plain
python tools\check_v2_reference.py
python tools\check_v3_reference.py
python tools\test_revocation.py
```

**Note on the debug hash:** the debug APK was rebuilt after a duplicate comment
was removed from `MainActivity.kt`; this comment-only change shifted Kotlin
debug line numbers and changed the debug hash from `0FB12647…BDF0DEE` to
`942FB9D2…E13C371B`. The release APK is unchanged (`EFB129FD…48202E28`).
Instrumentation was re-run against the current debug APK (68/68). The final
audit addendum carries a lead note explaining this.

**APK signing:** both APKs are debug-signed (documented POC limitation). The
debug APK is factory-enabled (public test issuer seed compiled in); the release
APK is verifier-only (no factory seed; pins the separate release anchor). The
default release anchor has no live private key; real release provisioning
requires an operator key and the offline CLI.

---

## 6. What is not done / residual limits (must not be claimed as solved)

1. **No physical hardware validation.** NTAG215 ring+TERA read/write/attest,
   accelerometer AOTBC capture, NFC flows, Wi-Fi Direct group formation,
   two-phone transfer, StrongBox/TEE, BiometricPrompt have not been exercised on
   physical phones. The emulator has no NFC; loopback tests are one emulator.
2. **No formal verification.** The Tamarin model is a draft, not parsed/run/
   proved; no game-based definitions or reductions. Tests and vectors are
   engineering evidence, not proofs.
3. **AOTBC is a device-reported heuristic.** Hard gates and the signed extra
   round are real checks on signed inputs, but the sender chooses the inputs;
   the receiver only recomputes. Not a relay/distance proof; weights
   uncalibrated.
4. **TERA is rollback evidence, not clone prevention.** TOFU on first contact,
   equal counters accepted, a simultaneous clone at the current counter can
   pass, rewritable tag, plain SharedPreferences, identity reset clears
   counters; not issuer-signed.
5. **CoRDe is procedural.** Primary-PIN coercion defeats it; no coercion study;
   static "duress" copy is explicit; deletion is non-atomic; decoy exemption
   uses unsigned local metadata.
6. **Revocation is offline/opt-in.** Only verifiers holding the current signed
   list enforce it; un-updated phones accept old rings. Recovery requires the
   offline authority and a replacement ring; the app cannot self-recover.
7. **FSKE v3 is not unrestricted forward secrecy.** The per-chunk key ratchet is
   real, but the `chainRoot` is retained in the KeySlot for multi-view packages;
   compromise before the final view exposes all chunks.
8. **No NIST SP 800-88 / physical NAND sanitisation.** Key destruction is
   logical key invalidation in a cooperating runtime; the slot overwrite is
   64 bytes + unlink; filesystem journals, NAND wear-levelling, backups and
   already-viewed/exported plaintext are out of scope.
9. **Plaintext already delivered.** The in-app viewer blocks screenshots
   (`FLAG_SECURE`), share/export and external viewers, but a camera can
   photograph the screen. The decrypted cache copy is cleared on viewer close,
   leaving a package, lock/duress, delete, app start and Settings clear, but
   not on backgrounding while the viewer is open.
10. **Debug issuer is public test material.** The debug factory seed is in the
    debug APK; the release default anchor has no live private key. The release
    APK is still debug-signed. Release assets still contain public vector-fixture
    seeds.
11. **Unsigned app-private `meta.json`.** The peer-binding record is app-private
    metadata, not signed; local tamper requires app compromise (out of scope).
12. **API 26–32 release builds fail closed** (no hardware Ed25519 support).
13. **No post-quantum cryptography, no side-channel/energy/performance baselines,
    no user study, no third-party human review.**
14. **Multi-policy limits.** Extra recipient policies are carried/signed but the
    session key is only shared with the pinned peer; a second recipient cannot
    decrypt in the product flow. `"*"` + concrete label is label-only.
15. **App version naming.** `versionName 2.0.0` / `versionCode 3` while the
    product defaults to the v3 schedule; documented as a v2/v3 suite label, not
    a protocol ambiguity.

---

## 7. Current drawbacks, decisions and notes

- **App is a research prototype, not production security.** The README and
  Settings card say this. Do not claim formal verification, hardware validation,
  NIST sanitisation, clone-proof TERA, undetectable coercion resistance, or
  post-quantum security.
- **The old workspace is not the latest app.** The latest source is
  `Lethe_latest`; the target repo push replaces the old v0.2 app tracked
  contents with the v2/v3 app. The old local `_reference`/`_upstream`/`_tools`
  scratch folders are not part of the target repo.
- **Security & limits card:** kept intentionally; removing every limit would
  overclaim. Developer mode unchanged. This is the one main-UI place that says
  "research build / not formally verified".
- **Debug APK hash is sensitive to comment/line-number changes** (Kotlin debug
  info); release APK is stable. Always re-hash after the last build and update
  `docs/test-results/final-apk-sha256.txt`, `STATUS.md`, `TESTING.md`, READMEs.
- **Test ordering:** instrumentation tests that rotate the identity/delete the
  Keystore alias can leave the stored ring stale. The new ViewModel test
  self-heals via `ensureUsableDebugDevice()`; other tests should be kept
  order-independent.
- **No commit/push was performed before this note**; the target repo update is
  performed immediately after. The target repo's history is preserved (new
  commit on `main`), old release `v0.2.0-poc` remains.
- **Release `v2.0.0`** is a POC/prerelease: debug and release APKs attached,
  debug-signed, with the residual limits repeated in the release notes.

---

## 8. Agent roles and contributions

| Role | Agent | Contribution |
|---|---|---|
| Lead | root | Orchestration; ViewModel/state one-transfer grant; viewer/root wiring; own-TERA gate; sample copy; final builds/tests; docs/evidence sync; push |
| Conformance auditor | `auditor` | Independent claim-by-claim audit; found `FLAG_SECURE` regression and honesty/claims gaps; final re-audit addendum = PASS |
| Session security | `session-security` | `CeremonyGrant`; session/channel single-use guards; key/ephemeral wipe; pre-accept GCM; `expectedPeerName`; KeySlot copies; tests |
| Viewer engineer | `viewer-engineer` | `InAppViewer`; removed `openDecryptedWith`/FileProvider/file_paths; VaultScreen/OpenOutcome wiring; `VaultInAppOnlyTest` |
| Designer | `designer` | Apple Liquid Glass theme/components/screens; edge-to-edge; launcher; Security & limits card; label corrections; dev-note cleanup |
| Docs sync | `docs-sync` | README/STATUS/TESTING/CHANGELOG/TWO_PHONE_GUIDE/TWO_PHONE_REVIEW/AUDIT_SUMMARY/REMEDIATION; evidence archive |
| Protocol v3 docs | `protocol-v3` | `PROTOCOL_V3.md`; SECURITY_V2/THREAT_MODEL_V2/ARCHITECTURE_V2/PROTOCOL_V2/HARDWARE_TEST_GUIDE/EVALUATION_PLAN_V2/PATENT_DISCLOSURE_V2 updates |
| Test engineer | `test-engineer` | `OneCeremonyPerTransferInstrumentationTest` (real ViewModel pin lifecycle) |
| Independent re-audit | `auditor` | Final tree verification: PASS, no Blocker/High; residual limits and Low docs/test-gap notes |

---

## 9. File map (most important)

```
android/
  app/src/main/java/com/projectlethe/app/
    domain/CeremonyGrant.kt                 one-shot pin grant
    ui/InAppViewer.kt                       in-app-only viewer
    ui/LetheViewModel.kt                    pin consumption, own-TERA gate, viewer hooks
    ui/LetheUiState.kt                      pinConsumed, withCeremonyConsumed, ViewerUi
    ui/HomeScreen.kt / TransferScreen.kt / VaultScreen.kt / SettingsScreen.kt / ...
    link/RealSessionV2.kt / FrameChannel.kt session/channel single-use, key wipe
    core/v2/*                               v2/v3 protocol core
  app/src/test/...                          JVM tests (17 suites, 164)
  app/src/androidTest/...                   instrumentation (14 classes, 68)
  docs/
    AUDIT_LEAD_2027-01-02.md                audit snapshot
    AUDIT_LEAD_2027-01-02_FINAL.md          final PASS addendum
    REMEDIATION_2027-01-02.md               change log + evidence
    STATUS.md / TESTING.md                  authoritative status/evidence
    PROTOCOL_V2.md / PROTOCOL_V3.md         protocol
    SECURITY_V2.md / THREAT_MODEL_V2.md     security/threat model
    ARCHITECTURE_V2.md                      architecture
    TWO_PHONE_GUIDE.md / HARDWARE_TEST_GUIDE.md
    screenshots/                            final screenshots + v1-legacy/
    test-results/                           archived XML/lint/hashes/seed scan
  tools/                                    vectors, reference checks, issuer CLI
  verification/tamarin/                     Tamarin draft (not run/proved)
```

---

## 10. Next steps / recommendations

1. **Review the final tree and the two APKs.** The debug APK is factory-enabled
   (public test issuer seed); the release APK is verifier-only. Both are
   debug-signed.
2. **Physical hardware validation** per `docs/HARDWARE_TEST_GUIDE.md`: two
   phones, two NTAG215 tags, NFC ring+TERA, AOTBC, Wi-Fi Direct, TEE/StrongBox,
   BiometricPrompt. Archive results; keep claims pending until then.
3. **Formal work** if needed: parse/run/prove the Tamarin model; only then use
   "formally verified" wording. No formal verification is claimed today.
4. **Operator release** if publishing: generate an offline operator issuer
   keypair, rebuild with `-PletheReleaseIssuerPub=<pub>`, provision rings/lists
   with the offline CLI, sign the release APK with a real release key. The
   default release anchor has no live private key.
5. **Optional tests:** full Compose Home→Transfer→DONE→second-attempt flow;
   Compose viewer-overlay test and viewer-close cache deletion; viewer media
   (PDF/audio/video/large images/malformed) tests; v3 extra-round and CoRDe
   auto-open end-to-end tests.
6. **If the user wants the Security & limits card removed**, do it knowingly:
   the auditor flagged that removing every honest-limit surface would overclaim.
7. **If the target repo is updated from this tree**, the old v0.2 app history
   remains; the new commit replaces tracked contents. The old local scratch
   folders are not part of the repo.

---

*End of session notes.*
