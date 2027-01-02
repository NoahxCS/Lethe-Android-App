# LETHE Android v2/v3 — Independent Conformance & Claims Audit

**Auditor:** independent subagent (read-only on application code)
**Date:** 2027-01-02
**Target:** `C:\Users\noahb\Downloads\Lethe_latest` (Project_LETHE `6e623fe`) — Android app `com.projectlethe.app`
**Report path:** `android/docs/AUDIT_LEAD_2027-01-02.md` (new file; no app code or existing docs were edited)

> **Snapshot warning.** The working tree was being modified by other agents while this audit ran. Line numbers below are from the tree at approximately **15:50 IST on 2027-01-02**, which includes uncommitted fixes from `session-security`, `viewer-engineer`, and the Liquid Glass restyle (`designer`). HEAD `6e623fe` is the stable baseline. Re-check line numbers after the lead's final edits. This report deliberately records both the baseline defect and the current-tree fix state.

---

## 1. Verdict

### 1.1 Against the paper

**The app does not implement the paper's v1 wire protocol in its product flow; it implements a versioned v2/v3 successor with the same primitives and stronger composition.** The v1 core (`core/Tap.kt`, `Handshake.kt`, `Keys.kt`, `Transfer.kt`, `Policy.kt`, `RealSession.kt`) remains only for legacy tests and reference vectors. The product path is `core/v2/*`, `link/RealSessionV2.kt`, and `data/VaultStoreV2.kt`.

Therefore:

- **If "implement every paper claim" means "is this the paper's checked v1 artifact, byte-for-byte?" — No.** v2 changes the tap transcript (domain separation, length-prefixed fields, full-transcript response), key schedule, AEAD AAD/nonces, PCCP fields, and adds TERA/revocation/extra AOTBC round. v1 and v2 signatures do not interchange.
- **If it means "are the paper's claimed mechanisms present and real?" — Yes, with the limits in §3 and §7.** Ed25519 identity, issuer-attested 128-byte ring, signed Tap1/Tap2 challenge-response, X25519 + HKDF-SHA256, AES-256-GCM frames, PCCP envelope, and KeySlot erasure are all implemented, in a hardened successor protocol. The v1 test benches still pass 15/15 invariants and 15/15 attacks; the product's own v2/v3 suites pass 22/22, 30/30, 14/14 and 10/10 v3 vector checks.
- **The paper's "Specified / not implemented" roadmap is no longer the app's state.** The app now implements TERA per-tap binding, a procedural CoRDe duress PIN/decoy, a v3 one-way chunk-key ratchet, deterministic nonces + 164-byte AAD, full-transcript signatures, AOTBC telemetry with hard gates and a signed extra round, Android Keystore custody, and TCP/NFC transport. These are **app/research extensions beyond the paper's "Implemented / Checked" ledger**, not claims the paper itself checked. They must not be presented as paper-verified results.
- **Still not done from the paper's roadmap:** Tamarin/any formal verification; measured/independent AOTBC (still sender-reported); full forward secrecy (v3 retains `chainRoot` in the KeySlot for multi-view); hardware validation; post-quantum migration.

### 1.2 Current release state

**Not yet shippable.** The two user-reported defects are fixed at the mechanism level in the current working tree, and the current tree passes tests. During this audit I found a release blocker — `FLAG_SECURE` was disabled by a TEMP QA change — and the lead restored it while the report was being written (current `MainActivity.kt:26` has `window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)`). The blocker is therefore **fixed in source**, but the APKs built during the audit were built with it disabled and must be rebuilt; the claim/doc/test gaps below remain.

- **BLOCKER (found, then restored during the audit) — `FLAG_SECURE` was disabled** in `MainActivity.kt:24-26` with the comment `TEMP QA: FLAG_SECURE disabled for screenshot capture; restore before delivery.` (`// window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)`). `SettingsScreen.kt:350` still says "Screenshots and screen recording are blocked." The lead restored line 26 during the audit (two duplicate comment lines remain at 24-25). **Rebuild both APKs and add a regression test; do not ship the APKs built while it was disabled.**
- The main user-facing screens have also lost the honest-limits/claim surfaces (research prototype, not formally verified, demo issuer, hardware untested, AOTBC heuristic, FSKE chain-root limit, time-lock app gate). Only Developer mode now carries most of these caveats. This is a claims/transparency regression, not just a visual choice. See §5.
- Documentation and evidence are stale after the fixes: tests are now **163/163 JVM** and **65/65 instrumentation**, not the documented 146/63; APK hashes differ; several docs still describe the pre-v3/pre-fix app. See §5 and §6.

**Bottom line:** the cryptography/protocol work is real and the two user defects are addressed in code. `FLAG_SECURE` is restored in source, but the current APKs were built while it was disabled. Before shipping: rebuild/re-scan both APKs, add the missing tests, restore or deliberately accept the claim/limitations surface, and re-sync counts/hashes/docs.

---

## 2. Snapshot, method and evidence

### 2.1 Sources read

- Paper/dossier: `_reference/blog.txt` (claim ledger lines 100-134; "Specified" roadmap line 85; FSKE "not enabled" line 2856; punch list 6658-6759); the URL was not needed because the local copy is present.
- Latest docs: `android/README.md`, `docs/STATUS.md`, `docs/TESTING.md`, `docs/AUDIT_SUMMARY_V2.md`, `docs/AUDIT_SRS_SDD_REPORT_GAPS.md`, `docs/REVIEW_V2_FINAL.md`, `docs/TWO_PHONE_REVIEW.md`, `docs/SECURITY_V2.md`, `docs/PROTOCOL_V2.md`, `docs/CHANGELOG_V2.md`, plus the five `AUDIT_*.md` reports.
- Source: `core/` v1 legacy, `core/v2/*`, `data/*`, `link/*`, `ui/*`, `selftest/*`, `domain/CeremonyGrant.kt`, `app/src/main/AndroidManifest.xml`, `res/xml/file_paths.xml`, `app/build.gradle.kts`, `MainActivity.kt`, and tests.
- Commands run (read-only on source): `git log`, `git diff`, `gradlew :app:testDebugUnitTest`, `gradlew :app:connectedDebugAndroidTest`, `gradlew :app:assembleDebug :app:assembleRelease`, APK/DEX/asset scans, `adb devices`.

### 2.2 Tests actually run on the current tree

| Check | Result |
|---|---|
| `.\gradlew.bat :app:testDebugUnitTest --console=plain` | **163 tests, 163 passed, 0 failed, 0 skipped; 17 suites** |
| `.\gradlew.bat :app:connectedDebugAndroidTest --console=plain` | **65/65 passed** on `lethe_api34(AVD) - 14` (API 34 emulator), 0 skipped, 0 failed |
| `.\gradlew.bat :app:assembleDebug :app:assembleRelease --console=plain` | **BUILD SUCCESSFUL** (release built; debug-signed) |
| Release seed scan (decompressed DEX/assets) | factory seed ASCII/raw **absent**; release anchor `8fe343fc…9f44` ASCII present in DEX (expected); no factory seed |
| Current debug APK | 23,996,082 B, SHA-256 `9F9EB33B…7ECB177` (built during the audit with `FLAG_SECURE` disabled; rebuild after the restore) |
| Current release APK | 16,404,608 B, SHA-256 `DE8E64DC…E114F124` (built during the audit with `FLAG_SECURE` disabled; rebuild after the restore) |

**Baseline HEAD `6e623fe` had 146 JVM / 63 instrumentation.** The 17 additional JVM tests are `CeremonyGrantTest` (11), `RealSessionHardeningTest` (4), one new `CoreProtocolTest` (`verifyStaged` bad-tag), and one new `UiStateTest` (`withCeremonyConsumed`). The 2 additional instrumentation tests are `VaultInAppOnlyTest` (no FileProvider / no external file handler). `docs/STATUS.md:11-12`, `docs/TESTING.md:11-12`, `README.md:1`, and `docs/AUDIT_SUMMARY_V2.md:17` still say 146/63; `docs/TESTING.md:24-62` still lists 15/11 suites; `docs/STATUS.md:21-22` and `docs/TESTING.md:98-99` still carry the old APK hashes.

### 2.3 Test environment

- JDK used by Gradle: the project's configured JDK; build reported success.
- Emulator: `lethe_api34(AVD) - 14`, API 34, connected via `C:\Users\noahb\AppData\Local\Android\Sdk\platform-tools\adb.exe`.
- No physical NFC/Wi-Fi Direct/StrongBox/TEE/BiometricPrompt hardware test was run. No emulator has NFC; the loopback tests are single-emulator, not two-phone.

---

## 3. Claim-by-claim: the paper

**Status legend:** Implemented = code + tests; Partial = code exists but the claimed property is materially limited; Not implemented = absent; Overclaimed = claim is stronger than the code; N/A = not applicable to Android.

| Paper claim (source) | App evidence | Status | Notes |
|---|---|---|---|
| Nine phases / protocol composition (C1; dossier 44-56, 252+) | v2/v3 product flow: `link/RealSessionV2.kt:239-613` (send), `:624-1046` (receive); `data/VaultStoreV2.kt:681-902` (view); `core/v2/HandshakeV2.kt:1021-1160` (audit) | **Implemented in v2/v3; not the v1 byte flow** | The phases are in the protocol, not a nine-step ceremony UI. The old single-phone `CeremonyScreen`/`CeremonyRunner` were removed in v2; only the two-phone flow remains. |
| P1 — Ed25519 identity; private key keystore-only (dossier 815; README 105) | `data/IdentityStore.kt:224-385`; `data/KeystoreEd25519.kt:54-129`; `data/HardwarePolicy.kt:21-66`; release `LETHE_REQUIRE_HARDWARE_BACKED=true` (`build.gradle.kts:98`) | **Implemented (mode-dependent)** | Release: TEE/StrongBox Keystore Ed25519 only (API 33+), no wrapped-software fallback. Debug: Keystore-software or explicitly labelled wrapped-software. The paper's reference "keystore" is an owner-only file; the Android app is stronger in release, weaker in debug. |
| P2 — 128-byte issuer-attested ring; NTAG215 (dossier 1221) | `core/Ring.kt`; `data/RingStore.kt:34-120`; `data/PocIssuer.kt`; `data/NfcRing.kt`; `data/TeraV2` / `core/v2/TeraV2.kt` | **Implemented; hardware untested** | Debug factory seed is public test material; release pins a separate `8fe343fc…9f44` anchor with no live private key. NFC ring+TERA two-record NDEF read/write is code, not hardware-validated. |
| P3/P4 — signed tap transcript, replay window, mutual authentication (dossier 1551, 2118) | `core/v2/TapV2.kt`; `core/v2/HandshakeV2.kt:1021-1160` (issuer → tap sig → freshness → replay → labels → AOTBC → TERA); `RealSessionV2.kt:239-613`, `:624-1046` | **Implemented in v2/v3; different OOB channel** | Signed Tap1/Tap2 travel over the TCP/Wi-Fi Direct peer link, not over NFC. NFC carries the ring+TERA pin. The ring pin is the OOB identity binding; the signed challenge-response is over the untrusted link. This is not the paper's "signed tap over the physical NFC channel." Relay resistance is not achieved (AOTBC heuristic). |
| P5 — X25519 + HKDF-SHA256, key derived twice, never transmitted (dossier 2504) | `core/v2/KeysV2.kt`; `core/v2/HandshakeV2.kt:959-979`; `core/Crypto.kt:80-118` | **Implemented** | Ephemeral X25519, all-zero checks, shared secret wiped, HKDF domains; v3 extra transcript hash can be bound into the master key. Classical only; no proof. |
| P6 — 64 KiB AES-256-GCM frames, fresh nonce per chunk (dossier 2911) | `core/v2/TransferV2.kt`; `core/v2/FskeRatchetV3.kt:514-645`; `data/VaultStoreV2.kt:681-902` | **Implemented; v2/v3 stronger than v1** | v2 adds deterministic nonces + 164-byte AAD + HMAC manifest; v3 adds the per-chunk ratchet. v1 legacy empty-AAD/unkeyed-manifest code is not the product path. |
| P7 — verify manifest and every chunk; reject any failure (dossier 3536) | `core/v2/TransferV2.kt` `verifyStaged`; `FskeRatchetV3.kt` `verifyStaged`; `RealSessionV2.kt:954-973` (pre-accept discard-sink); `VaultStoreV2.kt:781-863` | **Implemented** | Pre-accept GCM verification now exists; view still consumes a view before decrypting (documented) and fails closed on bad tags. Atomic open/rename in `FileTransfer`/`TransferV3`. |
| P8 — signed PCCP policy envelope (dossier 4140) | `core/v2/PolicyV2.kt`; `core/v2/TransferV2.kt` `chunkAad`; `RealSessionV2.kt:844-945`; `VaultStoreV2.kt:681-769` | **Implemented (v2/v3)** | v2 closes the reference gaps: `sender_pub` pinned to handshake peer, `policy_digest` recomputed, `sessionId` and signed integrity hash checked, recipient pub binding, AAD. `"*"` + label is still label-only; extra multi-policy recipients are core/vault-only, not decryptable by a second recipient (no per-recipient key wrap). |
| P9 — KeySlot erasure after policy consumption (dossier 4661) | `core/KeySlot.kt`; `data/SealedKeySlotStore.kt`; `data/VaultStoreV2.kt:781-902`; `LetheViewModel.kt:1541-1566` etc. | **Implemented with material limits** | App eagerly destroys on final permitted view (`destroyIfConsumed`), confirms Keystore alias absence and unlinks the slot. Limits: cooperating runtime only; decrypted viewer copy is app-private until cleared; 64-byte overwrite; no NAND/NIST claim; v3 retains `chainRoot` for multi-view (see §4). |
| 15/15 invariants, 15/15 attacks (dossier 129-134) | `selftest/ProtocolSelfTest.kt` / `ProtocolAttackBattery.kt`; `CoreProtocolTest.kt:5` | **Implemented as deterministic v1 legacy evidence** | v1 suites still pass 15/15 + 15/15. The product has v2 22/22 + 30/30 + 14/14 vectors and v3 10/10 vectors. These are scripted checks, not proofs. Do not conflate v1 15/15 with the app's product counts. |
| Two-process key agreement with zero pre-shared state (C3; dossier 54) | `RealSessionV2.kt` two-party over TCP; `TwoPhoneLoopbackV2Test`; emulator loopback | **Implemented as two-device protocol; automated loopback is one emulator** | No physical two-phone run. The loopback test uses `127.0.0.1` on one emulator; it is not a two-device hardware test. |
| v1 wire formats / v1 "Implemented/Checked" byte behavior | v1 code retained in `core/`; product uses `core/v2/*`; `README.md:51-58`, `docs/STATUS.md:31` | **Not v1 wire-conformant in product** | v2 is a versioned successor; v1/v2 signatures do not interchange. This is a deliberate divergence, not a bug, but it means "implements the paper's checked v1 wire format" is false. |
| Paper roadmap: TERA, CoRDe, FSKE, deterministic nonces+AAD, full-transcript signature, measured AOTBC, Tamarin, Android Keystore, radio transport (dossier 85, 153-154) | See §4 app table | **Mixed** | TERA/CoRDe/FSKE/AOTBC-extra/Keystore/TCP implemented as app v2/v3 extensions; AOTBC remains sender-reported; FSKE not full forward secrecy; Tamarin not run. The app is ahead of the paper on several "Specified" items; do not attribute them to the paper's "Implemented/Checked" ledger. |

---

## 4. Claim-by-claim: the app's v2/v3 and user requirements

| Claim / requirement | App evidence | Status | Notes |
|---|---|---|---|
| AOTBC hard gates + signed extra verification round bound into v3 keys | `core/v2/V2.kt:126-149` (score), `:181-198` (gates); `HandshakeV2.kt:1021-1160` (audit), `:983-995` (abort); `RealSessionV2.kt:286-396` (extra round); `FskeRatchetV3.kt:112-145` (extra transcript hash) | **Implemented as a heuristic; not a security control** | Inputs are measured on the sender's phone and signed by the sender; receiver only recomputes consistency. Hard gates and extra round are real signed checks; still spoofable by a key-owning peer, not relay/distance proof, weights uncalibrated. The UI's "Proximity" wording overstates it (see §5). |
| TERA per-tap binding, owner self-attest, peer monotonic baseline | `core/v2/TeraV2.kt:90-196`; `HandshakeV2.kt:1115-1146` (`requireTera`, `counter <= lastSeen`, `< pinned`); `LetheViewModel.kt:1294-1346` (pin), `:1510-1516` (own-attest gate), `:1850-1885` (session record); `NfcScreen.kt:255-360` (attest/write with biometric gate) | **Implemented; hardware untested; TOFU/equal-counter limits** | Every tap carries a signed `meta.tera` record/counter; peer audit requires counter > last seen and ≥ pinned baseline. Owner increments are a manual "Attest own ring" action (gated by `ownAttestedSincePin` before start), not automatic per tap. Not issuer-signed; simultaneous clone/equal counter accepted; counters in plain SharedPreferences; identity reset clears counters. |
| FSKE v3 one-way chunk-key ratchet | `core/v2/FskeRatchetV3.kt:198-208` (chainRoot), `:285-328` (chunkKey/next), `:359-507` (ratchet, wipe, finalize); `VaultStoreV2.kt:373-375` (slot key = chainRoot), `:797-843` (re-derive each view) | **Implemented ratchet; not unrestricted forward secrecy** | `chainRoot` is persisted in the KeySlot so multi-view packages can replay the ratchet. Compromise of the stored chainRoot before the final view exposes all chunks. Live `K_{i+1}` compromise does not reveal past chunks. The UI calls it "FSKE ratchet" without this caveat; STATUS discloses it (`STATUS.md:32,49`). |
| CoRDe vault lock: PBKDF2 real/duress, constant-work, duress destroys others, reserved-package validation + auto-open | `core/v2/CoRDe.kt`; `data/CoRDeStore.kt`; `data/CoRDeVaultOps.kt:34-62`; `LetheViewModel.kt:1005-1079`; `VaultStoreV2.kt` `validateDecoyPackage` / `destroyAllExceptDecoy` | **Implemented as procedural; not undetectable** | Secondary PIN destroys all other slots with confirmed deletion, clears caches, then opens the reserved package in the in-app viewer (consumes a view). Primary-PIN coercion defeats it; no coercion study; decoy exemption uses unsigned `meta.id`; deletion non-atomic; no unlock throttle beyond 500 ms delay. The UI explicitly says "duress lock" (honest, but not hidden). |
| Revocation + recovery | `core/v2/Revocation.kt`; `data/RevocationStore.kt`; `data/RingStore.kt:34-120`; `LetheViewModel.kt` revocation checks at pin/session; `tools/issuer_cli.py` (`revoke`, `verify-revocations`, `recover`) | **Implemented offline; no online distribution** | Signed list under issuer key, epoch/rollback/fork rejection, corrupt state fails closed, rejected at ring load/import/pin/session start. Only verifiers holding the current list enforce it; un-updated phones accept old rings. Recovery requires the offline authority and a replacement ring; the app itself cannot self-recover. |
| Release issuer trust-anchor split | `app/build.gradle.kts:81-115` (release anchor `8fe343fc…9f44`, build guard vs debug test key); `data/PocIssuer.kt`; `core/v2/KeysV2.kt` `IssuerV2`; generated release `BuildConfig` | **Implemented** | Release: verifier-only, no factory seed; default anchor has no live private key, so real release provisioning requires rebuilding with an operator key. Debug: factory test seed compiled. Release assets still contain public v1/v2/v3 vector-fixture seeds; release is debug-signed. |
| Hardware-only identity + biometric gate | `build.gradle.kts:98-114` (`LETHE_REQUIRE_HARDWARE_BACKED`, `LETHE_BIOMETRIC_REQUIRED`); `IdentityStore.kt:231-385`; `data/HardwarePolicy.kt`; `data/BiometricGate.kt`; `LetheViewModel.kt:89-101`, `:1587`, `:1635`, `:1736`; `NfcScreen.kt:255-360` | **Implemented; release-only; app-level** | Release requires API 33+ Keystore Ed25519 at TEE/StrongBox and a BiometricPrompt/device-credential prompt before signing; no wrapped fallback. Debug allows software/wrapped and bypasses the prompt. API 26-32 release fails closed. The gate is app-level (no Keystore `CryptoObject`/user-auth-bound key). |
| `FLAG_SECURE` | `MainActivity.kt:24-26` | **Restored during the audit; verify/rebuild** | It was commented out with a TEMP QA note when audited; the lead restored `window.addFlags(FLAG_SECURE)` at line 26. `SettingsScreen.kt:350` claims screenshots are blocked, so this must be tested; the APKs built during the audit still have it disabled. |
| In-app-only viewing | `ui/InAppViewer.kt:149-215`, `:1103-1130`; `VaultScreen.kt:557-565`; `LetheRoot.kt:284-289`; `LetheViewModel.kt:718-735`; manifest has no FileProvider; `res/xml/file_paths.xml` deleted | **Implemented in current tree** | "View in LETHE" replaces "Open decrypted copy"; viewer scopes path to `cache/opened/<packageId>/`; no WebView/share/external Intent; closing clears the cache copy. `VaultInAppOnlyTest` asserts no FileProvider/no external handler. No runtime Compose test of the viewer. |
| One ceremony/ring pin per transfer | `domain/CeremonyGrant.kt:91-137` (one-shot, synchronized, no restore); `LetheViewModel.kt:1541-1566` (consume before session), `:1510-1516` (own-attest gate), `:2166-2184` (cancel), `:2144-2162` (discard), `:2220-2235` (failure); `LetheUiState.kt:106,120-129` (`pinConsumed`, `withCeremonyConsumed`); `FrameChannel.kt:44-57` (`SingleUseChannels`); `RealSessionV2.kt:224-231` (`beginSession`, `used`) | **Implemented and tested at helper/session/state layers** | A grant is consumed at session start; failure/cancel/discard clear it; a second session needs a new pin. `CeremonyGrantTest` (11), `UiStateTest` (1), `RealSessionHardeningTest` (4) cover it. No ViewModel/Compose end-to-end test of the user-visible Home→Transfer→DONE→another-transfer path. |
| Pre-accept GCM verification | `RealSessionV2.kt:954-973`; `TransferV2`/`TransferV3` `verifyStaged`; `CoreProtocolTest.kt` new bad-tag test | **Implemented** | Receiver verifies every tag with a discard sink before ACK/receipt; a malformed flight cannot reach a one-view package. |
| Replay/freshness hardening | `ReplayStore.kt` timestamped map, 60 s prune, 4096 cap; `HandshakeV2.kt:1021-1160`, `:1175` (`REPLAY_CAPACITY=4096`, fail closed); `RealSessionV2.kt` replay snapshot/save; `ReplayHardeningTest` (4) | **Implemented** | Fresh cache full fails closed rather than evicting live nonces; corrupt persisted state fails closed. Shared cache for both roles; `ReplayStore` KDoc still says "sender-side" and key name is `alpha_replay_nonces` (cosmetic). |
| Key wipe | `KeySlot.kt:180-196` (loader copy wiped), `SealedKeySlotStore.kt:317-325` (persist blob wiped), `VaultStoreV2.kt:861-862`, `:894-899`; `RealSessionV2.kt:612-613`, `:1045-1046`; `HandshakeV2.kt:983-995` (abort extra ephemeral) | **Implemented, best-effort** | The avoidable loader/persist copies and abandoned extra-round ephemeral were fixed in the current tree. GC/JIT/crash copies remain; JVM wiping is not a memory-safety guarantee. |
| Single-session/single-file guard | `CeremonyGrant` + `SingleUseChannels` + `RealSessionV2.used`; `RealSessionHardeningTest` | **Implemented** | A session object/connection cannot carry a second transfer; new connection + new pin required. This is stronger than the user's minimum. |
| Offline / no-internet | `AndroidManifest.xml:7-25` (NFC, INTERNET, Wi-Fi, location, biometric); no HTTP/OkHttp/WebView in app code; only local TCP `PeerLink` and `openUrl` for documentation links; `SettingsScreen.kt:472` says network permission is used only for the direct phone-to-phone link | **Implemented; "no network permissions" is false** | The app holds INTERNET/ACCESS_WIFI_STATE/CHANGE_WIFI_STATE/ACCESS_NETWORK_STATE/NEARBY_WIFI_DEVICES/location/NFC/USE_BIOMETRIC. It does not call a server/cloud/analytics; the local TCP socket needs INTERNET. The current UI wording is accurate; the old "no network permissions" claim was removed. |
| NFC ring pin vs Tap1/Tap2 channel | `NfcScreen.kt` ring+TERA read; `LetheViewModel.pinPeerRingV2`; `RealSessionV2` Tap1/Tap2 over `FrameChannel` | **Implemented as ring pin over NFC, signed taps over TCP** | The physical NFC read is the ring+TERA pin (and AOTBC measurement), not the signed tap exchange. This must be described precisely; "two physical NFC taps" would be wrong. |
| Wi-Fi Direct / manual-IP TCP | `link/WifiDirectManager.kt`; `link/PeerLink.kt`; `LetheViewModel.kt:1596-1818`; `TransferScreen.kt` | **Implemented in code; hardware untested** | Manual IP / loopback tested on emulator; Wi-Fi Direct group formation and two-phone transfer not hardware-tested. No QR transport. |
| Keystore fallback wording | `IdentityStore.kt:237-304`; `DeviceScreen.kt`; `HardwarePolicy.kt` | **Correctly labelled** | Debug wrapped-software path says "not hardware-backed signing"; release rejects it. The old DeviceScreen claim that the private key is always generated inside AndroidKeyStore and non-exportable is no longer used for the fallback; the UI distinguishes modes. |
| Embedded issuer | `data/PocIssuer.kt`; `build.gradle.kts` debug/release fields; `DeviceScreen.kt` | **Implemented; demo/test nature not shown in main UI** | Debug embeds the public test seed; release pins a separate anchor with no stored seed. The main UI no longer has the old "Issuer custody / POC disclosure" card; only Dev mode carries the operator caveat. |
| Debug-signed release | `app/build.gradle.kts:102` (`signingConfig = debug` for release) | **Implemented as documented** | Both APKs debug-signed; not a production signing chain. |
| Test counts | JVM 163/163; instrumentation 65/65; release build; §2 | **Current counts; docs stale** | Docs still say 146/63; APK hashes stale; the current APKs were built with `FLAG_SECURE` disabled. |
| "No network permissions" | `SettingsScreen.kt:472`; manifest | **Corrected** | Current UI says the network permission is used only for the direct phone-to-phone link; it does not say "no network permissions". |
| Claim ledger in Settings | Current `SettingsScreen.kt` has "About & links" at `:457` but no claim-ledger card; `DevScreen.kt:293` is the only operator-limits note | **Removed in current tree; docs still reference it** | `README.md:85` still describes a Settings claim ledger; `docs/SECURITY_V2.md:121` says "UI/Settings claim card updated". The main screens no longer carry the claim ledger/Read-this-first cards. See §5. |

---

## 5. Additional defects, oversights and claim gaps

Severity is for the current working tree. "Scope" says whether it belongs in this pass.

| ID | Severity | Finding | Evidence | Recommended fix | Scope |
|---|---|---|---|---|---|
| **B-1** | **Blocker (found; restored during audit)** | `FLAG_SECURE` was disabled by a TEMP QA change; Settings still claims screenshots/recording are blocked. The APKs built during the audit were built this way. The lead restored line 26 while this report was being written. | `MainActivity.kt:24-26` (now line 26 restored; duplicate comment at 24-25); `SettingsScreen.kt:350`; HEAD had it enabled | Add an instrumentation/UI test; remove the duplicate TEMP-era comment; rebuild both APKs; re-scan/re-hash. | **Yes — verify the restore, rebuild** |
| **C-1** | **High** | The main user-facing UI has lost the honest-limits/claim surfaces: research prototype, not formally verified, demo/test issuer, hardware untested, AOTBC sender-reported heuristic, FSKE chain-root limit, time-lock app gate. Only Dev mode retains most caveats. The app now says "Private by design" and "sealed for that phone alone" with no limits. | `HomeScreen.kt:48-59, 246, 263`; `TransferScreen.kt:226, 335, 419-428, 852`; `SettingsScreen.kt:350, 457-472`; `DevScreen.kt:160-177, 293`; old disclosure cards removed; `README.md:85` still claims a Settings claim ledger | Add a concise non-Dev "About / honest limits" surface (or restore the claim card) covering: research prototype/not formally verified; debug issuer is public test material / release anchor is placeholder; hardware untested; AOTBC is sender-reported heuristic, not relay/distance proof; FSKE chainRoot retained for multi-view; time-lock is app-enforced; plaintext already viewed can be copied. This need not be "development-phase notes"; it is safety/claims disclosure. | **Yes — claims pass** |
| **C-2** | **High** | UI labels overstate the underlying properties: "Proximity" / "scored for proximity" (AOTBC), "FSKE ratchet" (retained chainRoot), "Time-lock · not before" + "decryption is refused before it" (app-enforced view gate; receiver holds the key before `not_before`). The docs/DevScreen qualify these; the main UI does not. | `HomeScreen.kt:51,55,57`; `TransferScreen.kt:226,335,419-428,852`; `VaultScreen.kt:649`; `STATUS.md:47,49,54`; `SECURITY_V2.md:133,141` | Rename/qualify: "Tap telemetry (heuristic)" not "proximity"; "per-chunk key ratchet (chain root retained for multi-view)" not unqualified "FSKE"; "App-enforced not-before gate (key already held)" not "decryption is refused". Add the one-line caveat where the user makes the choice. | **Yes — claims pass** |
| **D-1** | **High** | Multiple authoritative docs still describe pre-v3/pre-fix behavior and contradict STATUS/current code: "no ratchet / not forward-secret", "CoRDe does not auto-open", "no FLAG_SECURE", "FileProvider exposes cache/opened", "release pins the same public test key / anyone can mint release-accepted rings", "no recovery flow", "core APIs default to DEFAULT_AOTBC". The top banners say STATUS supersedes, but the bodies remain false. | `README.md:22,26,27,30,85,86,156,184,230,236`; `SECURITY_V2.md:135,146,148,180,183,252-253,298,440`; `STATUS.md` as superseding; `TWO_PHONE_REVIEW.md` is the old v1 review | Rewrite the affected README/SECURITY_V2 sections for v3 and current code; keep history in a clearly marked archive; update the docs map; don't rely only on a banner. | **Yes — docs/claims pass** |
| **D-2** | **High** | There is no normative v3 protocol specification. `PROTOCOL_V2.md` is v2; the v3 ratchet, `TapExtraV3`, `meta.tera`, extra AOTBC round, revocation list, and release/hardware policy are defined only by code, vectors, and audit design notes. `SECURITY_V2`/`THREAT_MODEL_V2` do not analyse v3. | `docs/PROTOCOL_V2.md:1` (banner only); no `PROTOCOL_V3.md`; `docs/STATUS.md:32-40` claims v3; `AUDIT_SRS_SDD_REPORT_GAPS.md:108-287` is design, not final normative spec | Add `PROTOCOL_V3.md` (or a clearly versioned v3 section) with exact domains, fields, frames, extra-round transcript, TERA-in-tap, revocation format, and release policy; update security/threat model for v3. | **Yes — docs/claims pass** |
| **E-1** | **High** | Test counts, suite lists, APK hashes and evidence in STATUS/TESTING/README/AUDIT_SUMMARY are stale after the fixes. Current: 163 JVM / 65 instrumentation; new tests; new APK hashes. The current APKs were built with `FLAG_SECURE` disabled. | `STATUS.md:11-23`; `TESTING.md:11-24, 46-62, 94-108`; `README.md:1`; `AUDIT_SUMMARY_V2.md:17`; actual run results §2.2 | After restoring `FLAG_SECURE`, rerun JVM/instrumentation/lint/builds, archive XML/logs, re-scan release, update all counts/hashes and the suite list (17 JVM suites, 12 instrumentation classes), and commit the new tests. | **Yes — release/evidence** |
| **T-1** | **Medium** | No end-to-end test of the user-visible one-pin-per-transfer behavior (Home→Transfer→DONE→second attempt; cancel/failure; role/mode changes). `CeremonyGrantTest` tests the grant, `UiStateTest` tests the state helper, `RealSessionHardeningTest` tests session/channel reuse — but no `LetheViewModel`/Compose test proves the product path. | New tests: `CeremonyGrantTest.kt` (11), `UiStateTest.kt` (1 new), `RealSessionHardeningTest.kt` (4); no `LetheViewModel` references in tests; `LetheViewModel.kt:1541-1566` | Add a ViewModel/instrumentation test (or extract the transfer lifecycle into a testable controller) covering: pin → start → success → no pin; pin → start → cancel/fail → no pin; Home navigation; role/mode switch; `ownAttestedSincePin` gate. | **Yes — tests** |
| **T-2** | **Medium** | No test that `FLAG_SECURE` is actually set, no runtime test that the in-app viewer is the only path (manifest-level `VaultInAppOnlyTest` only), no test that closing the viewer deletes the cache copy. | `VaultInAppOnlyTest.kt` (2 tests); `MainActivity.kt` (no test); `InAppViewer.kt` (no Compose test) | Add an instrumentation test asserting `WindowManager.LayoutParams.FLAG_SECURE`; a Compose/instrumentation test that "View in LETHE" opens the viewer and no external `ACTION_VIEW` is launched; a test that close/leave deletes `cache/opened/<id>`. | **Yes — tests** |
| **T-3** | **Medium** | No hardware/BiometricPrompt/StrongBox/TEE validation; no release-build behavior test on a real device; no physical NFC/Wi-Fi Direct test. | `STATUS.md:45-55`; `TESTING.md:62, 121-126`; no emulator NFC | Run the hardware test guide on two phones/two NTAG215 tags and a real TEE/StrongBox device; archive results. Keep claims pending until then. | **Deferred / honest limit** |
| **C-3** | **Medium** | FSKE v3 is a real one-way ratchet, but the chain root is stored in the KeySlot for multi-view; the UI's "FSKE ratchet" does not state that compromise before the final view exposes all chunks. The docs disclose it. | `FskeRatchetV3.kt:198-208, 359-507`; `VaultStoreV2.kt:373-375, 797-843`; `STATUS.md:32,49`; `HomeScreen.kt:55`; `TransferScreen.kt:188` | Add the one-line chainRoot/multi-view caveat to the claim/About surface and the protocol/security docs; consider renaming the UI to "per-chunk key ratchet (chain root retained)". | **Yes — claims pass** |
| **C-4** | **Medium** | Time-lock is an app-enforced view gate, but the UI says "decryption is refused before it" without saying the receiver already holds the key; `HomeScreen` calls it "time-lock". | `TransferScreen.kt:419-428, 852`; `HomeScreen.kt:57`; `STATUS.md:54`; `SECURITY_V2.md:141` | Add "app-enforced view gate; the receiver's KeySlot already holds the key" where the time-lock is offered/described; don't call it cryptographic timed-release. | **Yes — claims pass** |
| **C-5** | **Medium** | AOTBC is sender-reported and spoofable, but the main UI calls it "Proximity" / "scored for proximity". The extra round is liveness/freshness, not distance. | `HomeScreen.kt:51`; `TransferScreen.kt:226,335`; `DevScreen.kt:160-177`; `STATUS.md:47`; `SECURITY_V2.md:133` | Rename to "tap telemetry/heuristic"; state it is self-reported and not a relay/distance proof at the point of use, not only in Developer mode. | **Yes — claims pass** |
| **C-6** | **Medium** | `SettingsScreen` says "Screenshots and screen recording are blocked"; that was false while `FLAG_SECURE` was disabled and is only true again once the restored line is built and tested. | `SettingsScreen.kt:350`; `MainActivity.kt:26` | Covered by B-1; keep the sentence and add a test. | **Yes — B-1** |
| **D-3** | **Low** | The app's version/UI says `2.0.0` / "v2 protocol build", while new sessions default to the v3 `fske_ratchet_v3` schedule. This is a naming inconsistency, not a protocol bug. | `app/build.gradle.kts:63-64`; `RealSessionV2.kt:99-103`; `SettingsScreen.kt` footer; `STATUS.md:32` | Decide whether v3 is a protocol-suite label (keep 2.0.0 + label "v2/v3") or bump the app version; make the UI label consistent. | **Optional** |
| **D-4** | **Low** | `ReplayStore` KDoc says "sender-side audit device" and the preference key is `alpha_replay_nonces`, but both roles share it now. | `ReplayStore.kt:5-22, 134-137`; `RealSessionV2.kt` both roles | Update the KDoc/key name or document the shared cache. | **Optional** |
| **D-5** | **Low** | Release default issuer anchor has no live private key; real release provisioning requires rebuilding with an operator key and using the offline CLI. This is documented but easy to miss. | `build.gradle.kts:81-115`; `STATUS.md:38,52`; `README.md:184` | Keep the release note; ensure the release build's About/Device surface says "verifier-only, import factory ring". | **Docs/UX** |
| **D-6** | **Low** | In-app viewer media paths (PDF `PdfRenderer`, `MediaPlayer`, `VideoView`, large images) are new, substantial, and untested on device; malformed media can fail. | `InAppViewer.kt:494-668` (PDF), `:673-932` (audio/video), `:1256-1270` (image); no Compose tests | Add at least one instrumentation/Compose test per supported family and a malformed-file test; document supported types. | **Tests** |
| **D-7** | **Low** | Peer/sender binding relies on unsigned app-private `meta.json`; local metadata tamper can rebind the envelope check. | `VaultStoreV2.kt:705-735`; `PackageMetaV2`; docs disclose | Keep the residual documented; if stronger local integrity is wanted, MAC meta with a Keystore key. | **Deferred** |
| **D-8** | **Low** | Release hardware policy fails closed on API 26-32 (no hardware Ed25519); the app's minSdk is 26. | `build.gradle.kts:63`; `IdentityStore.kt:324-330`; `STATUS.md:39` | Keep the documented limit; consider a clearer release install-time message. | **Docs/UX** |
| **D-9** | **Low** | The old `docs/TWO_PHONE_REVIEW.md` is the v1 review (CeremonyRunner/RealSession v1, 7 JVM/16 instrumentation) and is not a review of the current v2/v3 app; it can mislead if treated as the latest review. | `TWO_PHONE_REVIEW.md:1-78`; current v2/v3 code/tests | Label it historical/v1 explicitly in the docs map and point to `AUDIT_SUMMARY_V2`/this report. | **Docs** |
| **D-10** | **Low** | `FLAG_SECURE` is the only "TEMP QA" marker found, but it shows the restyle workflow can leave QA-only changes in the tree. | `MainActivity.kt:25`; search found no other TEMP QA markers | Add a pre-delivery grep/CI check for `TEMP QA`, `FLAG_SECURE` commented, and `// window.addFlags`. | **Process** |

**What is not a defect (so it is not over-flagged):**

- The current `withCeremonyConsumed`/`CeremonyGrant`/`SingleUseChannels` fix is coherent; the pin is consumed before the session, and a failed/cancelled attempt cannot restore it. The old v1 review's "one pin reused" issue is fixed in the current tree.
- The v2/v3 cryptography is real; the v1 15/15 + 15/15 suites still pass. The tests are deterministic evidence, not proof.
- The debug wrapped-software fallback is explicitly labelled and rejected in release; the release hardware policy is real.
- The release seed scan is clean for the factory seed; the release anchor is present as expected.

---

## 6. Test coverage assessment

### 6.1 What the current tests cover

**JVM (163/163, 17 suites):**

- `V2ProtocolTest` 61: v2 tap/keys/frames/PCCP/TERA/CoRDe/attack battery, including strict parsing and policy-digest attacks.
- `V2SelfTestTest` 3: exact 22 invariants / 30 attacks / 14 vector checks.
- `RealSessionV2Test` 11: v2 send/receive, ring-pin rejection, replay, tampered chunk, forged receipt, weak AOTBC, recipient/time-lock, metadata mismatch.
- `RealSessionV3ExtraTeraTest` 11, `V3ExtraTeraTest` 6, `V3ProtocolTest` 9, `TeraTapBindingTest` 6, `RevocationV3Test` 7, `ReplayHardeningTest` 4: v3 ratchet/extra round/TERA/revocation/replay.
- `RealSessionHardeningTest` 4: one session object + one connection cannot carry a second transfer; abandoned extra round cleared/wiped; replayed Tap2 rejected; replay memory across sessions.
- `CeremonyGrantTest` 11: one-shot grant, concurrent consume, no restore, TERA payload copy, gate/TERA-length rejection, weak-but-admissible fixture.
- `UiStateTest` 6: locked visibility + `withCeremonyConsumed` clears the whole pin and requires a fresh read.
- `CoreProtocolTest` 5: v1 self-test/attacks/vectors, failed-destruction retry, new `verifyStaged` bad-tag rejection.
- `HardwarePolicyTest` 7, `DataV2Test` 7: policy helpers, factory/verifier BuildConfig, issuer/ring, AOTBC variance.
- `V2SelfTestTest` / `V3SelfTestTest`: exact vector counts and vector hashes.
- v1 legacy `CoreProtocolTest` 5 + `RealSessionTest` 3.

**Instrumentation (65/65 on API 34 emulator):**

- Keystore identity/wrapping (4), v2 data store (8), VaultV2 (16), VaultV3 (5), VaultCoRDe (6), v1 Vault (11), v1 loopback (1), v2 loopback (1), hardware policy (4), replay store (3), revocation store (4), and **new `VaultInAppOnlyTest` (2: no FileProvider; no external file VIEW/SEND handler)**.
- No NFC, Wi-Fi Direct, StrongBox/TEE hardware, BiometricPrompt UI, Compose rendering, or physical two-phone transfer. The loopback tests are one-emulator `127.0.0.1`.

### 6.2 Important missing tests

1. **User bug (a) at the product layer:** a ViewModel/Compose/instrumentation test that pins, starts, completes, navigates Home, returns, and proves a second transfer cannot start without a new pin; and the cancel/failure/role/mode variants. The current tests prove the grant, state helper, and session object, not the full ViewModel/UI path. This is the most important new test.
2. **User bug (b) at runtime:** an instrumentation/Compose test that "View in LETHE" opens `InAppViewer`, no external `ACTION_VIEW`/chooser is launched, and closing/leaving deletes `cache/opened/<id>`. `VaultInAppOnlyTest` only checks the manifest, not the runtime path.
3. **`FLAG_SECURE` regression test:** assert the activity window has `FLAG_SECURE` set, so a TEMP QA comment cannot silently ship.
4. **Own-ring attestation gate:** the code now refuses to start without `ownAttestedSincePin`; add a test for that message/gate and for the extra-tap path.
5. **v3 features not covered end-to-end:** full v3 extra-round in both directions with real sessions, per-tap TERA rollback/replay at the app layer, revocation rejection at pin/session start, CoRDe auto-open into the viewer, release hardware/biometric fail-closed behavior.
6. **Viewer media:** PDF/audio/video/image/text/binary, malformed files, and large files; no Compose tests exist.
7. **Hardware:** physical NFC ring+TERA, Wi-Fi Direct group formation/two-phone transfer, accelerometer AOTBC, StrongBox/TEE, BiometricPrompt. These cannot be replaced by emulator tests.

---

## 7. Honest residual limits that must stay documented

These are **not solved** and should not be claimed as solved:

1. **No physical hardware validation:** NTAG215 ring+TERA write/read/attest/rollback, accelerometer AOTBC, NFC flows, Wi-Fi Direct group formation, two-phone transfer, StrongBox/TEE, BiometricPrompt on a real device. Emulator tests cannot cover NFC/Wi-Fi Direct/StrongBox/TEE.
2. **Demo issuer:** the debug factory seed is public test material; the release default anchor has no live private key. The release verifier split is real, but it is not a production trust anchor; release provisioning requires an operator key and offline CLI. Release assets still contain public vector-fixture seeds.
3. **Debug-signed release:** both APKs are signed with the debug key; not a production signing chain.
4. **AOTBC remains device-reported:** hard gates and the signed extra round are real checks on signed inputs, but the sender chooses the inputs; the receiver only recomputes. Not a relay/distance proof; weights uncalibrated.
5. **No formal verification:** the Tamarin model is a draft, not parsed/proved; no game-based proofs. Deterministic tests/vectors are engineering evidence, not proofs.
6. **v1/v2 wire caveats:** v1 legacy has empty AAD, unkeyed manifest, random nonces, no FSKE, and a raw challenge response; v2 fixes AAD/deterministic nonces/manifest MAC/full-transcript response but is **not forward-secret** (per-chunk HKDF, master in KeySlot). v3 adds a one-way ratchet but retains `chainRoot` in the KeySlot for multi-view; not unrestricted forward secrecy under retained multi-view keys. The v1 wire is not the product flow.
7. **No NIST SP 800-88 / physical NAND sanitisation:** key destruction is logical key invalidation in a cooperating runtime; the wrapped slot overwrite is 64 bytes + unlink; filesystem journals, NAND wear-levelling, backups and already-viewed/exported plaintext are out of scope.
8. **Unsigned app-private `meta.json`:** the peer-binding record is app-private metadata, not signed; local tamper requires app compromise, which is out of scope.
9. **Wrapped-software fallback:** debug-only, explicitly not hardware-backed; not runtime-validated as hardware. Release rejects it.
10. **TERA is rollback evidence, not clone prevention:** TOFU first contact, equal counters accepted, simultaneous clone at current counter can pass, rewritable tag, plain SharedPreferences, identity reset clears counters; not issuer-signed.
11. **CoRDe is procedural:** primary-PIN coercion defeats it; no coercion study; static "duress" copy is now explicit; deletion is non-atomic; decoy exemption uses unsigned `meta.id`.
12. **Revocation is offline/opt-in:** only verifiers holding the current signed list enforce it; un-updated phones accept old rings.
13. **Time-lock is an app-enforced view gate:** the receiver holds the key before `not_before`; a modified runtime/clock bypasses it.
14. **Multi-policy:** extra recipient policies are carried/signed but the session key is only shared with the pinned peer; a second recipient cannot decrypt in the product flow (no per-recipient key wrap). `"*"` + concrete label is label-only.
15. **Plaintext already delivered:** once plaintext is on screen, the user can photograph it; the in-app viewer blocks screenshots (once `FLAG_SECURE` is restored), share/export, and external viewers, but cannot prevent a camera. The decrypted cache copy is cleared on viewer close/leave/lock/duress/delete/app start/Settings, but not on backgrounding while the viewer is open.
16. **No post-quantum cryptography, no energy/side-channel/performance baselines, no user study, no third-party review.** All reviews/audits are internal same-model AI-assisted.
17. **Current tree issues (must resolve, not residuals):** `FLAG_SECURE` was found disabled and was restored during the audit — rebuild/test (B-1); main UI claim/limitations surfaces removed (C-1/C-2); docs/counts/hashes stale (D-1/D-2/E-1).

---

## 8. Prioritized fix list

### P0 — before any delivery

1. **Verify the `FLAG_SECURE` restore** (line 26 is restored; delete the duplicate comment at 24-25), add a test that the window flag is set, and rebuild both APKs. Do not ship the APKs built during the audit: they were built with `FLAG_SECURE` disabled.
2. **Re-run and re-archive the evidence:** JVM, instrumentation, lint, debug/release builds, release seed scan; update `STATUS.md`, `TESTING.md`, `README.md`, `AUDIT_SUMMARY_V2.md` with the current counts (163/65 or whatever the final tree yields), suite list, APK hashes and sizes. Commit the new tests (`CeremonyGrantTest`, `RealSessionHardeningTest`, `VaultInAppOnlyTest`, `CoreProtocolTest`/`UiStateTest` additions).

### P1 — claims, docs and tests

3. **Restore a concise non-Dev "About / honest limits" surface** (or an explicit Settings/About card) covering: research prototype / not formally verified; debug issuer is public test material and release default anchor is placeholder; hardware untested; AOTBC sender-reported heuristic, not relay/distance proof; FSKE v3 chain root retained for multi-view; time-lock is an app-enforced view gate; plaintext already viewed can be copied; no NIST/NAND claim. This is separate from "development-phase notes" and should survive the Liquid Glass restyle.
4. **Fix the overstrong UI labels:** "Proximity" → "Tap telemetry/heuristic"; "FSKE ratchet" → qualified ratchet or add chainRoot caveat; "Time-lock" → "App-enforced not-before gate" with the key-already-held caveat. Keep the one-line caveat next to the control.
5. **Update README/SECURITY_V2 for v3 and current code:** remove the stale "no ratchet / not forward-secret", "CoRDe does not auto-open", "no FLAG_SECURE", "FileProvider exposes", "release pins test key / anyone can mint release-accepted rings", "no recovery", "DEFAULT_AOTBC" statements; rewrite the claim ledger; add a v3 protocol specification (`PROTOCOL_V3.md` or a clearly versioned section) for the ratchet, extra round, per-tap TERA and revocation; update the security/threat model.
6. **Add the missing tests:** ViewModel/Compose one-pin-per-transfer end-to-end (DONE/Home/cancel/failure/role/mode); `FLAG_SECURE`; viewer runtime/no external Intent; viewer-close cache deletion; own-attestation gate; v3 extra-round both directions; CoRDe auto-open into viewer; release hardware/biometric fail-closed.
7. **Mark `docs/TWO_PHONE_REVIEW.md` as historical v1** and point to the current audit/status; it is not a review of the v2/v3 app.

### P2 — quality / clarity

8. Sync the app version/UI label (`2.0.0` / "v2 protocol build" vs v3 default) or explicitly call it "v2/v3".
9. Update `ReplayStore` KDoc/key name for the shared both-role cache.
10. Keep the release/operator provisioning note visible in the release About/Device surface; the default anchor has no live key.
11. Add viewer media tests (PDF/audio/video/image/binary/malformed) and document supported types.
12. Consider a CI/pre-delivery grep for `TEMP QA`, commented `FLAG_SECURE`, and stale "no network permissions"/"FileProvider"/"not forward-secret" strings.
13. Keep the residual limits in §7 in the paper-facing docs; do not upgrade them to "solved".

---

## 9. Direct answers to the lead's questions

- **Do the two user defects exist in the latest code?**
  - **Baseline `6e623fe`: both yes.** The peer ring pin was not consumed and survived Home navigation/cancel/DONE, and `openDecryptedWith` + FileProvider exposed `cache/opened` to external apps.
  - **Current working tree: both fixed at the mechanism level.** One-shot `CeremonyGrant` + `withCeremonyConsumed` + `SingleUseChannels` + session `used` guard; the external viewer path and FileProvider are removed and an in-app viewer is wired. The `FLAG_SECURE` regression found during the audit was restored by the lead; the APKs built while it was disabled must be rebuilt.
- **Can the single-phone ceremony be reused for a second file without a fresh ceremony?** There is no single-phone ceremony in the latest app; `CeremonyScreen.kt`/`CeremonyRunner.kt` were removed in v2. The two-phone ceremony always re-runs Tap1/Tap2 with fresh ephemeral keys; the one-shot pin now also prevents reusing the ring pin. A second file requires a new pin and a new connection.
- **Does the app implement every paper claim?** Not as the paper's v1 wire artifact; yes for the paper's claimed mechanisms in a v2/v3 successor, with the limits in §3/§7. The paper's "Specified" items are now partly implemented by the app, not by the paper; Tamarin and true forward secrecy are still not done.
- **What must the lead fix in LetheViewModel/UI?** (1) `MainActivity` `FLAG_SECURE`; (2) restore the honest-limits/claim surface and fix "Proximity"/"FSKE"/"time-lock" wording; (3) add the missing ViewModel/UI tests; (4) update docs/counts/hashes and rebuild. The pin-consumption logic in `LetheViewModel` is sound in the current tree; it does not need a redesign, only end-to-end coverage.

---

*End of report. No application source, build file, or existing document was modified by this audit; only this new report was written.*
