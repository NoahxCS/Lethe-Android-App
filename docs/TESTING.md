# Testing and evidence — LETHE Android v2/v3 (2027-01-02 post-audit snapshot)

Snapshot: **2027-01-02**, app `com.projectlethe.app`, `versionName 2.0.0` (versionCode 3), after the independent 2027-01-02 audit ([AUDIT_LEAD_2027-01-02.md](AUDIT_LEAD_2027-01-02.md)) and the post-audit remediation pass. All numbers below were produced on the current tree. See [STATUS.md](STATUS.md) for the authoritative implemented-vs-limits summary, [REMEDIATION_2027-01-02.md](REMEDIATION_2027-01-02.md) for the change log, and [AUDIT_SUMMARY_V2.md](AUDIT_SUMMARY_V2.md) for the audit verdict.

**Honesty note:** deterministic vectors and scripted batteries are engineering evidence, not a security proof. They validate byte-level conformance and specific negative cases; they do not establish the security properties, physical/hardware behaviour, or novelty. The audit reports are kept as evidence.

## 1. Final verification summary

| Check | Command (from `android/` unless noted) | Final result |
|---|---|---|
| Android JVM tests | `gradlew.bat :app:testDebugUnitTest --console=plain` | **164/164 passed**, 17 suites, 0 failures/errors/skipped |
| Android instrumentation | `gradlew.bat :app:connectedDebugAndroidTest --console=plain` | **68/68 passed**, 14 classes, on API 34 emulator `lethe_api34(AVD) - 14` |
| Android lint | `gradlew.bat :app:lintDebug --console=plain` | **0 errors, 14 warnings** |
| Builds | `gradlew.bat :app:assembleDebug :app:assembleRelease :app:compileDebugAndroidTestKotlin --console=plain` | **BUILD SUCCESSFUL** |
| Python v2 reference | `python tools/check_v2_reference.py` | **33/33 passed** |
| Python v3 reference | `python tools/check_v3_reference.py` | **10/10 passed** |
| Revocation/recovery tool tests | `python tools/test_revocation.py` | **130/130 passed** |
| Root legacy v1 tests | from repo root: `python lethe_self_test.py`, `python lethe_attacks.py`, `python self_test.py`, `python attacks.py` | **15/15**, **15/15**, **pass**, **pass** |

Environment: JDK 21, Python 3.11.9 with `cryptography` 51.0.1, Android SDK 34. Emulator: `lethe_api34(AVD) - 14` (API 34). The emulator has no NFC and did not test Wi-Fi Direct; no physical two-phone run was made.

CI (`.github/workflows/ci.yml`) runs Python v2, v3 and revocation checks, deterministic v2/v3 vector regeneration comparisons, legacy root v1 tests, Android JVM tests, and debug/release builds. CI does not run instrumentation (no emulator) or physical hardware tests.

**Final build note:** the APK sizes/hashes in §5 are the final artifacts after the last rebuild. The debug APK was rebuilt at **2027-01-02 17:08:11 local** after the final UI claims pass (the "Security & limits" card in Settings with 8 bullets; Home/Transfer/Vault labels updated to tap telemetry/AOTBC heuristic, per-chunk key ratchet, and app-enforced not-before gate); the release APK was rebuilt at **2027-01-02 16:15:25 local** after the UI claims pass. A final rebuild is expected to change both APK hashes (the release APK in particular). Rebuild, re-hash and refresh this file, `final-apk-sha256.txt`, `final-release-seed-scan.txt` (if the release changes) and [STATUS.md](STATUS.md) after the last rebuild. The test counts above are the current final counts.

## 2. JVM unit tests (164 tests, 17 suites)

| Suite | Tests |
|---|---|
| `V2ProtocolTest` | 61 |
| `V2SelfTestTest` (exact assertions: 22 invariants / 30 attacks / 14 vector checks) | 3 |
| `RealSessionV2Test` | 11 |
| `RealSessionV3ExtraTeraTest` | 11 |
| `V3ProtocolTest` | 9 |
| `DataV2Test` | 7 |
| `HardwarePolicyTest` | 7 |
| `RevocationV3Test` | 7 |
| `TeraTapBindingTest` | 6 |
| `UiStateTest` | 6 |
| `V3ExtraTeraTest` | 6 |
| `CeremonyGrantTest` (new) | 11 |
| `ReplayHardeningTest` | 4 |
| `RealSessionHardeningTest` (new) | 4 |
| `RealSessionTest` (v1 legacy) | 4 |
| `CoreProtocolTest` (v1 legacy) | 5 |
| `V3SelfTestTest` (v3 vector checks incl. extra/TERA/revocation) | 2 |
| **Total** | **164** |

JVM coverage includes: byte formats/vectors, strict parsing, adverse protocol attacks, in-memory session paths (v2 and v3), weak-tap signed extra round (both directions, valid/tamper/replay/stale/wrong ring/stripping), per-tap TERA binding and monotonic counter checks, replay cache freshness/fail-closed behaviour, Kotlin revocation parsing/signing/epoch/fork checks, hardware policy helpers, and UI visibility state. No Android framework, real sockets, NFC, Keystore or Compose UI in JVM tests.

**New tests added in the post-audit pass (2027-01-02):**

- `CeremonyGrantTest` (11): one-shot grant; concurrent consume has one winner; no restore after consume; failed/cancelled transfer still burns the grant; re-pin replaces the outstanding grant and creates a new monotonic grant; pin rejects invalid admission gates and malformed TERA; defensive TERA payload copy; weak-but-admissible measurement can be pinned for the extra round; consume without pin fails.
- `RealSessionHardeningTest` (4): one session object and one connection cannot carry a second transfer; abandoned AOTBC extra round is cleared and its ephemeral wiped; replayed Tap2 across sessions is rejected before any flight; sender replay memory rejects an old Tap2 when the transcript is reused.
- `UiStateTest` (6, including the new `consumingCeremonyClearsTheWholePinAndRequiresAFreshRead`): locked-vault visibility, duress decoy visibility, revocation status defaults/corrupt state, extra-round/own-TERA tracking, and `withCeremonyConsumed()` clearing the whole pin and requiring a fresh read.
- `CoreProtocolTest` (5, including the new `verifyStagedRejectsBadGcmTagEvenWhenTheManifestMatches`): v1 self-test/attacks/vectors, failed-destruction retry, and pre-accept `verifyStaged` bad-tag rejection.
- `RealSessionTest` (v1 legacy) now has 4: the legacy session object/channel cannot carry a second transfer.

## 3. Android instrumentation tests (68 tests, 14 classes, API 34 emulator)

| Suite | Tests |
|---|---|
| `VaultV2IntegrationTest` | 16 |
| `VaultIntegrationTest` (v1 legacy) | 11 |
| `V2DataInstrumentationTest` | 8 |
| `VaultCoRDeIntegrationTest` | 6 |
| `VaultV3IntegrationTest` | 5 |
| `KeystoreIntegrationTest` | 4 |
| `HardwarePolicyInstrumentationTest` | 4 |
| `RevocationStoreInstrumentationTest` | 4 |
| `ReplayStoreInstrumentationTest` | 3 |
| `VaultInAppOnlyTest` (new) | 2 |
| `SecureWindowInstrumentationTest` (new) | 1 |
| `OneCeremonyPerTransferInstrumentationTest` (new) | 2 |
| `TwoPhoneLoopbackV2Test` | 1 |
| `TwoPhoneLoopbackTest` (v1 legacy) | 1 |
| **Total** | **68** |

Coverage includes Keystore identity/wrapping, v2/v3 vault lifecycle and policy enforcement, orphan-slot sweep, TERA interrupted-attestation repair, decoy validation and auto-open sequence, revocation store persistence/rejection/fail-closed, replay store, hardware policy debug path, v3 vault integration, and loopback TCP.

**New instrumentation tests in the post-audit pass:**

- `VaultInAppOnlyTest` (2): the merged manifest declares no `FileProvider` authority and LETHE does not resolve as a handler for external file VIEW/SEND intents.
- `SecureWindowInstrumentationTest` (1): the running activity's window has `WindowManager.LayoutParams.FLAG_SECURE` set, so screenshots and screen recording of vault plaintext are blocked by the app.
- `OneCeremonyPerTransferInstrumentationTest` (2, against the real `LetheViewModel`): pin→start consumes the pin, cancel burns it, a second start is refused, and re-pin resets the ceremony; a failed handshake still burns the pin and rejects reuse.

**Not covered:** NFC, Wi-Fi Direct, StrongBox/TEE hardware, BiometricPrompt UI flow, Compose rendering, physical two-phone transfer, and runtime Compose tests of the in-app viewer overlay or the full Home→Transfer→DONE→second-attempt screens. The loopback tests are one-emulator `127.0.0.1`. One-pin-per-transfer is covered at the ViewModel layer by `OneCeremonyPerTransferInstrumentationTest`.

## 4. Vectors and deterministic generation

| Vector file | Size | SHA-256 |
|---|---|---|
| `tools/vectors/lethe_v2_vectors.json` (unchanged from audited baseline) | 816,305 B | `4e109aa6156e6f3133a962836d48890d87c43d651331a6c86c1a743079c053ea` |
| `tools/vectors/lethe_v3_vectors.json` (new: FSKE ratchet, weak-tap extra round, per-tap TERA taps, revocation vector) | 839,547 B | `97436a83ea42f1cc0b5156b0eb16a77aa2e7975ecf53d74b4c4a9a6243f44e06` |

Both files exist byte-identically in three places: `tools/vectors/`, `app/src/main/assets/`, `app/src/test/resources/`. `.gitattributes` pins `*_vectors.json text eol=lf`; this normalization fixed the baseline Windows-only `V3SelfTestTest` failure caused by CRLF and keeps the hashes reproducible on every platform.

Regeneration must reproduce the same hashes:

```powershell
python tools/generate_v2_vectors.py
python tools/generate_v3_vectors.py
Get-FileHash tools\vectors\lethe_v2_vectors.json,app\src\main\assets\lethe_v2_vectors.json,app\src\test\resources\lethe_v2_vectors.json -Algorithm SHA256
Get-FileHash tools\vectors\lethe_v3_vectors.json,app\src\main\assets\lethe_v3_vectors.json,app\src\test\resources\lethe_v3_vectors.json -Algorithm SHA256
```

Test-only keys:
- **Debug factory issuer:** seed `5e1f6b2a9c4d8e7f0a3b1c2d4e5f60718293a4b5c6d7e8f90123456789abcdef`, public key `95543b1eac77561e58ce8a29290769bcc94342589cdc50acd7de7d733e8dd416` (debug BuildConfig only; release build guard rejects this key as release trust anchor).
- **Release default issuer public anchor:** `8fe343fc426934419e3f4e739278fd2826848b227dd5400ba888190d4cb09f44`; its private seed was discarded and is not stored. Override with `-PletheReleaseIssuerPub=<64 hex>` or `LETHE_RELEASE_ISSUER_PUB`.
- **Vector-fixture seeds** in v1/v2/v3 vector files remain public non-production fixture material; they are not pinned issuer keys.
- Root v1 legacy fixture `lethe/issuer.key` + matching `lethe/issuer.pub` is a committed non-production deterministic test issuer (`SHA-256("LETHE Python reference NON-PRODUCTION test issuer fixture v1")`); `lethe/ring.py` fails closed on missing/mismatched key or overwrite. Root v1 tests pass 15/15, 15/15, and root self-test/attacks pass in a fresh copy.

Python reference coverage:
- v2 (33 checks): vector schema/copies/determinism, issuer/ring/identity, AOTBC formula/negatives, Tap1/Tap2, X25519/key schedule/chunks/frames/manifest/receipt, PCCP, TERA, CoRDe, end-to-end.
- v3 (10 checks): Fske ratchet schedule/keys/frames/vectors, weak-tap signed extra round (both directions, key binding, stripping/negatives), per-tap TERA, revocation vector/signature/update policy.
- revocation (130 checks): signed list format/signature/order/duplicates, epoch/rollback/fork, CLI init/request/provision/verify/revoke/recover/verify-revocations/show-revocations, recovery binding.
- Caveat: the Python harnesses partly share reference code with generation (self-referential); independent Kotlin vector checks and the Python revocation test suite provide cross-implementation anchors.

## 5. APK hashes and release seed scan

| Artifact | Size | SHA-256 |
|---|---|---|
| `android/app/build/outputs/apk/debug/app-debug.apk` | 23,996,082 B | `942FB9D20983FC304B8EC508993F3C68FF4872CC4B5B165B5FE73420E13C371B` (17:08:11 build, after the UI claims pass) |
| `android/app/build/outputs/apk/release/app-release.apk` | 16,404,608 B | `EFB129FD326ABCEB34EBB28B7225DCEC5728C312238F012BA6713DA748202E28` (16:15:25 build, final rebuild after the UI claims pass) |
| `android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk` (test APK, for reference) | 1,229,938 B | `873FCBC34A6901989E04B22ED30452CA2516CA6C96FE8F427D967F56220995AB` |

These are the latest captured build artifacts (debug 2027-01-02 17:08:11; release 16:15:25; androidTest APK 16:18:16). These are the final artifacts.

Release APK scan (`docs/test-results/final-release-seed-scan.txt`):
- debug factory seed hex and raw bytes: **absent** (0 hits);
- debug test issuer public key hex and raw bytes: **absent** (0 hits);
- release issuer anchor public key: **present** in `classes2.dex` (expected public trust anchor, 1 hit);
- public vector-fixture files remain in release assets (non-secret test material; not pinned issuer keys).

Release APK is still debug-signed for installation convenience, not production release signing. Fresh-install release verification requires importing a ring provisioned by the offline authority matching the pinned release issuer key; the default anchor has no corresponding private key in existence by design.

## 6. Lint

`gradlew.bat :app:lintDebug` → **0 errors, 14 warnings**. Report: `app/build/reports/lint-results-debug.txt` (archived copy `docs/test-results/final-lint.txt`; XML at `docs/test-results/lint-debug.xml`).

## 7. Evidence archive

Under `docs/test-results/` (current, authoritative):
- `final-jvm-tests/TEST-*.xml` — all 17 JVM suites from the final run (164 tests).
- `final-instrumentation/TEST-lethe_api34(AVD) - 14-_app-.xml` — the merged instrumentation result from the API 34 emulator (68 tests, 14 classes).
- `final-lint.txt` and `lint-debug.xml` — lint text and XML reports (0 errors, 14 warnings).
- `final-apk-sha256.txt` — debug/release/androidTest APK sizes and SHA-256 with build timestamps and the final build note.
- `final-release-seed-scan.txt` — release APK seed scan (0 factory-seed hits, 0 debug-test-issuer-key hits, 1 expected release-anchor hit).
- `v2-python-output.txt` — 33/33 v2 reference output.
- `final-v3-python-output.txt` — 10/10 v3 reference output.
- `final-revocation-test-output.txt` — 130/130 revocation/recovery tool tests.
- `v2-vectors.sha256.txt` — v2 vector bundle SHA-256.

Older captures at the top level of `docs/test-results/` (for example `TEST-com.projectlethe.app.V2ProtocolTest.xml`, `jvm-core.xml`, `TEST-smarterphone-test(AVD) - 14-_app-.xml`) are pre-fix historical evidence from earlier runs on `smarterphone-test` and are superseded by the `final-*` files above. XML may contain host/build-path strings; no private keys are included.

## 8. Honest scope

- **Manual hardware tests remain pending:** physical NTAG215 ring + TERA write/attest/read, accelerometer AOTBC capture, two-phone NFC + Wi-Fi Direct transfer, StrongBox/TEE identity, BiometricPrompt on a real device, CoRDe/vault-lock flows on device. See [HARDWARE_TEST_GUIDE.md](HARDWARE_TEST_GUIDE.md). No hardware evaluation exists. No physical NFC/Wi-Fi Direct/TEE/BiometricPrompt test was run for this snapshot. No Compose UI test drives the in-app viewer overlay or the full one-pin screens.
- **No formal verification:** Tamarin draft not parsed/run/proved; no game-based definitions/reductions.
- **No performance baselines, energy/side-channel analysis, coercion study or third-party review.**
- **Remaining cryptographic limits** are listed in [STATUS.md](STATUS.md) §3 (multi-view chainRoot FSKE tradeoff, AOTBC device-reported heuristic/extra round not distance proof, TERA simultaneous-clone window/TOFU/plain prefs, offline revocation, CoRDe procedural nature, no physical NAND sanitisation, API 26–32 release Ed25519 unavailable, debug-signed release, public test issuer seed).
