> **Post-audit remediation update (2027-01-02):** after the independent audit [docs/AUDIT_LEAD_2027-01-02_FINAL.md](docs/AUDIT_LEAD_2027-01-02_FINAL.md) (final re-audit: PASS) · [docs/AUDIT_LEAD_2027-01-02.md](docs/AUDIT_LEAD_2027-01-02.md), the two user-reported defects are fixed and the auditor's release blocker is closed. **One ring read now authorises exactly one transfer:** `CeremonyGrant` is consumed at session start, the whole ring/TERA/AOTBC/extra pin is cleared (`withCeremonyConsumed`), every terminal path clears it, and starting also requires your own ring's TERA attestation since the pin. **Files now open only in LETHE's in-app viewer:** `openDecryptedWith`, the FileProvider declaration and `file_paths.xml` are removed; `InAppViewer` renders text/image/PDF/audio/video/hex from app-private cache, and closing it deletes the decrypted cache copy; CoRDe auto-open uses the viewer. `FLAG_SECURE` is restored and has an instrumentation regression test. Session hardening adds early key/ephemeral wipe, pre-accept GCM verification, `expectedPeerName`, TERA commit ordering and KeySlot copies. Vector bundles are pinned to LF (`.gitattributes`), fixing the Windows-only `V3SelfTestTest` failure. The UI got the Liquid Glass restyle; main-UI development-phase notes were removed while Developer mode is unchanged; Settings now carries a concise **"Security & limits"** card (8 bullets), and Home/Transfer/Vault labels were updated to tap telemetry/AOTBC heuristic, per-chunk key ratchet, and app-enforced not-before gate (Home footer: "Security & limits in Settings"). **Final evidence:** **164/164 JVM (17 suites), 68/68 instrumentation on API 34 emulator `lethe_api34` (14 classes), lint 0 errors / 14 warnings, Python v2 33/33, v3 10/10, revocation 130/130**; debug APK 23,996,082 B SHA-256 `942FB9D20983FC304B8EC508993F3C68FF4872CC4B5B165B5FE73420E13C371B` (17:08:11 build, after the UI claims pass), release APK 16,404,608 B SHA-256 `EFB129FD326ABCEB34EBB28B7225DCEC5728C312238F012BA6713DA748202E28` (16:15:25 build, final rebuild after the UI claims pass). Exact hashes, commands and archived XML/lint/seed-scan evidence: [docs/TESTING.md](docs/TESTING.md); change log and residual limits: [docs/REMEDIATION_2027-01-02.md](docs/REMEDIATION_2027-01-02.md) and [docs/STATUS.md](docs/STATUS.md). **Final build note:** the final rebuild is complete; both APK hashes above and the evidence have been re-synced.

**Download:** [LETHE Android v2.0.0 (POC build)](https://github.com/NoahxCS/Lethe-Android-App/releases/tag/v2.0.0) — debug APK (factory-enabled) and release APK (verifier-only); both debug-signed. **Session handover notes:** [SESSION_NOTES_2027-01-02.md](SESSION_NOTES_2027-01-02.md) · **Source/upstream:** [SOURCE.md](SOURCE.md).

# LETHE v2/v3 — Android

> **The ring has never seen the file.**
> A wearable-NFC-anchored, offline file-exchange prototype whose session key is derived on both phones, never transmitted, and whose per-package wrapping key can be destroyed after the last permitted view.

This is the **LETHE v2/v3** Android research prototype (`versionName 2.0.0`, `applicationId com.projectlethe.app`, versionCode 3). It is the Android port of the protocol described in the [paper build-state dossier](https://blogs.benedictchacko.tech/blog/lethe-cryptographic-erasure) and the upstream Python reference. LETHE keeps the real cryptography (Ed25519, X25519, HKDF-SHA256, AES-256-GCM) and implements a versioned v2 protocol plus an additive v3 schedule/extra-round/TERA layer: a debug-factory / release-verifier build split, a device-signed TERA counter record, a sender-reported AOTBC heuristic with hard gates and a signed extra round, a procedural CoRDe duress PIN + decoy branch, pre-accept GCM verification, one-shot ring-pin ceremony, an in-app-only viewer, and a **hardware-only product flow** (two phones + two NTAG215 rings).

**Audit status (2027-01-02):** the independent conformance & claims audit [docs/AUDIT_LEAD_2027-01-02_FINAL.md](docs/AUDIT_LEAD_2027-01-02_FINAL.md) (final re-audit: PASS) · [docs/AUDIT_LEAD_2027-01-02.md](docs/AUDIT_LEAD_2027-01-02.md) supersedes the earlier five internal adversarial audits ([docs/AUDIT_SUMMARY_V2.md](docs/AUDIT_SUMMARY_V2.md), kept as history). Bottom line: the primitives, byte formats and v2/v3 flows are real and byte-consistent; the auditor found the two user defects already fixed at the mechanism level in the working tree, plus a `FLAG_SECURE` regression that was restored during the audit and is now regression-tested. The app is **not** formally verified, **not** post-quantum, **not** hardware-validated, and not safe for real secrets. The auditor's residual limits (hardware untested, demo issuer, debug-signed release, AOTBC heuristic, no formal proof, FSKE chainRoot retained for multi-view, no NIST sanitisation, TERA not clone prevention, CoRDe procedural, offline revocation, app-enforced time-lock, unsigned `meta.json`, plaintext already viewed can be photographed) remain documented in [docs/STATUS.md](docs/STATUS.md) §3. The independent final re-audit addendum [docs/AUDIT_LEAD_2027-01-02_FINAL.md](docs/AUDIT_LEAD_2027-01-02_FINAL.md) is **PASS for the scoped final app** with no remaining Blocker or High findings.

**Current verification snapshot:** **164/164 JVM tests (17 suites)**, **68/68 Android instrumentation tests (14 classes) on API 34 emulator `lethe_api34`**, **lint 0 errors / 14 warnings**, Python v2 **33/33**, v3 **10/10**, revocation/recovery tool **130/130**, root v1 **15/15 + 15/15 + pass/pass**. Debug APK 23,996,082 B SHA-256 `942FB9D2…E13C371B` (17:08 build, after the UI claims pass); release APK 16,404,608 B SHA-256 `EFB129FD…48202E28` (16:15 final build, after the UI claims pass). Physical NFC ring reads/writes, TERA writes on real NTAG215 tags, accelerometer AOTBC on a real hand tap, Wi-Fi Direct group formation, StrongBox/TEE and BiometricPrompt have **not** been validated on physical phones — that test is pending. See [docs/TESTING.md](docs/TESTING.md) and [docs/HARDWARE_TEST_GUIDE.md](docs/HARDWARE_TEST_GUIDE.md). **Physical two-phone validation: pending. Formal verification: none (Tamarin model is a draft, not run).**

---

## Screens

| Home | Two-phone transfer | Vault |
|---|---|---|
| ![](docs/screenshots/01-home.png) | ![](docs/screenshots/02-two-phone-transfer.png) | ![](docs/screenshots/03-vault-empty.png) |

| Device & ring | Security & limits | Developer test bench |
|---|---|---|
| ![](docs/screenshots/04-device-ring.png) | ![](docs/screenshots/05-settings-security-limits.png) | ![](docs/screenshots/06-developer-testbench.png) |

The screenshots were captured from the final debug build on the API 34 emulator.
`FLAG_SECURE` is set in the delivered app, so a throwaway QA build was used for
capture only; the delivered source has the secure flag enabled and a regression
test for it. The older v1 screenshots are kept under `docs/screenshots/v1-legacy/`.

---

## What is in v2/v3 — and what it is not

| Area | What is implemented | Honest limits |
|---|---|---|
| **Debug factory / release verifier split** | Verifier builds pin only the 32-byte issuer public key. Only **debug factory builds** (`LETHE_FACTORY_MODE=true`) compile the documented test issuer seed so one test phone can provision rings for the other. Release builds are verifier-only and pin a **separate** default release anchor (`8fe343fc…9f44`, no private key stored); they import a factory-provisioned 128-byte ring image and cannot mint rings. `-PletheReleaseIssuerPub` / `LETHE_RELEASE_ISSUER_PUB` overrides the anchor; the build guard rejects a malformed value or the debug test key. `tools/issuer_cli.py` models the offline factory CLI, including `revoke`, `verify-revocations`, `show-revocations` and `recover`. | **Not a production trust anchor.** The debug seed is public test material; the default release anchor has no live private key, so real release provisioning requires rebuilding with an operator-generated key. No HSM, offline custody or production key rotation is implemented. Release assets still contain committed **v1/v2/v3 public vector-fixture test seeds** (separate, unpinned). |
| **Tap transcripts** | Domain-separated `LETHE-TAP-v2` canonical transcript with length-prefixed fields; strict JSON decode; full-transcript challenge response `LETHE-RESPONSE-v2` binding the Tap1 hash, challenge, receiver id, receiver ring and session id. v1 and v2 signatures do not interchange. Signed taps travel over the TCP/Wi-Fi Direct peer link; NFC carries the ring+TERA pin. | Byte formats match the Python reference; deterministic tests are not a security proof. Relay resistance is not achieved (AOTBC is a heuristic). |
| **Key schedule / per-chunk subkeys** | X25519 → HKDF-SHA256 gives `masterKey`, `manifestKey`, `receiptKey` under distinct v2 domains. Each 64 KiB chunk gets a per-chunk HKDF subkey with deterministic nonce and 164-byte AAD binding session, sender/receiver pubkeys, policy digest, filename hash, chunk index and total chunks. **v3** adds a one-way per-chunk ratchet (`fske_ratchet_v3`) that is the default for new sessions; v2 remains selectable. | **v2 is not forward-secret** (per-chunk HKDF rooted in `masterKey`, wrapped in the KeySlot until erasure). **v3 retains `chainRoot` in the KeySlot** so multi-view packages can replay the ratchet; compromise of the stored chain root before the final view exposes all chunks. Live `K_{i+1}` compromise does not reveal past chunks. Not unrestricted forward secrecy. Wiping is best-effort. |
| **Authenticated manifest and receipt** | HMAC-SHA256 `manifestMac` under `manifestKey` over domain, session, size, chunk count and ciphertext digest; receipt MAC under `receiptKey`. Both verified constant-time before plaintext is released. | Standard keyed MACs; best-effort key wiping only. |
| **PCCP v2** | Signed canonical JSON policy metadata with `policy_digest` (recomputed and bound into every frame AAD), session binding, view/expiry/not-before predicates, multi-policy selection, cryptographic `recipient_pub` (hex device key or `"*"`), destruction mode. `enforcePolicy` rejects a `policy_digest` that does not match the signed policy set. | Standard signed metadata + AAD composition, **not a novel primitive**. Multi-policy additional recipients are exercised in core/vault tests only; the two-phone primary policy is bound to the pinned peer key. `"*"` + concrete label is label-only (labels are not authenticated). The `not_before` "time-lock" is an **app-enforced view gate**, not a cryptographic time-lock: the receiver holds the key before `not_before`. |
| **TERA** | A device-signed counter record (`application/vnd.lethe.tera`, 105 bytes) in a second NDEF record on the same NTAG215 tag. Every tap carries signed `meta.tera`; owner self-attest increments it; peer pin/session rejects a counter lower than the last seen for that ring and below the pinned baseline. The app requires the owner's own ring attestation since the pin before starting a transfer. | **Not clone-proof.** It is a signed monotonic counter in a rewritable NDEF tag with local rollback evidence only: first contact is TOFU (accepts any/stale counter), **equal counters are accepted**, a simultaneous clone at the current counter is undetectable, the tag remains writable, counters are stored in plain SharedPreferences, and identity reset clears counters. Not issuer-signed. Physical NTAG215 behaviour is untested. |
| **AOTBC (sender-reported heuristic)** | `meta.aotbc` is mandatory; hard admission gates (`attestation==true`, `tap_ms` 50–5000, `motion_var ≤ 0.5`, `retries ≤ 3`); `trust_score` in [0,1] must equal the recomputed formula score; fail-closed below 0.70; never an HKDF input. A valid score below 0.70 requires a signed extra verification round (`TapExtraV3`, fresh challenge/nonce, transcript hash bound into v3 keys); the extra round is required or the session fails closed. The honest app measures NDEF read time, accelerometer variance, retries, and an `attestation` boolean. The default `DEFAULT_AOTBC` core helper was removed; callers must pass explicit inputs. | **Not a security or admission control.** Inputs are self-reported and signed by the sender; the receiver only recomputes consistency, never compares against its own measurement. A malicious peer holding its key can sign fabricated values that pass. Weights are arbitrary, no empirical calibration, one bad component can still pass. The extra round is liveness/freshness/transcript-binding, not a relay/distance proof. |
| **CoRDe (procedural duress PIN + decoy; UI: "Vault lock / two PINs + one reserved package")** | PBKDF2-HMAC-SHA256 primary/real and secondary/duress PIN verifiers (disabled by default, constant-work classification, corrupt state fails closed locked). Primary PIN unlocks; secondary PIN calls `destroyAllExceptDecoy(decoyId)` (destroys every other package KeySlot and sweeps orphan `.slot` files, each confirmed), clears caches, then auto-decrypts the single pre-designated reserved package under normal policy (one view consumed) and opens it in the **in-app viewer**. `markDecoy` enforces the single-decoy invariant; disabling requires the primary/real PIN. PIN min length 6 + confirmation fields; UI/claim/log copy neutralized; `visiblePackages` hides packages while locked; Developer route blocked while locked. | **Procedural, not undetectable.** Revealing the primary/real PIN defeats it. No unlock rate limit beyond the 500 ms failed-attempt delay; decoy exemption uses unsigned `meta.id` (local tamper outside model); duress deletion is non-atomic; no coercion usability study. Auto-open failure leaves real keys destroyed and reports a generic error. |
| **Pre-accept GCM verification** | Receiver stages ciphertext, checks size, digest, manifest MAC, envelope signature, peer ring pin, recipient pub, session and policy, then verifies **every GCM tag with a discard sink before sending the authenticated receipt** or accepting into the vault. Time-locked policies (`not_before` in the future) are accepted and staged at receipt; the lock is enforced at view time without consuming or destroying the slot. | App-level view gate at receipt; once a view is taken, the decrypted copy lives in app-private cache only until the viewer closes (see viewer/erasure below). |
| **One ring read = one transfer** | `CeremonyGrant` is a one-shot, synchronized grant; the ViewModel consumes the full pin (ring, TERA baseline, AOTBC, extra tap) at session start and `withCeremonyConsumed()` clears it. Success, cancel, discard and failure all leave the pin spent; a second transfer needs a new NFC read. `SingleUseChannels` and `RealSessionV2.used` prevent a session/connection from carrying a second transfer. Own-ring TERA attestation since the pin is required before starting. | No ViewModel/Compose end-to-end test of the complete Home→Transfer→DONE→second-attempt flow yet. The UI shows **Ring pin used** and changes the button to **Read the ring again**. |
| **In-app-only viewer** | No FileProvider, no `openDecryptedWith`, no external `ACTION_VIEW`/share/export. `InAppViewer` renders text, image, PDF, audio, video and hex/binary, resolves paths only under `cache/opened/<packageId>/`, and offers no clipboard copy-out. Closing the viewer (or back/leave/lock/duress/delete/app start/Settings) deletes the decrypted cache copy. CoRDe auto-open lands in the viewer. `FLAG_SECURE` is set and regression-tested. | No Compose/instrumentation test that drives the viewer overlay; media paths are not device-tested; cache is not cleared on backgrounding while the viewer is open; plaintext already on screen can be photographed. |
| **Seed hygiene** | The vector-fixture issuer is distinct from the debug factory issuer. The debug factory seed is compiled into the debug BuildConfig (and therefore the debug DEX; also present in documented test files). The release APK contains **no factory seed and no debug test issuer public key**; it contains the release anchor public key in DEX. | Release assets contain `lethe_v2_vectors.json`, `lethe_v3_vectors.json` and legacy `lethe_vectors.json` — public, unpinned test material. The release anchor is not a live production key. |
| **Hardware-only flow** | The only product flow is two phones + two NTAG215 rings: NFC ring+TERA pin with local AOTBC telemetry, Wi-Fi Direct or manual-IP TCP, signed v2/v3 taps, envelope + chunk flight, receiver vault acceptance, one-view key destruction, CoRDe PIN gate, in-app viewer. Single-phone simulation, virtual peer and the **peer** ring-paste fallback are removed; `CeremonyScreen.kt` and `domain/CeremonyRunner.kt` are deleted. Own-ring image import remains for provisioning. | Physical hardware never validated. Release verifier-only fresh-install provisioning shows the device public key for requesting a ring and an **Import ring image** field. |

Full wire specification: [docs/PROTOCOL_V2.md](docs/PROTOCOL_V2.md) (v2). Security analysis and claim ledger: [docs/SECURITY_V2.md](docs/SECURITY_V2.md). Consolidated audit verdict: [docs/AUDIT_SUMMARY_V2.md](docs/AUDIT_SUMMARY_V2.md). Independent 2027-01-02 audit: [docs/AUDIT_LEAD_2027-01-02_FINAL.md](docs/AUDIT_LEAD_2027-01-02_FINAL.md) (final re-audit: PASS) · [docs/AUDIT_LEAD_2027-01-02.md](docs/AUDIT_LEAD_2027-01-02.md).

---

## What the audits said (short version)

See [docs/AUDIT_LEAD_2027-01-02_FINAL.md](docs/AUDIT_LEAD_2027-01-02_FINAL.md) (final re-audit: PASS) · [docs/AUDIT_LEAD_2027-01-02.md](docs/AUDIT_LEAD_2027-01-02.md) and [docs/AUDIT_SUMMARY_V2.md](docs/AUDIT_SUMMARY_V2.md) for evidence tables and remediation status.

- **Real and checked:** Ed25519/X25519/HKDF-SHA256/HMAC-SHA256/AES-256-GCM usage, signed tap transcripts with domain separation and full-transcript response, 164-byte AAD, deterministic per-chunk key/nonce, manifest/receipt MACs, strict stream parsing, pre-accept GCM verification, policy digest/session binding, KeySlot wrapped-key destruction, fail-closed corrupt CoRDe state, byte-identical Kotlin/Python vectors, the scripted JVM/Python test counts, and the v3 ratchet/extra-round/per-tap-TERA/revocation layers.
- **Heuristic / procedural:** AOTBC (sender-reported admission heuristic with arbitrary weights; extra round is not distance proof), TERA (signed counter with local rollback evidence, TOFU/first-contact and equal-counter caveats), CoRDe (procedural duress PIN + single decoy, not undetectable).
- **Fixed in the current tree (2027-01-02):** the ring pin is one-shot per transfer; the external viewer/FileProvider path is gone and viewing is in-app only; `FLAG_SECURE` is restored and regression-tested; the decrypted cache copy is cleared on viewer close; the release trust anchor is split from the debug test key; offline recovery exists; `DEFAULT_AOTBC` defaults were removed; the claim ledger was removed from Settings and replaced by a concise **"Security & limits"** card (8 bullets); Home/Transfer/Vault labels now use tap telemetry/AOTBC heuristic, per-chunk key ratchet and app-enforced not-before gate.
- **Still not true (kept as limits):** unrestricted forward secrecy with multi-view retained keys; clone-proof TERA; undetectable coercion resistance; production issuer trust; formal verification; hardware validation; NIST physical sanitisation; post-quantum security; independent human/third-party review; novelty as a cryptographic research contribution (low novel delta, standard composition).
- **Novelty / patent / paper:** low novel delta; standard composition of known art; patent draft overstated (broad omnibus claim, claim/code mismatches, §101/§103 risk); not a proven research contribution without formal proofs, hardware evaluation, baselines and user study. An engineering/systematisation report is defensible. Recommended: defensive publication, or a narrow provisional only after a real prior-art search and attorney review. No legal opinion.

---

## Architecture map

```
app/src/main/java/com/projectlethe/app/
  core/        v1 wire-protocol code (Tap/Handshake/Keys/Transfer/Policy) retained for legacy tests;
               shared primitives Crypto/Ring/KeySlot/LetheException/helpers are used by v2/v3
  core/v2/     V2, TapV2, KeysV2, HandshakeV2, PolicyV2, TransferV2, TeraV2, CoRDe,
               FskeRatchetV3, Revocation (v2/v3 pure-JVM logic; KeysV2.IssuerV2 BuildConfig wiring)
  data/        PocIssuer (factory/verifier split), RingStore, NfcRing (ring + TERA NDEF),
               TeraStore, AotbcCollector, CoRDeStore, CoRDeVaultOps, VaultStoreV2, SealedKeySlotStore,
               IdentityStore, KeystoreCrypto, HardwarePolicy, RevocationStore, VaultStore (v1 legacy),
               DevLog, DevSettings
  link/        FrameChannel (SingleUseChannels), PeerLink, WifiDirectManager, RealSessionV2
               (+ v1 RealSession legacy)
  domain/      CeremonyGrant (one-shot ring-pin ceremony grant)
  ui/          Compose UI: LetheRoot, LetheViewModel, LetheUiState, Home, Transfer, Nfc,
               Vault/Package, Device, Settings, Dev, OpenOutcome, InAppViewer, Components, UiFormat
  selftest/    ProtocolSelfTestV2, ProtocolAttackBatteryV2, V2VectorChecks; v1 batteries retained
  app/src/test/java/com/projectlethe/app/
               V2ProtocolTest, V2SelfTestTest, RealSessionV2Test, DataV2Test, V3ProtocolTest,
               V3ExtraTeraTest, V3SelfTestTest, RealSessionV3ExtraTeraTest, TeraTapBindingTest,
               RevocationV3Test, ReplayHardeningTest, RealSessionHardeningTest, CeremonyGrantTest,
               UiStateTest, HardwarePolicyTest, CoreProtocolTest (v1), RealSessionTest (v1)
  app/src/androidTest/java/com/projectlethe/app/
               V2DataInstrumentationTest, VaultV2IntegrationTest, VaultV3IntegrationTest,
               VaultCoRDeIntegrationTest, TwoPhoneLoopbackV2Test, VaultInAppOnlyTest,
               SecureWindowInstrumentationTest, OneCeremonyPerTransferInstrumentationTest,
               HardwarePolicyInstrumentationTest,
               ReplayStoreInstrumentationTest, RevocationStoreInstrumentationTest,
               KeystoreIntegrationTest (v1), VaultIntegrationTest (v1), TwoPhoneLoopbackTest (v1)
tools/         issuer_cli.py, reference_v2.py, check_v2_reference.py, check_v3_reference.py,
               generate_v2_vectors.py, generate_v3_vectors.py, test_revocation.py,
               vectors/lethe_v2_vectors.json, vectors/lethe_v3_vectors.json, v1 vector tools
docs/          STATUS, TESTING, REMEDIATION_2027-01-02, AUDIT_LEAD_2027-01-02, AUDIT_SUMMARY_V2,
               PROTOCOL_V2, SECURITY_V2, THREAT_MODEL_V2, ARCHITECTURE_V2, CHANGELOG_V2,
               HARDWARE_TEST_GUIDE, EVALUATION_PLAN_V2, TAMARIN_PLAN_V2, PAPER_NOTES_V2,
               PATENT_DISCLOSURE_V2, PROTOCOL_V3, REVIEW_V2_FINAL, AUDIT_*, test-results/, plus v1 historical docs
```

See [docs/ARCHITECTURE_V2.md](docs/ARCHITECTURE_V2.md) for responsibilities, data flow and trust boundaries.

### What the screens do (v2/v3 UI)

- **Home:** "Send to the other phone", "Receive", "Vault"; this-device card (ring attested, TERA counter, security level); "How it works" strip with the AOTBC caveat ("Tap telemetry (AOTBC) is device-reported — a heuristic, not a relay or distance proof"); recent packages. No single-phone demo. Development-phase notes are no longer shown on main screens; Developer mode is unchanged.
- **Device & ring:** issuer mode (Factory provisioning enabled / Verifier-only), identity and ring + TERA details, "Write ring + TERA to tag", "Attest ring (TERA)", "Import ring image" (always available), factory-only "Provision a new ring for this key", "Rotate device identity & ring". Own-ring import is for provisioning; the peer ring-paste fallback is removed.
- **Two-phone transfer:** role Send/Receive; "Read the other phone's ring" (mode `READ_PEER`, local AOTBC + TERA pin); after the pin is spent the button becomes **Read the ring again** and a **Ring pin used** notice explains that one ring read authorises one transfer. "Attest your ring" increments your own TERA; starting requires **Attested since pin**. Sender payload + policy (Allowed views 1/2/3/5, Expiry, Time-lock · not before, policy note, advanced multi-policy recipient public keys); peer link Wi-Fi Direct ("Host", "Find host phone", "Connect to …") or Manual IP / hotspot ("Host: start listening", "Joiner: connect", Host IP + Port 8988); status card with "Pre-accept verified", "Accept into this phone's vault", "Open received package in the vault", "Discard received package". A low AOTBC score asks for a **Second verification tap**.
- **Vault / Package:** when CoRDe/vault lock is enabled and locked, the **Vault** tab shows a **Vault locked** gate ("Enter PIN to unlock vault" + "Unlock"); unlocked vault shows a "Lock vault" text button. Package cards show status, policy-count, "Time-locked" and "Key destroyed" chips. Package detail has PCCP v2 verification chips, policy fields, KeySlot view button, "View granted" / "Key destroyed" outcome, "Ciphertext remains", "Signed PCCP v2 envelope" (Show/Hide JSON), "Delete package". Taking a view shows **View in Lethe**; the decrypted copy opens only in the in-app viewer and is removed from app cache when the viewer closes. **Key destruction is not plaintext erasure:** the in-app viewer blocks share/export and screenshots, but plaintext already on screen can be photographed.
- **Settings:** device name; vault-lock setup card ("Vault lock", "Two PINs, one reserved package", "Reserved package", "Primary PIN (min 6 characters)" + confirmation, "Secondary PIN (must differ)" + confirmation, "Enable vault lock"); when enabled: neutral **Vault lock** card with "Lock vault" and "Disable lock" (only the current primary/real PIN removes the lock). Developer mode switch; "Clear decrypted cache", "Clear audit log"; signed revocation list import (epoch/hash/issuer, offline-only caveat); **"Security & limits"** card with 8 bullets; "About & links" with the local-TCP-only network note. The old claim ledger is gone.
- **Developer (when enabled):** v2/v3 suites, AOTBC/TERA/policy notes, file-flight benchmark, audit log ("Copy"/"Clear"). v1 reference suites are shown only in factory/debug builds. Developer route/package detail are blocked while the vault is locked; logs/copy are neutralized ("Vault maintenance completed (N slot(s) cleared)"). Audit log contains package/protocol metadata, not keys or plaintext.

---

## Build from source

Requirements: **JDK 17 or 21**, Android SDK platform 34 and build-tools 34.0.0, Python 3.11+ with `cryptography` for the vector harness. The Gradle wrapper is committed (Gradle 8.7); AGP 8.5.2, Kotlin 2.0.21, Compose BOM 2024.10.01, BouncyCastle 1.78.1, minSdk 26, compile/target SDK 34.

From `android/` (Windows `gradlew.bat`, macOS/Linux `./gradlew`):

```powershell
# Debug build: factory-enabled (test issuer seed compiled in) — use this for two-phone testing
.\gradlew.bat :app:assembleDebug
# -> app/build/outputs/apk/debug/app-debug.apk

# Release build: verifier-only (no factory seed), separate release issuer anchor — debug-signed for POC installation
.\gradlew.bat :app:assembleRelease
# -> app/build/outputs/apk/release/app-release.apk

# JVM unit tests (v2/v3 core, self-tests, real sessions, data, hardening, ceremony grant, UI state, v1 legacy)
.\gradlew.bat :app:testDebugUnitTest

# Lint
.\gradlew.bat :app:lintDebug

# Compile instrumentation tests (no device needed)
.\gradlew.bat :app:compileDebugAndroidTestKotlin
# Run instrumentation tests (requires a connected device/emulator; current evidence is API 34 emulator lethe_api34)
.\gradlew.bat :app:connectedDebugAndroidTest

# Python reference + vectors
python tools/check_v2_reference.py
python tools/check_v3_reference.py
python tools/test_revocation.py
python tools/generate_v2_vectors.py
python tools/generate_v3_vectors.py
```

**Signing note:** both APKs are signed with the Android debug key so they install on test devices. This is a research proof, not a production signing chain. The release build is *not* a production release key; it is verifier-only for issuer custody.

**Build artefacts (2027-01-02 16:15 local build; final build):**

| APK | Size | SHA-256 |
|---|---|---|
| `app/build/outputs/apk/debug/app-debug.apk` | 23,996,082 bytes | `942FB9D20983FC304B8EC508993F3C68FF4872CC4B5B165B5FE73420E13C371B` (17:08:11 build, after the UI claims pass) |
| `app/build/outputs/apk/release/app-release.apk` | 16,404,608 bytes | `EFB129FD326ABCEB34EBB28B7225DCEC5728C312238F012BA6713DA748202E28` (16:15:25 build, final rebuild after the UI claims pass) |

**Seed scan (final release APK):** 0 hits for the debug factory seed, 0 hits for the debug test issuer public key, 1 expected hit for the release issuer anchor in `classes2.dex`. Archived at `docs/test-results/final-release-seed-scan.txt`. Release assets still contain the public vector-fixture files (`lethe_v2_vectors.json`, `lethe_v3_vectors.json`, legacy `lethe_vectors.json`); none is the factory seed or pinned issuer key.

### Install

```powershell
adb install -r app/build/outputs/apk/debug/app-debug.apk
# or, for the verifier-only build:
adb install -r app/build/outputs/apk/release/app-release.apk
```

Android 8.0+ (API 26+), NFC and Wi-Fi required for the product flow. Note: release and debug are both debug-signed with the same applicationId; installing release over an existing debug install inherits the debug-provisioned ring. Uninstall first to test fresh release import.

---

## Quick two-phone flow (hardware-only)

Full zero-brainer steps, exact button labels, troubleshooting and acceptance checklist: **[docs/HARDWARE_TEST_GUIDE.md](docs/HARDWARE_TEST_GUIDE.md)** and **[docs/TWO_PHONE_GUIDE.md](docs/TWO_PHONE_GUIDE.md)**.

1. **Both phones (debug factory build):** first launch creates the Ed25519 device identity and auto-provisions a 128-byte issuer-attested ring. On **Device**, tap **Write ring + TERA to tag** and hold that phone's NTAG215 ring until read-back is verified (writes ring 128 B + TERA 105 B, counter 0). Label rings A and B. Tap **Attest ring (TERA)** once to see the counter increment. (Unformatted tags may need a second tap; see guide.)
2. **Both phones:** Home → **Send to the other phone** (phone A) and **Receive** (phone B). Grant Wi-Fi/location permissions when prompted.
3. **Phone A:** pick the file and policy (Allowed views, Expiry, optional Time-lock · not before, optional advanced multi-policy recipient public key). Defaults are one view, no expiry, no time-lock. Time-lock is an app-enforced view gate, not cryptographic timed-release.
4. **Both phones:** tap **Read the other phone's ring** and hold the *other* phone's ring steadily to the NFC antenna. The app verifies issuer + TERA + revocation status, rejects a lower counter, collects local AOTBC telemetry, and pins the peer ring. First contact is TOFU and equal counters are accepted.
5. **Both phones:** tap **Attest your ring** so your own TERA counter is above the baseline the other phone pinned. The other phone rejects a tap whose counter has not advanced. Starting a transfer consumes the ring pin; both phones must re-read the other's ring and re-attest their own before a second transfer.
6. **Choose a link:** **Wi-Fi Direct** (A: Host; B: Find host phone → Connect to …) or **Manual IP / hotspot** (same Wi-Fi; A: Host: start listening shows its IP; B: enters IP, port `8988`, Joiner: connect).
7. Handshake runs Tap1/Tap2 (and the signed extra round if the AOTBC score is below 0.70) over the untrusted TCP link. AOTBC is a self-reported heuristic, not proof of a physical tap or distance.
8. Receiver sees **Pre-accept verified** (envelope signature + sender pin + manifest MAC + ciphertext digest + every GCM tag via discard-sink pass). Tap **Accept into this phone's vault**.
9. Open the package once in **Vault**: tap **Take the permitted view (1 left)**. The plaintext opens only in LETHE's in-app viewer; the per-package AndroidKeyStore wrapping key is destroyed on the final permitted view ("Key destroyed"). Closing the viewer removes the decrypted cache copy. The ciphertext remains on disk; the button becomes **Attempt access (key destroyed)** and tapping it returns **“Access denied. Cryptographic key has been destroyed.”** There is no NIST SP 800-88 / physical-erasure claim.
10. **CoRDe / vault lock:** with two packages in the vault, open **Settings → Vault lock**, select the **Reserved package**, set a **Primary PIN** (min 6, with confirmation) and a **Secondary PIN (must differ)** (with confirmation), and tap **Enable vault lock** (vault locks immediately; Settings switches to the neutral **Vault lock** card). In the **Vault** tab, enter a PIN and tap **Unlock**: the primary/real PIN shows the full vault; the secondary/duress PIN destroys every other package key (confirmed, plus orphan `.slot` sweep), clears caches, then opens only the reserved package in the in-app viewer, with the same neutral "Vault unlocked" notice. CoRDe/vault lock is procedural, not undetectable: static copy is explicit, and revealing the primary/real PIN defeats it. Disabling the lock (**Settings → Disable lock → Current PIN → Disable**) requires the current primary/real PIN; the secondary or a wrong PIN is rejected "Incorrect PIN" without disabling or unlocking.

The ring is the out-of-band identity pin; the TCP link is untrusted. The file bytes never travel over NFC, and the session key is never sent over the link.

---

## Factory issuer CLI

`tools/issuer_cli.py` models an offline factory/verifier workflow: verifier builds pin a 32-byte issuer public key and the factory tool signs provisioning requests into 128-byte ring images. It also provides offline `revoke`, `verify-revocations`, `show-revocations` and `recover` commands (recovery requires the old ring, `SHA256(recovery_code)[:16]`, and the new device public key; optional revoke-old).

```powershell
# 1. Generate a fresh issuer keypair offline (issuer.key + issuer.pub)
python tools/issuer_cli.py init --out factory_keys

# 2. Print the public key for a private key file
python tools/issuer_cli.py pub --key factory_keys/issuer.key

# 3. Build a device provisioning request (owner id optional; random 16 bytes if omitted)
python tools/issuer_cli.py request --device-pub <64-hex-device-pub> --recovery-code <code>

# 4. Sign a provisioning request into a 128-byte ring image
python tools/issuer_cli.py provision --key factory_keys/issuer.key `
  --device-pub <64-hex-device-pub> --recovery-code <code> --out ring.hex

# 5. Verify a ring image against an issuer public key
python tools/issuer_cli.py verify --pub <64-hex-issuer-pub> --ring-file ring.hex
```

The debug factory key in `tools/factory_test_key.json` (seed `5e1f…cdef`, public key `95543b1e…e8dd416`) is **documented test material, NOT a secret**. Debug builds pin that key and compile the seed. **Release builds pin the separate default anchor `8fe343fc…9f44` (no live private key) and compile no seed**; override with `-PletheReleaseIssuerPub=<pub>` or `LETHE_RELEASE_ISSUER_PUB`. The release verifier therefore does **not** accept rings minted from the public debug seed; real release provisioning requires rebuilding with an operator-generated public key and using the offline CLI with the matching seed. No HSM/offline custody/production rotation is implemented. A release/verifier build cannot mint rings: on first launch it shows the device public key for a provisioning request and an **Import ring image** field (the Device screen has the same import section); paste the factory-provisioned 128-byte ring image (256 hex or base64) and import it.

---

## Verification snapshot — 2027-01-02

All results below were produced on the current tree. Evidence is archived under `docs/test-results/`: `final-jvm-tests/` (17 XMLs), `final-instrumentation/` (merged XML, 14 classes), `final-lint.txt`, `lint-debug.xml`, `final-apk-sha256.txt`, `final-release-seed-scan.txt`, `v2-python-output.txt`, `final-v3-python-output.txt`, `final-revocation-test-output.txt`.

| Check | Result | Notes |
|---|---|---|
| JVM unit tests (`:app:testDebugUnitTest`) | **164/164 pass**, 17 suites, 0 failures / 0 errors / 0 skipped | Includes new `CeremonyGrantTest` 11, `RealSessionHardeningTest` 4, `UiStateTest` 6 (with `withCeremonyConsumed`), `CoreProtocolTest` 5 (with `verifyStaged`), `RealSessionTest` 4 |
| — `V2ProtocolTest` | **61/61** | 26 `invariant*` + 32 `attack*` + 3 more |
| — `V2SelfTestTest` | **3/3 methods** | wraps `ProtocolSelfTestV2` **22/22**, `ProtocolAttackBatteryV2` **30/30**, `V2VectorChecks` **14/14** |
| — `RealSessionV2Test` | **11/11** | full send/receive, ring-pin rejection both ways, replay, tampered chunk, forged receipt, weak AOTBC, recipient/time-lock, meta mismatch |
| — `DataV2Test` / `HardwarePolicyTest` | **7/7** / **7/7** | factory/verifier BuildConfig fields, issuer self-check, ring provision/verify, AOTBC variance; policy helpers |
| — `V3ProtocolTest` / `V3ExtraTeraTest` / `RealSessionV3ExtraTeraTest` | **9** / **6** / **11** | v3 ratchet, extra round, per-tap TERA |
| — `TeraTapBindingTest` / `RevocationV3Test` / `ReplayHardeningTest` | **6** / **7** / **4** | TERA binding, revocation, replay hardening |
| — `CeremonyGrantTest` / `RealSessionHardeningTest` / `UiStateTest` | **11** / **4** / **6** | one-shot pin, session/channel reuse guards, UI state incl. pin consumption |
| — `CoreProtocolTest` (v1 legacy) / `RealSessionTest` (v1 legacy) | **5** / **4** | 15/15 v1 invariants, 15/15 v1 attacks, 8/8 v1 vectors, failed-destruction retry, `verifyStaged` bad-tag; legacy session reuse guard |
| Android instrumentation (`connectedDebugAndroidTest`, `lethe_api34(AVD) - 14`, API 34 emulator) | **68/68 pass**, 14 classes | Includes new `VaultInAppOnlyTest` 2, `SecureWindowInstrumentationTest` 1 and `OneCeremonyPerTransferInstrumentationTest` 2 (real ViewModel pin lifecycle); **no NFC, no Wi-Fi Direct, no StrongBox/TEE, no BiometricPrompt UI, no Compose rendering, no physical two-phone run** |
| Python v2 reference (`python tools/check_v2_reference.py`) | **33/33** | vector file 816,305 bytes, SHA-256 `4e109aa6156e6f3133a962836d48890d87c43d651331a6c86c1a743079c053ea`, identical in `tools/vectors/`, `app/src/main/assets/`, `app/src/test/resources/`; LF-normalized |
| Python v3 reference (`python tools/check_v3_reference.py`) | **10/10** | vector file 839,547 bytes, SHA-256 `97436a83ea42f1cc0b5156b0eb16a77aa2e7975ecf53d74b4c4a9a6243f44e06`, three identical copies; LF-normalized |
| Python revocation tool (`python tools/test_revocation.py`) | **130/130** | signed list, epoch/rollback/fork, CLI revoke/recover/verify-revocations/show-revocations |
| `:app:lintDebug` | **0 errors, 14 warnings** | `docs/test-results/final-lint.txt` |
| `:app:assembleDebug` / `:app:assembleRelease` | **Built** | 23,996,082 B / 16,404,608 B; hashes above; final build |
| Release seed scan | **Pass** | 0 factory-seed hits, 0 debug-test-issuer-key hits, 1 expected release-anchor hit |
| Physical two-phone NFC + TERA + AOTBC + Wi-Fi Direct | **Pending** | Waiting on two NTAG215 rings + two phones; see [docs/HARDWARE_TEST_GUIDE.md](docs/HARDWARE_TEST_GUIDE.md) |

A passing deterministic battery is **not** “unhackable” and not a proof: it is scripted protocol-logic evidence.

---

## Hardware status

- **Implemented and wired in the UI:** NFC read/write of ring + TERA two-record NDEF (`READ_PEER`, `READ_VERIFY`, `WRITE_OWN`, `ATTEST_OWN`), TERA local counter store, accelerometer AOTBC collector on the peer read, CoRDe PIN vault gate and duress destruction/decoy auto-open into the in-app viewer, `VaultStoreV2`, `RealSessionV2`, pre-accept GCM verification, debug-factory/verifier build split, one-shot ring-pin ceremony.
- **Validated on the API 34 emulator:** Keystore identity/wrapping, v2/v3 vault ingest/view/one-view key destruction/time-lock/tamper, single-decoy CoRDe destruction and auto-open, corrupt-state fail-closed, real socket loopback through `RealSessionV2`, no-FileProvider/external-handler checks, and `FLAG_SECURE` window-flag regression. This is emulator evidence, not hardware evidence.
- **Not yet validated on physical hardware:** NTAG215 ring write/read-back, TERA increment/write/rollback, accelerometer motion variance on a real tap, Wi-Fi Direct group formation and transfer on two phones, StrongBox/TEE identity, BiometricPrompt. Emulators have no NFC and did not test Wi-Fi Direct.
- **Next evidence:** follow [docs/HARDWARE_TEST_GUIDE.md](docs/HARDWARE_TEST_GUIDE.md) and return screenshots, audit logs and the completed acceptance checklist.

---

## Honest limits

- **No formal verification.** No proof exists. A draft Tamarin model exists at `verification/tamarin/lethe_v2.spthy` (README/runner/Makefile); it is **not machine-checked, not parsed/proved, and has no `output.txt`**. [docs/TAMARIN_PLAN_V2.md](docs/TAMARIN_PLAN_V2.md) is the plan. Deterministic tests and byte-identical vectors are engineering evidence, not proofs.
- **No post-quantum cryptography.** Ed25519, X25519, HKDF-SHA256, HMAC-SHA256 and AES-256-GCM are classical. “Harvest now, decrypt later” applies.
- **No physical flash sanitisation; no NIST SP 800-88 claim.** Erasure is crypto-erase style: deleting the non-exportable per-package AndroidKeyStore wrapping key and zeroing/unlinking the wrapped slot is the defensible step. NAND wear-levelling, filesystem journals, backups and plaintext already shown are out of scope. **The decrypted viewer copy is deleted when the viewer closes** (and on leaving a package, lock/duress, delete, app start and Settings); it is **not** cleared on backgrounding while the viewer is open, and plaintext already on screen can be photographed. Slot overwrite is a 64-byte prefix plus unlink, not full secure erase.
- **Device compromise and coercion.** Malware with app-process access, a rooted/instrumented runtime or a memory dump defeats the guarantees. CoRDe/vault lock is procedural: a coerced user who enters the primary/real PIN yields the real vault, and it is disabled by default until explicitly set up. Disabling still distinguishes duress, there is no unlock throttle beyond the 500 ms failed-attempt delay, logs/audit metadata remain, and there is no coercion usability study. A corrupt CoRDe state fails closed (vault stays locked).
- **AOTBC is a sender-reported admission heuristic, not a security control or relay-distance proof.** The four inputs are measured on the sender's own phone and signed into the tap; a malicious peer can sign arbitrary passing values. The weights are arbitrary and uncalibrated; the score never enters HKDF. Hard gates and the signed extra round are real checks on those inputs but do not make them trustworthy. `DEFAULT_AOTBC` defaults were removed; callers must supply explicit measurements.
- **TERA is a signed counter with local rollback evidence, not clone prevention.** It detects a lower counter relative to locally stored counters on later contact; first contact is TOFU, equal counters are accepted, a simultaneous clone at the current counter is not distinguishable, the tag is rewritable, counters live in plain SharedPreferences, and identity reset clears counters. It does not replace the device private key.
- **FSKE v3 is a one-way ratchet with a retained chain root.** `chainRoot` is stored in the KeySlot so multi-view packages can replay the ratchet; compromise of the stored chain root before the final view exposes all chunks. Not unrestricted forward secrecy.
- **Issuer trust anchor.** The debug factory seed is public test material; the default release anchor has no live private key. Release is verifier-only and contains no factory seed, but assets still contain public v1/v2/v3 vector test seeds. No HSM/offline custody/production key rotation. Release APK is debug-signed.
- **Private-review provenance.** The audits and reviews were carried out by delegated AI subagents using the same provider/model family as the implementation, in separate contexts. They are internal AI-assisted review, not a human/third-party audit.
- **Classical key custody.** AndroidKeyStore Ed25519 may report `software` (the API 34 emulator did); release requires TEE/StrongBox on API 33+ and fails closed on API 26–32. The per-package AES wrapping key's hardware level is not exposed by the public API. Wiping is best-effort at the JVM/Android level.
- **Debug-signed release APK.** Install only on test devices.
- **No QR taps, no side-channel analysis, no performance/energy baselines, no user study.** Recovery is an offline CLI operation requiring the authority and a replacement ring; the app cannot self-recover. Time-lock is an app-enforced view gate; the receiver already holds the key.
- **In-app viewer:** no external viewer, FileProvider or share/export; closing the viewer removes the decrypted cache copy. `FLAG_SECURE` blocks screenshots/recording; a camera can still photograph the screen. Media rendering (PDF/audio/video/large images) is not device-tested.

---

## Documentation map

| Document | What it covers |
|---|---|
| [docs/AUDIT_LEAD_2027-01-02_FINAL.md](docs/AUDIT_LEAD_2027-01-02_FINAL.md) (final re-audit: PASS) · [docs/AUDIT_LEAD_2027-01-02.md](docs/AUDIT_LEAD_2027-01-02.md) | Independent 2027-01-02 conformance & claims audit (input to this remediation) |
| [docs/REMEDIATION_2027-01-02.md](docs/REMEDIATION_2027-01-02.md) | Concise post-audit change log, evidence map, residual limits, reproduction steps |
| [docs/STATUS.md](docs/STATUS.md) | Authoritative current status, fixes, verification table, remaining limits |
| [docs/TESTING.md](docs/TESTING.md) | Exact commands, suite lists, expected outputs, archived evidence paths |
| [docs/AUDIT_SUMMARY_V2.md](docs/AUDIT_SUMMARY_V2.md) | Consolidated earlier audit verdict, kept as history; top note points to the 2027-01-02 audit |
| [docs/AUDIT_CRYPTO_PROTOCOL.md](docs/AUDIT_CRYPTO_PROTOCOL.md) · [docs/AUDIT_ANDROID_HARDWARE.md](docs/AUDIT_ANDROID_HARDWARE.md) · [docs/AUDIT_CLAIMS_EVIDENCE.md](docs/AUDIT_CLAIMS_EVIDENCE.md) · [docs/AUDIT_REDTEAM.md](docs/AUDIT_REDTEAM.md) · [docs/AUDIT_PATENT_NOVELTY.md](docs/AUDIT_PATENT_NOVELTY.md) | The five earlier adversarial audit reports (evidence, kept intact) |
| [docs/HARDWARE_TEST_GUIDE.md](docs/HARDWARE_TEST_GUIDE.md) | Step-by-step two-phone + two-ring test with exact UI labels, troubleshooting, evidence capture, acceptance checklist |
| [docs/TWO_PHONE_GUIDE.md](docs/TWO_PHONE_GUIDE.md) | Operator guide for the current two-phone flow (one ring read = one transfer, in-app viewer) |
| [docs/TWO_PHONE_REVIEW.md](docs/TWO_PHONE_REVIEW.md) | Historical v1 two-phone review (not a review of the current v2/v3 app) |
| [docs/PROTOCOL_V2.md](docs/PROTOCOL_V2.md) | v2 wire specification (taps, keys, per-chunk key schedule, PCCP v2, TERA, CoRDe, link) |
| [docs/SECURITY_V2.md](docs/SECURITY_V2.md) | v2 assets, trust boundaries, threat model, per-property table, claim ledger, residuals |
| [docs/THREAT_MODEL_V2.md](docs/THREAT_MODEL_V2.md) | Property definitions and proof obligations (none proved; no games formally defined) |
| [docs/PAPER_NOTES_V2.md](docs/PAPER_NOTES_V2.md) | Engineering/systematisation report framing; honest contributions and required future work |
| [docs/PATENT_DISCLOSURE_V2.md](docs/PATENT_DISCLOSURE_V2.md) | Technical disclosure draft with low/uncertain novelty assessment and corrected claim/code mismatches (not legal advice) |
| [docs/ARCHITECTURE_V2.md](docs/ARCHITECTURE_V2.md) | Module map, responsibilities, data flow, trust boundaries |
| [docs/CHANGELOG_V2.md](docs/CHANGELOG_V2.md) | v2.0.0 changes + audit and 2027-01-02 post-audit remediation log |
| [docs/EVALUATION_PLAN_V2.md](docs/EVALUATION_PLAN_V2.md) | Evaluation plan (H1a/H1b/H2/H3/H4/H5); no hardware eval or measurements collected yet |
| [docs/TAMARIN_PLAN_V2.md](docs/TAMARIN_PLAN_V2.md) | Draft formal model plan; draft exists in `verification/tamarin/`, not run |
| [docs/REVIEW_V2_FINAL.md](docs/REVIEW_V2_FINAL.md) | Internal AI-assisted review with superseding post-audit final section (historical pre-remediation sections retained) |
| [docs/AGENT_LOG.md](docs/AGENT_LOG.md) | Build/review provenance log |
| [docs/DEV_MODE.md](docs/DEV_MODE.md) · [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) · [docs/PROTOCOL.md](docs/PROTOCOL.md) · [docs/SECURITY.md](docs/SECURITY.md) | v1 / v0.2.0 historical documentation, kept for traceability |

---

## Credits and scope

**Project_LETHE** and the paper/dossier are by Benedict Chacko and the Project_LETHE team; the protocol design, threat model and reference implementation are theirs. This repository is an independent Android research port built for the paper's evaluation and demonstration, not endorsed as production security by the original authors. Do not deploy it against real data.
