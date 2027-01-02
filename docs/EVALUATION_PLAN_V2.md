> **v3/current-tree update (2027-01-02).** Current evidence: **164/164 JVM (17
> suites), 68/68 instrumentation (14 classes) on API 34 emulator, lint 0
> errors/14 warnings, Python v2 33/33, v3 10/10, archived revocation/recovery
> 130/130**; v2 vectors SHA-256 `4e109aa6…c053ea`, v3
> `97436a83…f44e06`. The plan still has **no hardware evaluation, no
> performance measurements, no baselines and no user study**. v3 adds
> `fske_ratchet_v3` (chain root retained for multi-view), signed AOTBC extra
> round, per-tap TERA, offline signed revocation, release anchor split and
> release TEE/StrongBox + app-level biometric policy; the app-layer one-pin/
> one-session/in-app-viewer/`FLAG_SECURE`/viewer-close cache controls are
> current. The old 85/85, 39/39 and 146/63 baseline numbers and the old APK
> hashes are historical. Normative wire rules: [PROTOCOL_V3.md](PROTOCOL_V3.md);
> limits: [SECURITY_V2.md](SECURITY_V2.md) §7.

# LETHE v2 — Evaluation Plan

Purpose: turn the implemented v2 Android product flow into paper-grade,
reproducible evidence without overclaiming. This plan distinguishes **what is
already run and archived** (Kotlin JVM tests, Python harness, cross-language
vectors, lint, APK builds, API 34 emulator instrumentation) from **what still
requires physical phones/NFC tags** (two-phone NFC/TERA/AOTBC/Wi-Fi Direct
measurements, H2 relay experiment, physical erasure/duress run) and from
**formal verification** (Tamarin model is a **DRAFT — NOT MACHINE-CHECKED**;
no lemma proved). If a mechanism is not exercised on the required hardware,
record "not tested (hardware unavailable)", never a pass.

**Status (current, 2027-01-02): NO hardware evaluation has been performed and
NO hardware/performance measurements, baselines or user study have been
collected** (no NFC/TERA/AOTBC/Wi-Fi Direct/StrongBox/TEE/BiometricPrompt
physical results, no performance numbers, no user study). AOTBC has no
empirical calibration; its inputs are sender-reported and a key-owning peer can
fabricate passing values. See `SECURITY_V2.md` §7 for the current residual
limits. Some sections below retain dated baseline numbers and older wording;
the current snapshot is this list.

Current snapshot (2027-01-02, app 2.0.0, versionCode 3, v2/v3 flow):

- JVM **164/164, 17 suites**: v2 core `V2ProtocolTest` 61 (26 invariants + 32
  named attacks + 3 additional), v3 `V3ProtocolTest` 9, `V3ExtraTeraTest` 6,
  `RealSessionV3ExtraTeraTest` 11, `TeraTapBindingTest` 6, `RevocationV3Test`
  7, `V3SelfTestTest` 2; sessions/hardening `RealSessionV2Test` 11,
  `RealSessionHardeningTest` 4, `ReplayHardeningTest` 4,
  `CeremonyGrantTest` 11, `UiStateTest` 6, `V2SelfTestTest` 3,
  `DataV2Test` 7, `HardwarePolicyTest` 7, v1 legacy `CoreProtocolTest` 5 +
  `RealSessionTest` 4.
- Instrumentation **68/68, 14 classes** on API 34 emulator
  (`lethe_api34(AVD) - 14`): `HardwarePolicyInstrumentationTest` 4,
  `KeystoreIntegrationTest` 4, `OneCeremonyPerTransferInstrumentationTest` 2,
  `ReplayStoreInstrumentationTest` 3, `RevocationStoreInstrumentationTest` 4,
  `SecureWindowInstrumentationTest` 1, `TwoPhoneLoopbackTest` 1,
  `TwoPhoneLoopbackV2Test` 1, `V2DataInstrumentationTest` 8,
  `VaultCoRDeIntegrationTest` 6, `VaultInAppOnlyTest` 2,
  `VaultIntegrationTest` 11, `VaultV2IntegrationTest` 16,
  `VaultV3IntegrationTest` 5.
- Python **v2 33/33** and **v3 10/10**; offline revocation/recovery
  **130/130** (archived). Vectors: v2 816,305 B SHA-256
  `4e109aa6…c053ea`; v3 839,547 B SHA-256 `97436a83…f44e06`; each identical in
  `tools/vectors/`, `app/src/main/assets/`, `app/src/test/resources/`.
- Lint **0 errors / 14 warnings**. APKs are built; current sizes/SHA-256 are
  owned by `STATUS.md`/`TESTING.md` and `docs/test-results/` (the debug APK
  may be rebuilt after the last UI commit). The old 21,045,844 B / `228C…`
  debug and 14,864,387 B / `A56C…` release hashes are historical.
- Product flow: v2/v3, `AppContainer`, `LetheViewModel`, `NfcScreen`,
  `DeviceScreen`, `TransferScreen`, `VaultScreen`, `SettingsScreen`,
  `DevScreen`, `HomeScreen`, `InAppViewer`, `CeremonyGrant`. No single-phone
  ceremony and no peer ring-paste fallback. v1 code retained only as legacy
  reference/tests.
- App-layer controls current: one ring pin per transfer (with own-ring TERA
  attestation after pin), one session per connection/object, in-app-only
  viewer with per-package cache deletion on viewer close, `FLAG_SECURE` +
  regression test, pre-accept GCM verification. Release has a separate issuer
  anchor (default has no live private key), requires TEE/StrongBox Ed25519 on
  API 33+ (API 26–32 fails closed) and an app-level biometric prompt; debug
  allows software/wrapped identity.
- Physical NFC NTAG215/TERA/AOTBC/Wi-Fi Direct/StrongBox/TEE/BiometricPrompt:
  **pending** (two test phones + two NTAG215 rings; procedure in
  `HARDWARE_TEST_GUIDE.md` and §7).

Hypotheses and their v2/v3 mapping:

| ID | Hypothesis | v2 implementation under test | Evidence type | Status |
|---|---|---|---|---|
| **H1a** | The v2/v3 core rejects the scripted adversarial battery and satisfies the positive invariants | `core/v2/*.kt`; `V2ProtocolTest` 61, `V3ProtocolTest` 9, `V3ExtraTeraTest` 6, `RealSessionV3ExtraTeraTest` 11, `TeraTapBindingTest` 6, `RevocationV3Test` 7; `check_v2_reference.py` (33 checks), `check_v3_reference.py` (10 groups), `test_revocation.py` (130 checks) | Deterministic pass/fail (JVM + Python) | **Done** (164/164 JVM, 33/33 v2, 10/10 v3, 130/130 revocation); deterministic evidence, not proof |
| **H1b** | Kotlin and Python are byte-identical for all committed v2/v3 wire formats | v2 reference/vectors and v3 `FskeRatchetV3`/`V3Extra`/`Revocation` vectors; `lethe_v2_vectors.json`, `lethe_v3_vectors.json` | Byte comparison + regenerated vectors | **Done** (v2 14/14 groups + Python 33/33; v3 Python 10/10; 3 identical copies each; hashes `4e109aa6…c053ea` / `97436a83…f44e06`) |
| **H1c** | The wired Android flow enforces ceremony/vault/CoRDe/time-lock/erasure/viewer/loopback behaviour on device | `VaultStoreV2`, `CoRDeStore`, `SealedKeySlotStore`, `RealSessionV2`, `CeremonyGrant`, `InAppViewer`, `InAppOnly` manifest guard; emulator instrumentation | Instrumented tests on API 34 emulator | **Done on emulator** (68/68, 14 classes); physical phone/release-device pending |
| **H2** | A measured AOTBC separates physical-tap sessions from relayed/remote attempts at threshold 0.7 without affecting key derivation | `V2.aotbcScore`, `AotbcInput`, hard gates + `TapExtraV3` extra round; `AotbcCollector` + `NfcScreen` wiring | Controlled experiment, classification metrics | **Not a valid security claim as stated:** AOTBC inputs are sender-reported/signed; hard gates and the signed extra round are real checks on signed inputs; receiver recomputes consistency only; spoofable by a key-owning peer; weights uncalibrated. No physical experiment. Treat as telemetry/heuristic. |
| **H3** | v2/v3 overhead (per-chunk key derivation, deterministic nonce, AAD, manifest/receipt HMAC, v3 ratchet, extra round when triggered, atomic file open) is acceptable on mobile hardware | `TransferV2`/`TransferV3` seal/open/verifyStaged, `FskeRatchetV3`, `KeysV2`/`KeysV3` | Latency, throughput, memory, energy proxy | Harness/spec only; **no current JVM or phone measurements collected**; the older v2-only benchmark UI is not a v3 or energy baseline |
| **H4** | Erasure and duress semantics hold in the cooperating runtime: final view destroys the key slot and denies re-access; the in-app-only viewer cache is cleared on viewer close (not on backgrounding while open); duress destroys all real slots except one designated reserved package and auto-opens it in the in-app viewer (one view consumed) | `VaultStoreV2` (`viewPackage`, `destroyAllExceptDecoy`, `clearOpenedPackage`, `validateDecoyPackage`), `CoRDeVaultOps`, `CoRDeStore`, `CoRDe.classify`, `InAppViewer`, UI gating | Instrumented device tests, observed state | **Emulator 68/68 covers vault/CoRDe/key destruction/auto-open/cache helper/viewer manifest/FLAG_SECURE/one-pin**; physical run pending. v3 `chainRoot` is retained for multi-view (key destruction only on final view). |
| **H5** | TERA detects lower-counter/rolled-back tag copies at the next check, within its TOFU/equal-at-pin/clone-window limits; v3 also binds a signed per-tap proof | `TeraV2.checkSelfAttest/checkPeerPin/parseAndVerify/checkSelfAttestForUpdate`, `TapTeraProof`, `NfcRing`, `TeraStore`, `NfcScreen`, `HandshakeV2` audit | Device tests with NTAG215 tags; counter logs | JVM/emulator store tests done; **physical NTAG215 run pending**; device-signed not issuer-signed; first contact TOFU; pin read accepts equal; session taps strict `>` and `>=` pinned; not clone-proof |

## 1. H1a — deterministic adversarial battery

**Procedure (already run; re-run for the paper build).**

1. Run `./gradlew testDebugUnitTest` (or `--tests` for a named suite); current
   XML is under `app/build/test-results/testDebugUnitTest/`; archived copies
   are under `docs/test-results/` (older archives are historical).
2. Run `python tools/check_v2_reference.py` (33 checks) and
   `python tools/check_v3_reference.py` (10 groups); capture output.
3. Record counts: **164/164 JVM, 17 suites** (v2 core 61; v3 9+6+11+6+7+2;
   sessions/hardening/ceremony 11+4+4+11+6; self-test/vector 3+2; data 7;
   hardware policy 7; v1 legacy 5+4), **33/33 v2**, **10/10 v3**,
   **130/130 revocation**, exit codes and exact commit hash.
4. Record emulator instrumentation separately (see §5/§8): **68/68, 14
   classes** on API 34 emulator (`lethe_api34(AVD) - 14`), 0
   failures/errors/skipped; physical hardware not covered.

**Metrics.** pass/fail per test; total pass rate (expected 164/164 JVM and
68/68 instrumentation if the tree is consistent); list of any failure with
stack trace. The earlier 85/85, 39/39 and 146/63 runs are historical.

**Sample size.** One deterministic run per build hash; repeat on a second
machine/JDK to catch environment dependence (record OS/JDK/Python/
`cryptography` versions).

**Honesty notes.** These are scripted, deterministic checks authored with
the protocol; they are not independent red-teaming, not statistical, and not
a proof. Report as "the scripted negative cases rejected in the JVM suite",
never "secure against attacks". `V3ProtocolTest`/`V3ExtraTeraTest`/
`RealSessionV3ExtraTeraTest` add the v3 negative cases; `attack32` covers
policy-digest mismatch in all `enforcePolicy` overloads.

## 2. H1b — cross-language conformance

**Procedure.**

1. Run `python tools/generate_v2_vectors.py` and compare SHA-256 of the three
   copies (`tools/vectors/`, `app/src/main/assets/`, `app/src/test/resources/`);
   `check_v2_reference.py` verifies byte equality. Final file: 816,305 B,
   SHA-256 `4e109aa6156e6f3133a962836d48890d87c43d651331a6c86c1a743079c053ea`.
2. From the Kotlin suite, confirm vector-driven assertions cover: vector
   fixture issuer and rings; identities; AOTBC cases; Tap1/Tap2 canonical
   bytes and signatures; response canonical bytes; session/master/manifest/
   receipt keys; FSKE chunk keys; flight frames (seal/open/staged); manifest
   and receipt MACs; PCCP policy digest, envelope signature, integrity, MAC;
   TERA record; CoRDe verifier/classify fixtures.
3. Record the vector file SHA-256 and schema version (2), and the number of
   vector groups/checks (schema, test_issuer, rings, identities, aotbc, taps,
   session, flight, pccp, tera, corde; 14 checks in `V2VectorChecks`).
4. Note issuer separation: the vector fixture issuer (seed
   `8df43a26…60e2`, pub `98e5a656…c8642`) is distinct from the debug factory
   issuer (seed `5e1f…cdef`, pub `95543b1e…e8dd416`) and is not pinned by the
   verifier.
5. **v3:** run `python tools/check_v3_reference.py`; compare the v3 vector
   hash and the three copies. Final file: 839,547 B, SHA-256
   `97436a83ea42f1cc0b5156b0eb16a77aa2e7975ecf53d74b4c4a9a6243f44e06`.
   `V3SelfTestTest` asserts the v2 hash is unchanged and the v3 hash is
   deterministic. The 10 v3 groups cover schema/copies/v2-hash preservation,
   identities/rings, ratchet schedule/continuity/direction, flight
   frames/AAD/MACs, open/verify negatives, envelope schedule compatibility,
   timestamped replay, per-tap TERA, AOTBC extra round/key binding/stripping,
   and revocation signature/update policy. `V3VectorChecks` drives the Kotlin
   vector assertions.

**Metrics.** number of byte-identical fields/groups; any mismatch; file
hashes. **Sample size.** One canonical fixture set per commit.

**Honesty notes.** Kotlin `createState` draws two independent CoRDe salts
(one per PIN); Python `create_pin_vault` uses one salt; vector fixtures encode
the chosen API (checked). Canonical JSON parity is tested by `invariant03`;
Unicode/float edge cases should be extended before claiming general parity.
The v3 vectors are engineering fixtures, not a proof of schedule equivalence;
the Kotlin/Python reference implementations are separate codebases and share
the same author.

## 3. H2 — measured AOTBC (physical experiment pending)

**Current state.** The app measures tap duration, accelerometer motion
variance, retries and TERA attestation (`AotbcCollector`, sampled during the
peer-ring NFC read in `NfcScreen`), signs the mandatory `meta.aotbc`, and the
receiver recomputes the formula. Hard gates fail closed immediately; a valid
score below 0.70 requires a fresh second verification tap and the signed
extra round before keys are derived (`HandshakeV2`, `V3Extra`). JVM tests
cover formula/negatives/missing-aotbc/hard gates/extra-round failures; emulator
tests cover collector behaviour with/without accelerometer and the UI
ceremony. **No physical relay or two-phone separation experiment has been
run.**

**Design (two-phone hardware run).** Two conditions: (a) physical tap between
two phones with NTAG215 rings; (b) relay/remote attempts (e.g., a third device
bridging or replaying taps without a physical tap; Wi-Fi Direct at distance).
For each attempt record the four inputs, computed score, `attestation` (TERA
present), and outcome at threshold 0.7. Vary: tap duration (fast < 80 ms,
normal 80–1500 ms, slow > 1500 ms), motion variance (still vs walking),
retries (0, 1, 2, 3), TERA present/absent.

**Metrics.** score distribution per condition (median, IQR, min/max);
acceptance rate at 0.7; false-accept (relayed accepted) and false-reject
(physical rejected) rates with Wilson 95% CIs; ROC/AUC if scores vary;
ablation of the 0.20/0.20/0.20/0.40 weights; effect of TERA absence (cap
0.6).

**Sample size.** ≥ 30 physical taps and ≥ 30 relay attempts per condition
cell; ≥ 100 per condition overall if feasible. Pre-register the threshold
(0.7) and avoid tuning on test data; if weights are recalibrated, report the
calibration set separately.

**Honesty notes (audit-corrected).** AOTBC is a sender-reported heuristic,
not a distance-bounding, relay-proof, or admission security mechanism.
Inputs are measured/signed by the sender; the receiver only recomputes
consistency against those self-reported values and never compares to its own
measurement; a malicious peer can sign fabricated passing values (red-team
forged score 0.985). `attestation` is a signed boolean in core, not bound to
TERA; the UI requires a valid TERA read and aborts if missing. The weights and
threshold are arbitrary and uncalibrated; one component can be arbitrarily
bad and still pass (e.g. 10000 ms tap / motion_var=1000 / 100 retries with
attestation=true → 0.8; 0 ms → 0.995). A relay experiment with a
modified/hostile sender cannot falsify the heuristic's security value because
the sender controls the inputs; report results only as telemetry. Never claim
"relay resistant" or "measured admission security control".

## 4. H3 — performance and overhead

**Offline harness spec (`tools/bench_v2.py` or Kotlin JVM harness; not yet
implemented in the tree — DevScreen has a v2 file-flight benchmark).**

- Language: Kotlin/JVM for the implementation under test; Python reference
  for cross-check only (not for performance claims).
- Warmup: 2 000 iterations for micro-ops; 2 full flights for file ops.
- Repetitions: micro-ops ≥ 10 000; file ops ≥ 10 per size (≥ 30 for 1 MiB
  and 10 MiB); report median, p95, min, max, IQR.
- File sizes: 0 B, 1 B, 65 535 B, 65 536 B, 65 537 B, 131 072 B, 1 MiB,
  10 MiB, 100 MiB (100 MiB optional on phone).
- Timed regions: `TapCodecV2.signMessage`, `LetheDeviceV2.audit` (via
  handshake), full handshake (`bootstrapTap`+`receiveTap`+`completeHandshake`),
  `KeysV2.chunkKey`, `TransferV2.sealBytes`, `openBytes`, `verifyStaged`
  (streaming file path), `sealFile`, `openFile`, `PccpV2.seal`,
  `PccpV2.enforcePolicy`, `TeraV2` create/verify, `CoRDe.createVerifier`/
  `classify`.
- Memory: for 100 MiB, measure heap delta after `System.gc()` before/after
  `sealBytes`/`openBytes`; note `openBytes` retains plaintext, `sealBytes`
  retains ciphertext+plaintext, `openFile` streams to disk. On Android use
  `Debug.getNativeHeapAllocatedSize`/profiler and report method.
- Energy proxy (phone): battery percent delta or `dumpsys batterystats` per
  condition; optional, label as coarse.
- Record device/SoC/API/JDK/build hash/governor/temperature.

**Metrics.** ms per op, MB/s (plaintext MB / elapsed s), chunks/s, bytes
overhead per chunk (33 bytes frame overhead), total ciphertext size,
memory peak, CPU time if available.

**Baselines.** v1 flight (`core/Transfer.kt` / v1 tests) for overhead
comparison at the same sizes; optionally raw AES-GCM without FSKE/AAD to
isolate HKDF+AAD cost. Keep v1 baseline clearly labelled (v1 uses random
nonces and a single key).

**Phone procedure.** Use the debug build with the DevScreen benchmark or an
instrumentation test; disable battery saver, keep screen on, record charging
state; run per file size in ascending order; discard first run after install;
note thermal throttling. Do not mix emulator and phone numbers.

**Sample size.** As above; report n per cell.

## 5. H4 — erasure and duress semantics

**Already covered on API 34 emulator (68/68 instrumentation, 14 classes).**

- `VaultV2IntegrationTest` (16): one-view/two-view erasure
  (`oneViewDestroysWrappingKeyAndSlotWhileCiphertextRemains`,
  `twoViewsAreEnforcedAndTheSecondDestroysTheKey`), expiry destruction,
  tampered ciphertext fail-closed and view consumption, tampered envelope/
  manifest/peer rejected before slot use, wrong viewer/recipient rejected,
  time-lock denial without consuming/destroying the slot, single-decoy
  invariant (`markDecoyEnforcesSingleDesignatedDecoy`), decoy survival
  (`decoyPackageSurvivesDestroyAllExceptDecoy`), failed-duress retry
  (`failedDuressDestructionIsRetriedAndLeavesDecoyIntact`), deletion and
  cache clearing.
- `VaultV3IntegrationTest` (5): v3 create stores `chainRoot` not master,
  multi-view sequential re-derivation then erase, schedule mismatch/tamper
  fail-closed, legacy v2 ingest; `VaultCoRDeIntegrationTest` (6): reserved
  package validation, confirmed destruction + auto-open, auto-open failure
  keeps real keys destroyed, per-package cache deletion,
  `secureWindow`/manifest guards (`SecureWindowInstrumentationTest` 1,
  `VaultInAppOnlyTest` 2) and the one-pin/own-attestation instrumentation (2).
- `V2DataInstrumentationTest` (8): CoRDe store setup/classify/persist/disable
  and corrupt-state fail-closed (`cordeCorruptStateFailsClosedAndCannotUnlock`).
- Current-tree app-layer controls (beyond the older R1 fix; all covered by the
  current 68/68 run and JVM suites):
  `OneCeremonyPerTransferInstrumentationTest` (one pin per attempt; failed/
  cancelled attempt burns it; own-ring attestation gate),
  `SecureWindowInstrumentationTest` (`FLAG_SECURE`),
  `VaultInAppOnlyTest` (no FileProvider/external handler),
  `VaultCoRDeIntegrationTest.clearOpenedPackageDeletesOnlyThatPackagesPlaintextCache`;
  `VaultV2IntegrationTest.clearingPlaintextCacheRemovesOpenedStageAndVerificationDirs`.
- R1 (historical UI/ViewModel fix):
  `LetheViewModel.disableCoRDe` requires re-entering the real PIN before
  disabling CoRDe/vault lock from Settings; duress or wrong PIN is rejected
  without disabling or unlocking. The current run is 164/164 JVM; lint 0
  errors/14 warnings; release seed scan 0 factory/test-key hits and 1
  expected anchor hit.
- `VaultIntegrationTest` (11) + `KeystoreIntegrationTest` (4) cover the
  underlying Keystore/wrapping/v1 vault path; `TwoPhoneLoopbackV2Test` (1)
  covers real-socket v2 session → vault one-view erasure.

**Physical phone procedure (pending).**

1. Create a package with `max_views=1`; view once; verify plaintext is
   delivered to the in-app viewer; verify (a) second view shows access
   denied/key destroyed; (b) the per-package wrapping alias is absent (debug
   log / strict `KeyStore.containsAlias` check); (c) slot file is
   zeroed/unlinked; (d) closing the viewer deletes `cache/opened/<pkg>/`, and
   no external viewer/FileProvider path exists; try a screenshot to confirm
   `FLAG_SECURE` blocks it. Repeat 5×; also `max_views=2` (two views, third
   denied), a v3 multi-view package (2 views), and expiry before view.
2. Crash injection: kill the process between successful decrypt and destroy;
   relaunch; confirm no new view and cleanup retry. Repeat 5×.
3. Duress: set real PIN, duress PIN, single designated reserved package; enter
   duress PIN; verify all real slots destroyed (debug), the reserved package
   is **auto-opened in the in-app viewer** after confirmed destruction and one
   of its views is consumed, real packages remain unreadable, notices are
   neutral, and the static copy/log/Dev/Settings surface behavior is checked
   honestly. Use a reserved package with ≥2 views if you want to see it again;
   with 1 view it is destroyed after auto-open. Then on a fresh package enter
   the real PIN and verify normal open; wrong PIN yields NONE; corrupt CoRDe
   state keeps the vault locked. R1: disabling CoRDe/vault lock from Settings
   requires re-entering the real PIN (`LetheViewModel.disableCoRDe`); a duress
   or wrong PIN is rejected without disabling the lock or unlocking the vault.
   Also check Home/top-bar package visibility while locked and after
   lock/restart, and that Dev/Transfer are gated. Repeat 5×.
4. Time-lock: send a package with `not_before` future (+1/+5 min); verify
   receiver accepts/stages and view denies "policy not yet valid
   (time-locked)" without consuming the slot, then succeeds after the time.

**Metrics.** pass/fail per observation; time from final view to confirmed
deletion (ms); number of retries; denial message; decoy-open latency; count
of real plaintext leaks (must be 0 in duress).

**Honesty notes (current).** Crypto-erase style only: deleting the Keystore
key is the defensible step. The decrypted copy is app-private and in-app-only;
the per-package `cache/opened/<pkg>/` copy is deleted when the viewer closes,
leaves or is backed out of, and the full cache is cleared at app start,
lock/duress, delete, vault clear, CoRDe setup/disable and Settings. It is
**not** cleared on backgrounding while the viewer is open, and already-viewed
plaintext can be photographed. No claim that NAND blocks are erased; no NIST
SP 800-88 claim; a camera, modified app, memory dump or external copy is
outside the guarantee. CoRDe is procedural and not undetectable if the real PIN
is coerced; auto-open consumes a view and is subject to the reserved package's
policy; static copy, logs and Dev surfaces have exposed the feature at audit;
the UI is a research prototype. Corrupt state fails closed (locked, classify
NONE). v3 `chainRoot` is retained in the KeySlot for multi-view, so a
pre-final-view key compromise exposes its chunks.

## 6. H5 — TERA behaviour (two-record NFC wired; physical run pending)

**Current state.** `NfcRing` reads/writes two NDEF records (ring 128 B + TERA
105 B) with strict validation and read-back; `TeraStore` stores own and
last-seen counters per `ring_hash16`; `NfcScreen` has `READ_PEER`,
`READ_VERIFY`, `WRITE_OWN`, `ATTEST_OWN`; `TeraV2` JVM tests cover layout/
rollback/replay/interrupted-attestation repair; v3 `TapTeraProof`/audit tests
(`TeraTapBindingTest`, `RealSessionV3ExtraTeraTest`) cover `meta.tera`,
strict `>`/pinned baseline and commit-after-gates; emulator tests cover the
store. The app also requires an own-ring attestation after pinning and before
a session. **Physical NTAG215 reads/writes, tearing and clone-window checks
are pending.**

**Procedure.**

1. Write ring + TERA(counter=0) to an NTAG215 (Device → Write ring + TERA to
   NFC tag); read back and verify; repeat 5× per tag; record NFC read/write
   ms and failures.
2. Owner self-attest (Device → Attest ring): verify counter equals local,
   increment to 1, write, read back; repeat 10×; record counter progression
   and local store.
3. Rollback: keep a copy of the counter=0 tag (or an old tag image written to
   a second tag); after self-attest to counter=1, present the old copy to
   peer pin; expect `checkPeerPin` rejection ("rollback detected"). Record
   counters and error.
4. Clone window: copy tag at counter=c, use copy at a second peer before
   owner increments; record whether accepted (expected: accepted — this is
   the honest limit); then increment and present copy; expect rejection.
5. Missing/tampered TERA: remove second record or flip a byte; the hardware
   UI flow requires a valid TERA read and rejects/aborts the NFC read when it
   is missing/invalid (it does not set `attestation=false` or score ≤ 0.6;
   that earlier documented path did not exist). Record the error. In the
   current v3 product every tap also carries `meta.tera`; the core audit
   verifies the 105-B record under the carrying ring and requires it. The
   historical v2 "core trusts the boolean and does not consult TERA" text is
   superseded.
6. Tearing/endurance (optional): interrupt write mid-record, observe NDEF
   validity and recovery; record failures; do not claim atomic tag writes.
7. Per-tap TERA / own attestation (v3): after pinning a peer ring at counter
   c, start a transfer without attesting your own ring → blocked by the
   own-attestation gate. Attest your ring (advance its counter) → transfer
   starts; the peer's audit requires the signed `meta.tera` counter to be
   strictly greater than its last-seen/pinned baseline. A signed tap carrying
   the old/equal counter is rejected fail-closed. Record counters and errors.

**Metrics.** detection rate (expected 100% for stale/rolled-back copies at
next check, deterministic); clone-window acceptance (expected 100% within
window); NFC latency; write failure rate; counter overflow not tested.

**Honesty notes.** TERA is device-self-signed (not issuer-signed) and detects
only **lower** counters relative to locally stored counters at the next
contact; first contact is TOFU (accepts any/stale counter), **pin reads** still
accept equal counters, simultaneous clones at the current counter pass;
**v3 session taps** require a strictly greater counter than last seen and
`>=` the pinned baseline, which narrows stale reuse but does not make TERA
clone-proof. Counters are plain SharedPreferences and identity reset clears
them (including peer last-seen); the tag is ordinary rewritable NDEF (no lock
bits) and physical NTAG215 behaviour is untested. It is not clone prevention
and does not replace the device key.

## 7. Two-phone measurement protocol (the two test devices + NTAG215 rings)

**Equipment.** Two physical Android phones; ≥ 2 NTAG215 tags (more for
rollback copies); debug APK (factory-enabled, documented test seed) or
release APK (operator-anchor rebuild; default release anchor has no live key)
with imported operator-provisioned ring images; for release, an API 33+
TEE/StrongBox device and a real biometric/device credential; USB for logcat;
optional stopwatch. Record: phone models, Android API, SoC, RAM, app build
hash, tag type/UID (public), release-anchor/operator-key status,
keystore/security level, date/time UTC, clock offsets between phones.

**Run matrix (minimum).**

| Factor | Levels |
|---|---|
| File size | 0 B, 1 B, 65 536 B, 65 537 B, 1 MiB, 10 MiB |
| Direction | A→B and B→A (at least one size each; full sizes one direction) |
| Link | Wi-Fi Direct if available; manual-IP TCP otherwise (record which) |
| Repetitions | ≥ 10 per cell (≥ 30 for 1 MiB and 10 MiB if time) |
| Policy | max_views=1; max_views=2; time-locked (future); expired; wrong recipient |
| Attack spot-checks | tampered frame, reordered frame, truncated file, forged manifest MAC, policy edit, wrong session, replay tap, stale tap, AOTBC < 0.7, TERA rollback |
| v3 data path | default `fske_ratchet_v3` (multi-view), per-tap `meta.tera`, own-ring attestation after pin, weak-tap second verification + signed extra round, revocation import |
| App-layer ceremony | one pin per attempt; failed/cancelled attempt burns it; second transfer needs re-read + re-attest; one session/connection |
| Viewer/window | view in in-app viewer; no share/export/external app; viewer close deletes `cache/opened/<pkg>/`; `FLAG_SECURE` blocks screenshot/recording (camera not blocked) |
| Erasure | after each permitted view: second-access denial + alias absence; cache copy gone after viewer close; full-cache clear |
| Duress | CoRDe real/duress/reserved package, confirmed real-slot destruction, auto-open reserved into in-app viewer (one view), neutral notices |
| Release policy | API 33+ TEE/StrongBox identity; API 26–32/non-hardware fail-closed; real BiometricPrompt on transfer/ring sign (debug bypasses); stock release rejects debug-factory rings |

**Per-run procedure.** Sync clocks; start logcat with a unique `run_id` tag;
perform NFC pin read of peer ring + TERA (record ms and AOTBC inputs);
second verification tap if required; own-ring attestation on each phone;
Tap1/Tap2 handshake + optional signed extra round (record ms); seal file
(record ms, bytes); send (record ms); receiver stage/verify (record ms);
accept (record ms); open in-app viewer (record ms); close viewer (record ms
and cache-absence); verify destruction (record ms and outcome); attempt
reuse/one-pin denial. Never log keys, PINs or plaintext. Save logcat + CSV row
per run.

**Raw-data format.**

CSV (one row per timed event, or one row per run with JSON `events` column):

```
run_id,date_utc,phone_model,android_api,soc,app_build,keystore_level,
role,peer_model,link_type,tag_id,file_name,file_bytes,chunk_count,
phase,start_elapsed_ms,end_elapsed_ms,duration_ms,result,error_code,
clock_offset_ms,nfc_note,thermal_note,battery_pct,notes
```

JSON lines alternative:

```json
{"run_id":"20270101-001","date_utc":"2027-01-01T20:00:00Z","device":{"model":"...","api":34,"soc":"...","build":"<sha>","keystore_level":"software"},"peer":{"model":"...","link":"wifi_direct"},"tag":{"uid":"...","type":"NTAG215"},"file":{"name":"test-1MiB.bin","bytes":1048576,"chunks":16},"events":[{"phase":"seal","start_ms":1234.5,"end_ms":1260.1,"result":"ok"},{"phase":"send","start_ms":1260.2,"end_ms":1310.0,"result":"ok"}],"result":"ok","notes":""}
```

Store raw files under `docs/eval/raw/` (new directory, not created by this
doc) with a README describing the build and procedure. Compute summaries with
a script and keep the script alongside.

**Sample sizes.** Minimum 10 runs per (size, direction) cell; 30 for headline
sizes (1 MiB, 10 MiB); 30 physical vs 30 relay for H2; 5 repeats for each
erasure/duress/TERA case. Report n, median, IQR, min, max; for pass/fail give
counts and Wilson CI if generalising.

## 8. Device and radio matrix

| Layer | Emulator (existing, API 34) | Two phones (target) | Notes |
|---|---|---|---|
| Android API 34 emulator (one instance) | v2/v3 app + **68/68** instrumentation (14 classes) | — | Keystore reported `software`; no NFC; no Wi-Fi Direct; loopback TCP only |
| Phone A (API ?, model ?) | — | required | fill in |
| Phone B (API ?, model ?) | — | required | fill in |
| NFC NTAG215 (ring only) | not possible | required | v1 legacy path; v2 uses two records |
| NFC NTAG215 (ring + TERA) | not possible | required for H5 | two-record code implemented; v3 per-tap proof + own-attestation run pending |
| Wi-Fi Direct | untested | preferred | group formation; link encryption is transport-only |
| Manual-IP TCP | exercised on emulators (`TwoPhoneLoopbackV2Test`) | fallback | plain TCP, hostile link |
| Release hardware/BiometricPrompt | emulator reports `software`; debug policy only | required for release validation | API 33+ TEE/StrongBox + real prompt; API 26–32 release fail-closed |
| v3 extra round / revocation / in-app viewer / `FLAG_SECURE` | JVM + architecture/model-level and manifest/flag tests; no Compose viewer media runtime test | record on hardware | `FLAG_SECURE` regression test exists; a camera is not blocked |
| Bluetooth/QR | not implemented | not in scope | do not claim |

Record for each: OS/API, SoC, RAM, NFC chipset/NDEF support, Wi-Fi Direct
support, screen state, battery, thermal state, date.

## 9. Offline benchmark harness specification (implementation checklist)

Create `tools/bench_v2.py` (Python reference only for sanity) and a Kotlin
JVM benchmark (e.g. `app/src/test/java/.../V2Benchmark.kt` or a Gradle task);
DevScreen currently has a v2 file-flight benchmark UI for on-device runs. It
does **not** benchmark the v3 ratchet, per-tap TERA/extra round, or release
hardware; do not present v2 numbers as v3/energy/baseline results.

1. Deterministic fixtures: fixed keys/rings from `generate_v2_vectors.py`
   (public test material only); no randomness in timing loop except where
   the operation requires it (pre-generate ephemeral keys if measuring pure
   seal).
2. Timers: `System.nanoTime()`; wrap each op; subtract nothing; report
   wall-clock; optionally `ThreadMXBean` CPU time.
3. Iterations: warmup 2 000; measure 10 000 for micro-ops; 10/30 for file
   ops; GC hint between file ops; record `Runtime` memory before/after.
4. Output JSON with `{commit, jdk, os, cpu, op, size_bytes, n, median_ms,
   p95_ms, min_ms, max_ms, iqr_ms, throughput_mb_s, mem_delta_bytes}` and a
   CSV twin.
5. Include v1 baseline (`core/Transfer.kt`) and raw-AES baseline if easy;
   label algorithms and whether nonce is random vs deterministic.
6. Do not benchmark the Python reference for performance claims; use it only
   for cross-checks.

## 10. Tamarin / formal verification status

- Draft artefacts: `verification/tamarin/lethe_v2.spthy`, `README.md`,
  `run.sh`, `Makefile`; `verification/README.md`.
- Status: **DRAFT — NOT MACHINE-CHECKED** (tamarin-prover unavailable in the
  build environment; no `output.txt`; no lemma proved). The draft reflects
  implemented fixes (policy-digest recomputation, mandatory/measured AOTBC
  gate, single designated decoy / CoRDe branch, TERA counter, time-lock
  semantics) at symbolic level only. **It does not model the v3 addendum**
  (`fske_ratchet_v3`, signed extra round/key binding, per-tap TERA binding,
  revocation, release anchors/hardware/biometric policy, or the app-layer
  controls); those remain without any formal model or proof.
- Run protocol per `TAMARIN_PLAN_V2.md` §8 once Tamarin is available; archive
  version, command, date, commit and per-lemma results; report failures/
  counterexamples honestly.
- No paper/patent/UI/claim-ledger statement may say "formally verified",
  "Tamarin-proven" or "machine-checked" until a clean archived run exists.

## 11. How this integrates into the paper

- **Table T6** reports two-phone median/IQR per file size for handshake,
  seal, send, stage, accept, view, erase, with n and build hash.
- **Figure** plots throughput vs file size for v1 vs v2 and seal vs open;
  annotate chunk count and 33-byte frame overhead.
- **Table** for H1a/H1b/H1c: test counts (164 JVM/17 suites, 68 emulator
  instrumentation/14 classes, 33 v2 Python checks, 10 v3 groups, 130
  revocation checks, 22/30/14 self-test, 14 v2 vector checks, 22/30/14 and
  v3 groups), vector counts/hashes, pass/fail, commit. Do not present these as
  proofs or as independent validation.
- **Table** for H2: confusion matrix / acceptance rates with CIs and the
  honest note that AOTBC inputs are measured on the sender's phone and
  self-reported; physical experiment pending.
- **Table** for H4/H5: observed outcomes (destroyed/denied, duress/decoy,
  rollback rejected, clone window accepted) with emulator vs physical phone
  separated and "not tested (hardware unavailable)" where applicable.
- **Limitations** section repeats the current honesty notes verbatim:
  deterministic battery ≠ proof; no formal verification (Tamarin draft not
  checked, v3 not modelled); AOTBC admission heuristic + signed extra round is
  not relay/distance proof; TERA clone/TOFU window; CoRDe procedural and UI
  research prototype; crypto-erase not NAND sanitisation; in-app viewer cache
  cleared on close but not on backgrounding while open; classical crypto;
  best-effort wiping; physical hardware/release TEE/StrongBox/BiometricPrompt
  validation pending; v3 `chainRoot` retained for multi-view; viewPackage
  metadata-default cooperation; multi-policy primary binding; release default
  anchor has no live key and release is debug-signed.

## 12. Execution checklist (ordered)

**Current update (2027-01-02):** H1a/H1b/H1c deterministic evidence is current
(164/164 JVM, 68/68 instrumentation, Python 33/33 + 10/10, revocation
130/130), but **no hardware measurements, performance measurements, baselines
or user study have been collected**. v3 code/tests and app-layer fixes are in
the tree; see `STATUS.md`/`TESTING.md` for the exact final counts/hashes. The
old audit findings remain relevant as limits (AOTBC heuristic/spoofable, TERA
TOFU/equal-at-pin, CoRDe procedural, release default anchor no live key,
in-app cache lifecycle, etc.). Do not present this plan as completed
evaluation.

1. **Current evidence:** archive H1a/H1b/H1c results (164/164 JVM, 68/68
   emulator instrumentation, Python v2 33/33 and v3 10/10, revocation 130/130,
   v2/v3 vector hashes `4e109aa6…`/`97436a83…`, lint 0 errors/14 warnings,
   current APK hashes) with the commit hash and test-environment details. The
   old 85/85, 39/39 and 146/63 numbers are historical.
2. **Done (code):** integration fixes from `REVIEW_V2_FINAL.md` plus the
   current v3/app-layer work (v3 ratchet, extra round, per-tap TERA,
   revocation, release anchor/hardware/biometric policy, one pin/one session,
   in-app viewer, cache clear on close, `FLAG_SECURE` + test, pre-accept GCM,
   early wipe, CoRDe auto-open, Security & limits card).
3. Run offline JVM benchmarks on a laptop/desktop; record JDK/CPU.
4. Run the two-phone plan on the two test phones and NTAG215 tags; save raw CSV/JSON +
   logcat + README (NFC/TERA/per-tap TERA/extra round/AOTBC/Wi-Fi Direct/
   CoRDe/time-lock/revocation/viewer/FLAG_SECURE/one-pin). Include a release
   run on API 33+ TEE/StrongBox with a real BiometricPrompt if available.
5. Run H2 relay experiment only as telemetry (sender-reported AOTBC cannot
   establish relay resistance); otherwise mark H2 as future work and do not
   claim it. Redesigning AOTBC around receiver-side/authenticated proximity
   evidence would be a new design, not current code.
6. Run Tamarin when available and archive results; until then mark formal
   verification as not performed / draft only. Note no game-based security
   definitions/reductions exist yet.
7. Only after hardware evaluation, baselines/performance measurements, a
   real formal model/proofs and a CoRDe user study would a research-paper
   claim be defensible; otherwise target an engineering/systematisation
   report per `PAPER_NOTES_V2.md` §10.
