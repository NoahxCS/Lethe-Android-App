# Testing and verification

Everything below was run from this repository on 31 Dec 2026 (Asia/Calcutta). Commands assume the repo root and `JAVA_HOME` pointing at JDK 21.

## 1. Environment

| Component | Version / detail |
|---|---|
| OS | Windows 11 (host), PowerShell |
| JDK | Eclipse Adoptium 21.0.12 |
| Gradle wrapper | 8.7 |
| Android Gradle Plugin | 8.5.2 |
| Kotlin / Compose compiler plugin | 2.0.21 |
| Compose BOM | 2024.10.01; Material 3 |
| BouncyCastle | bcprov-jdk18on 1.78.1 |
| Android SDK | platforms;android-34, build-tools 34.0.0, platform-tools 37.0.3 |
| Emulator | Android Emulator 37.3.10; AVD `lethe_api34` (Pixel 6, system-images;android-34;google_apis;x86_64), headless, WHPX |
| App | minSdk 26, compile/target 34; `versionName 0.1.0-poc`; debug variant `0.1.0-poc-debug` |
| Python | 3.13 with cryptography 50.0.2; upstream vectors also verified against 46.0.7 in a throwaway venv |

The emulator has no NFC hardware, so physical tag tests are not possible here.

## 2. JVM core tests

```powershell
.\gradlew.bat :app:testDebugUnitTest
```

[CoreProtocolTest.kt](../app/src/test/java/com/noahx/lethe/CoreProtocolTest.kt) runs four test methods:

| Test method | Checks | Result |
|---|---|---|
| `selfTestFifteenInvariants` | 15 ported `lethe_self_test.py` invariants | **15/15 passed** |
| `attackBatteryFifteenScenarios` | 15 ported `lethe_attacks.py` scenarios | **15/15 passed** |
| `pythonReferenceVectors` | 8 Python↔Kotlin vector groups from `tools/vectors/lethe_vectors.json` | **8/8 passed** |
| `failedSlotDestructionIsNotReportedAsConfirmed` | KeySlot `onDestroy` failure throws a `StorageError` from `tryView`, `destroyIfConsumed` returns false while the host failure persists, and a retry succeeds once the host recovers; no false "destroyed" return | **Passed** |

The XML report is generated at `app/build/test-results/testDebugUnitTest/TEST-com.noahx.lethe.CoreProtocolTest.xml`; an archived copy is committed at [docs/test-results/jvm-core.xml](test-results/jvm-core.xml). On the final run all three methods passed.

The tests exercise the protocol core, not the Android UI. They share the suite implementations with Developer mode (`selftest/` in main source), so a pass on device means the same checks ran.

## 3. Python reference vectors and harness

```powershell
python tools/generate_vectors.py
python tools/check_reference.py
```

Reported by the vectors workstream (see [TEST_VECTORS.md](TEST_VECTORS.md)):

- `tools/vectors/lethe_vectors.json` is 361,421 bytes, SHA-256 `5f3cd349f7f8586e6c8e06f69c9664605ef31b51226df6a489609a0665e92f32`.
- Regeneration is byte-identical across runs and hash seeds.
- `tools/check_reference.py`: **10/10 cross-checks pass** (Ed25519, RFC 8032, rings, X25519/HKDF, AES flight against reference `seal_stream`/`open_stream`, Tap1, Tap2, PCCP, KeySlot, meta formatting).
- Upstream suites run in temp copies with a fresh issuer fixture: `lethe_self_test.py` **15/15**, `lethe_attacks.py` **15/15**.
- Upstream archive as shipped (issuer.pub without issuer.key): first run **10/15** self-tests, **15/15** attacks; a second run after the newly generated fixture is persisted gives 15/15. This is an upstream fixture issue, not a cryptography version failure; the Android app avoids it with a consistent embedded demo issuer pair.

The upstream `_reference/` directory is not committed (see `.gitignore`); it is fetched/read separately. The vectors, generator and harness are committed under `tools/`.

## 4. Android instrumentation tests

Prerequisites: a running emulator/device visible to `adb`.

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest
```

Result on `lethe_api34(AVD) - 14` after the final residual-fix commit: **15 tests started, 15 passed, 0 failed**. Tests:

**KeystoreIntegrationTest**

1. `aesWrappingKeyRoundTripTamperAndMissingKey` — wrap/unwrap under a test AndroidKeyStore AES-256-GCM alias; tampering the wrapped blob fails; original wrapped bytes fail after the wrapping key is deleted.
2. `keystoreEd25519ProbeAndRawVerifyWhenSupported` — API 33+ probe passes; real Keystore Ed25519 key generates, signs through Keystore, raw 32-byte public key verifies via BouncyCastle; tampered message fails.
3. `identityStorePersistsAndSigns` — app IdentityStore creates a Keystore Ed25519 identity, signs/verifies, and returns the same public key and UID on a new store instance.
4. `missingIdentityBackingKeyDoesNotSilentlyRotate` — deleting the identity alias and calling `loadOrCreate()` throws `IdentityError("Nothing was rotated")` and does not recreate the key automatically; only an explicit `reset()` creates and persists a new identity. (Run only when the emulator/device has Keystore Ed25519 mode.)

**VaultIntegrationTest**

5. `oneViewIsGrantedThenWrappingKeyAndSlotAreDestroyed` — package view grants once, preview contains plaintext, Keystore wrapping key and slot file gone (strict `containsAlias` check), ciphertext remains, second view throws the exact access-denied line, summary status `DESTROYED`.
6. `twoViewsAreEnforcedAndTheSecondDestroysTheKey` — two views granted, first leaves key live, second destroys; third denied.
7. `expiredPolicyDeniesAndDestroysTheSlot` — expired package view throws `PolicyError`, slot wrapping key is gone, summary status `EXPIRED`.
8. `tamperedCiphertextFailsClosedAndConsumesTheView` — flipping the last ciphertext byte causes a manifest/tag failure; the consumed final budget is destroyed; next view is access-denied.
9. `deletingAPackageRemovesCiphertextSlotAndWrappingKey` — delete removes package directory, slot file, wrapping key and package list entry.
10. `tamperedUnsignedExpiryCannotDestroyTheSlot` — editing `policy.expires_at` in `envelope.json` without re-signing yields "policy tampered"; the wrapping key and live slot are preserved and the list status is `TAMPERED`.
11. `tamperedPeerRecordAndManifestAreRejectedBeforeSlotUse` — replacing `sender_device_pub_hex` in metadata yields list status `TAMPERED` and a `PolicyError("...authenticated handshake peer")` before any slot/key use.
12. `missingSlotFileWithLiveWrappingKeyIsLeftForRetryNotDestroyed` — removing only the wrapped slot file causes a retryable `StorageError`, leaves the wrapping key intact and shows slot state `ERROR` (not "destroyed").
13. `clearingPlaintextCacheRemovesOpenedStageAndVerificationDirs` — the cache-clear action removes files under `cache/opened`, `cache/stage` and `cache/lethe-verify`.
14. `metadataManifestTamperIsRejectedBeforeSlotUse` — replacing `manifest_hex` in metadata yields `TAMPERED` and `PolicyError("signed integrity hash ...")`, leaving the slot untouched.
15. `validlySignedNonPeerExpiredEnvelopeCannotDestroyTheSlot` — a validly signed envelope from a non-peer identity carrying an expired policy is rejected on peer mismatch before any expiry cleanup; the wrapping key and slot remain available.

The vault tests create unique package IDs/slot aliases and clean them up; they use software sender identities and do not depend on the app's device identity. The identity tests use the app's real app-data identity; `missingIdentityBackingKeyDoesNotSilentlyRotate` explicitly resets it at the end.

The archived instrumentation report is [docs/test-results/android-instrumentation.xml](test-results/android-instrumentation.xml).

## 5. Manual emulator run

Device: AVD `lethe_api34` (Android 14, 1080×2400). Release APK `0.1.0-poc` was used for the final clean pass after the hardening commit; an earlier release build and debug builds were used for the additional checks noted below. UI wording changed slightly in the hardening commit, but the flows are the same.

### Release APK — clean install

1. Install release APK, launch. Home shows `alpha`, `AndroidKeyStore Ed25519`, `Keystore software key`, `Ring attested`, `128 / 504 B`; the `KeyInfo` level displayed is software (not TEE).
2. Run the nine-phase ceremony with the sample brief and default policy (1 view, never expires). Phases 1–8 complete; a package is sealed; the session-key fingerprint is shown, not the key. Phase 9 shows as pending/armed.
3. Scroll to phase 9 and tap **Take the final permitted view and destroy the key**: the plaintext preview appears, the slot header reads "destroyed — wrapping key deletion confirmed, slot file unlinked", and the key-destroyed chip is shown. The ciphertext preview remains in Vault.
4. Tap **Simulate a second access**: the exact message **"Access denied. Cryptographic key has been destroyed."** appears; the ciphertext remains as noise.
5. On the earlier release build the same one-view flow was exercised through Vault → package detail, whose status showed envelope signature ✓, peer-bound ✓, signed hash = manifest ✓, wrapped KeySlot armed `0 of 1`, then `Key destroyed` `1 of 1 consumed`.
6. Developer mode enabled from Settings; the self-test suite showed **15/15 passed** on the earlier release build; after hardening the same core suites pass in the JVM tests, and the 15 instrumentation methods cover the changed Android paths.
7. No `FATAL EXCEPTION` on the app process in logcat during these steps.

### Debug build — additional checks

- **Weak AOTBC:** trust score preset 0.41 on Developer tab → run sample ceremony → header "Fail-closed at phase 4", error `AOTBC: trust score 0.41 < 0.7 -- tap rejected fail-closed (admission gate; no extra round in this build)`; steps 5–9 skipped; no package created. The ceremony setup banner clearly shows active developer conditions.
- **Two views:** a ceremony with 2 views granted and showed "View granted 1 of 2", "1 left", slot still live; the next permitted view showed "View granted 2 of 2", "Key destroyed"; the second view is the final one. (The automated instrumentation test asserts the same lifecycle.)
- **Suites on device:** 15/15 invariants, 15/15 attacks, 8/8 Python vectors.
- **Benchmark on device:** 0.1/1/5/20 MiB completed; see table below.
- **Device screen:** identity UID/public key, ring owner ID/recovery hash/128-byte hex, issuer details, NFC controls disabled with "No NFC reader" note on emulator.
- **Settings:** developer mode switch, cache/log clear, claim ledger, links, app version.

### Benchmark

Measured in-app on the API 34 emulator (debug build), local temp files, no radio or energy measurement:

| Plaintext | Chunks | Ciphertext | Seal | Open/verify |
|---|---|---|---|---|
| 0.1 MiB | 2 | 102.5 KiB | 3 ms | 4 ms |
| 1 MiB | 16 | 1.00 MiB | 21 ms | 13 ms |
| 5 MiB | 80 | 5.00 MiB | 46 ms | 67 ms |
| 20 MiB | 320 | 20.01 MiB | 208 ms | 280 ms |

These numbers are for this emulator session and are not frozen benchmark artefacts; they should not be mixed with the paper's PC figures. They demonstrate the device code path works for the four sizes and that frame count/size match the formula.

## 6. Static and build checks

- `.\gradlew.bat :app:assembleDebug` and `:app:assembleRelease` succeed.
- `:app:assembleDebugAndroidTest` succeeds.
- APK artifacts in this session: debug 21,035,078 B; release 14,236,949 B (release signed with debug signing config for POC installation; release SHA-256 `5C705918CACF4197BDEB0E3515B6A920E6068DC9931F30A9F0AB3001E84985E4`).
- Manifest contains no internet/location/camera/storage permissions; NFC is optional hardware; `allowBackup=false`.
- `.\gradlew.bat :app:lintDebug` completes with **0 errors, 11 warnings** (dependency-update notices, one Compose `ModifierParameter` ordering warning, and minor test/resource notices). No lint error was suppressed. The warnings are non-blocking for this POC.

## 7. What was not tested

- Physical NTAG215 read/write on an NFC-capable phone, tag-loss/torn-write behavior, read-only tags.
- A second physical phone, Wi-Fi Direct, QR/hotspot/TCP transport, radio throughput, relay/distance tests.
- API 26–32 runtime behavior of the wrapped-software identity (the API 34 emulator used Keystore Ed25519); Keystore AES wrapping was tested directly.
- Side channels, memory dumps, flash forensics, wear-levelling/journal recovery, NIST SP 800-88 validation.
- Formal verification (no Tamarin model exists), measured AOTBC, TERA/CoRDe/FSKE.
- Battery/energy measurements or release-hardware benchmarks.
- Play Store/mass-device compatibility, OEM Keystore variations, unfolded/large-screen layouts. The UI was exercised at 1080×2400 (Pixel 6 AVD) only.

## 8. Reproducing the developer-mode checks

Enable Developer mode in Settings. Tap each **Run** button and wait for the summary. For failure conditions, use the AOTBC/clock presets described in [DEV_MODE.md](DEV_MODE.md); reset knobs afterwards. The audit log records the results. To re-run from the command line, use the JVM, Python and instrumentation commands above.
