# LETHE v2/v3 — Security Analysis, Threat Model and Claim Ledger

> **v3 addendum (2027-01-02).** The current product flow is **v2/v3**: the v2
> wire formats and vectors are unchanged, and v3 adds the `fske_ratchet_v3`
> schedule, signed weak-tap AOTBC extra round, per-tap TERA binding, signed
> issuer revocation list, release issuer anchor split and release
> hardware/biometric policy, plus the app-layer controls in §5. The normative
> wire/schedule specification for those additions is
> [PROTOCOL_V3.md](PROTOCOL_V3.md); this document is the security analysis of
> both, and §7–§9 are the residual limits that must stay attached to every
> claim. **v3 is not a formal proof and is not hardware-validated.** The
> 2027-01-01 audit findings in this file are retained only as a labelled
> historical record (§12).

**Status:** research proof-of-concept, app `2.0.0` (versionCode 3),
`com.projectlethe.app`, v2/v3 product flow. Code references are to
`app/src/main/java/com/projectlethe/app/`. "Current" means the tree at the
2027-01-02 snapshot; "baseline" means HEAD `6e623fe` or the 2027-01-01 audit
state, as labelled.

**Evidentiary labels.**

| Label | Meaning |
|---|---|
| **Implemented/Checked** | Code exists at the cited path and is exercised by committed evidence: **164/164 JVM tests, 17 suites**, **68/68 instrumentation tests, 14 classes** on an API 34 emulator (`lethe_api34(AVD) - 14`), Python **v2 33/33** and **v3 10/10**, and the archived offline revocation/recovery CLI **130/130**. Deterministic engineering evidence, not a proof. |
| **Statically/empirically evaluated** | Source review, lint (`0 errors, 14 warnings`), artifact/DEX scans, vector-hash checks. |
| **Specified** | Normative text/design requirement, not separately implemented or not hardware-exercised. |
| **Formally verified** | **Nothing.** The Tamarin model (`verification/tamarin/lethe_v2.spthy`) is a **DRAFT — NOT MACHINE-CHECKED**; no lemma is proved. |

Nothing here is a security proof. No physical NFC/NTAG215/TERA/AOTBC,
Wi-Fi Direct, StrongBox/TEE or BiometricPrompt run is archived; the emulator
has no NFC and the loopback tests are one emulator over TCP. No independent
third-party review exists; the reviews/audits are internal, same-model
AI-assisted.

## 0. Current verified snapshot (2027-01-02)

| Item | Current observed value |
|---|---|
| Product flow | v2 wire with v3 extension; product sessions default to `fske_ratchet_v3`. `AppContainer`, `LetheViewModel`, `NfcScreen`, `DeviceScreen`, `TransferScreen`, `VaultScreen`, `SettingsScreen`, `DevScreen`, `HomeScreen`; `InAppViewer`; `domain/CeremonyGrant`. No single-phone ceremony and no peer ring-paste fallback. v1 `core/`, `RealSession.kt`, `VaultStore.kt` remain legacy/tests only. |
| JVM tests | **164/164, 17 suites** (2027-01-02T10:35:03Z XML): `V2ProtocolTest` 61, `V3ProtocolTest` 9, `V3ExtraTeraTest` 6, `RealSessionV3ExtraTeraTest` 11, `TeraTapBindingTest` 6, `RevocationV3Test` 7, `RealSessionV2Test` 11, `RealSessionHardeningTest` 4, `ReplayHardeningTest` 4, `CeremonyGrantTest` 11, `UiStateTest` 6, `V2SelfTestTest` 3, `V3SelfTestTest` 2, `DataV2Test` 7, `HardwarePolicyTest` 7, `CoreProtocolTest` 5, `RealSessionTest` 4. |
| Instrumentation | **68/68, 14 classes** on API 34 emulator (`2027-01-02T10:36:48Z` XML), 0 failures/errors/skipped. Includes `OneCeremonyPerTransferInstrumentationTest` (2), `SecureWindowInstrumentationTest` (1), `VaultInAppOnlyTest` (2), `VaultCoRDeIntegrationTest` (6), `VaultV3IntegrationTest` (5), revocation/replay stores and loopback sessions. The prior 66-test brief predates the two one-ceremony cases. |
| Python / vectors | v2 **33/33**; v3 **10/10**; offline revocation/recovery **130/130**. v2 vectors 816,305 B SHA-256 `4e109aa6156e6f3133a962836d48890d87c43d651331a6c86c1a743079c053ea` (unchanged); v3 vectors 839,547 B SHA-256 `97436a83ea42f1cc0b5156b0eb16a77aa2e7975ecf53d74b4c4a9a6243f44e06`; v2/v3 copies byte-identical in `tools/vectors/`, `app/src/main/assets/`, `app/src/test/resources/`. |
| Lint | `0 errors, 14 warnings` (`docs/test-results/final-lint.txt`). |
| Release anchor | Release is verifier-only with `LETHE_FACTORY_MODE=false`, empty factory seed, and pins a **separate** anchor (`8fe343fc…4cb09f44`) that must differ from the debug/test public key. Default release anchor has no live private key in the repo; release provisioning requires an operator key pair and rebuild. Debug pins the public test key `95543b1e…e8dd416` and compiles the public test seed. |
| Hardware/biometric policy | Release requires AndroidKeyStore Ed25519 at TEE/StrongBox (API 33+; API 26–32 fail closed) and a biometric/device-credential prompt before product signing flows. Debug permits Keystore-software/wrapped identity and bypasses the prompt. The biometric gate is **app-level** (no Keystore `CryptoObject`/user-auth-bound key). |
| Tamarin | Draft model/runner/README; **not parsed/proved**; no `output.txt`; no game-based definitions/reductions. |
| Hardware | **Not validated.** No physical NFC/NTAG215/TERA/AOTBC/Wi-Fi Direct/StrongBox/TEE/BiometricPrompt run. Terminal `lethe_api34(AVD) - 14`; identity security level reported `software`. |

**Final re-audit.** The internal final addendum `AUDIT_LEAD_2027-01-02_FINAL.md`
records **PASS for the scoped final app** with no remaining Blocker or High
finding, and retains the residual limits below. Like the earlier
audits/reviews, it is an AI-assisted internal review, not an independent human
or third-party audit; the verdict does not upgrade any residual limit.

## 1. Assets

| Asset | Where it lives | Requirement / current caveat |
|---|---|---|
| Device Ed25519 identity private key | AndroidKeyStore (API 33+; release requires TEE/StrongBox) or debug Keystore-wrapped software seed | Long-term, device-bound; release rejects non-hardware identity; debug wrapped path is explicitly not hardware-backed |
| Ring image (128 B) | Public NTAG215 NDEF record and app storage | Public, issuer-authenticated; debug issuer is public test material, release anchor is separate |
| Ephemeral X25519 private keys | Memory only, per handshake and per pending extra round | Per-session; wiped in `finally` and on abort/cancel; best-effort |
| X25519 shared secret | Memory only | Wiped after HKDF |
| v2 `masterKey` / `manifestKey` / `receiptKey` | v2 schedule only: master persisted wrapped in the KeySlot until erasure | **v2 is not forward-secret**; see §8 |
| v3 transient `master` | Memory only | Derived from shared (+ extra hash); wiped after deriving v3 keys; never stored |
| v3 `chainRoot` | **Persisted as the KeySlot key** (v2 KeySlot key was the master) | Multi-view requires retaining it; compromise before the final view exposes all chunks of that package and permits manifest-MAC forgery |
| v3 per-chunk chain state `K_i` / chunk keys | Memory; derived/wiped per chunk | One-way within a pass; best-effort wipe only |
| v3 `manifestKey` / `receiptKey` | Live session memory (manifest derived from `chainRoot`; receipt from master) | `receiptKey` not persisted; session keys wiped in `finally` |
| Plaintext | Sender source; receiver atomic temp; **app-private `cache/opened/<packageId>/`** | Only rendered by the in-app viewer; per-package cache copy deleted on viewer close/leave; full cache cleared at app start/lock/duress/delete/clear/Settings; not cleared on backgrounding while the viewer is open; already-viewed plaintext can be photographed |
| Sealed flight ciphertext | App storage | Confidentiality + integrity under session keys; remains after key destruction |
| Wrapped KeySlot + per-package AndroidKeyStore AES wrapping key | App-private no-backup storage + Keystore | Key destruction = crypto-erase step; AES wrapping-key security level not exposed; 64-byte prefix overwrite then unlink |
| PCCP envelope | Transport + storage | Signed policy, digest, MAC, session, and (v3) `schedule`; v2/v3 schedule confused only if signature/binding checks fail |
| TERA record + counters | 105-B NDEF record; app-private plain SharedPreferences (`lethe_tera`) keyed by ring hash | Rollback evidence, not secrecy; current per-tap `meta.tera` binding; still not clone-proof; identity reset clears counters |
| Signed revocation list | `noBackupFilesDir/revocations/list.json` + cached epoch/hash in `lethe_revocations` prefs | Integrity/issuer trust; offline/opt-in; no private key material stored |
| CoRDe PIN verifiers + single designated decoy id | App-private JSON (`CoRDeStore`) | Procedural coercion resistance; PBKDF2 (120,000 default, min PIN length 6, no throttle); reserved package validated at setup and auto-opened into the in-app viewer after confirmed destruction; not undetectable |
| Factory issuer private key | Debug: public documented test seed compiled into debug builds. Release: none in repo/APK by default | Production operator key must be supplied offline; `tools/issuer_cli.py` is an offline model, not an HSM |
| Release issuer public anchor | `BuildConfig.LETHE_ISSUER_PUBLIC_KEY_HEX` in release | Real split from debug test key; default anchor has no live private key, so release provisioning needs an operator key/rebuild; not a production-provisioned trust chain |
| Issuer-signed revocation key | Same issuer trust anchor | Offline list distribution; the app cannot self-recover; revoked-ring enforcement only when the current list is held |

## 2. Trust boundaries

1. **Device/app process + AndroidKeyStore.** Trusted at the stated threat
   model. Malware in-process, root/custom runtime, a memory dump before wipe,
   or a modified app is out of scope. In release, identity keys must be
   TEE/StrongBox Ed25519 (API 33+); the biometric gate is app-level.
2. **NFC OOB.** The ring image and the TERA record are read over physical NFC.
   The product requires a valid issuer seal, TERA record, AOTBC hard gates and
   a revocation check before pinning; the peer ring is the identity pin. The
   physical read is the ring+TERA pin, **not** the signed Tap1/Tap2 channel
   (those travel over the TCP/Wi-Fi Direct link).
3. **Network.** TCP/Wi-Fi Direct is hostile; no TLS. Identity/authenticity come
   from rings, signed taps, the signed envelope and pinned keys; confidentiality
   from the v2/v3 AES-256-GCM flight; receipt from the directional HMAC.
   HELLO/READY and FLIGHT_META hints are not identity/authenticity.
4. **Factory/issuer.** Debug is factory-enabled with public test material;
   release is verifier-only with a separate anchor and no factory seed. The
   split is real, but the default release anchor has no live private key and
   release is debug-signed: not a production trust chain. Release assets still
   contain public vector-fixture seeds (separate, unpinned). No HSM/offline
   custody/production rotation exists.
5. **Cooperating runtime.** Policy enforcement, view accounting and KeySlot
   destruction are performed by the cooperating receiver app. A malicious
   receiver that skips policy/destroys, extracts keys, or copies plaintext is
   outside the guarantee. The app-layer controls (one pin, one session,
   in-app viewer, `FLAG_SECURE`, pre-accept verification, cache clear) are
   real in this app but remain app-level.
6. **Viewer boundary.** Decrypted plaintext is readable only in the in-app
   viewer; the manifest declares no `FileProvider` and LETHE is not an external
   file handler. That removes the external-viewer/cache-sharing path that
   existed at baseline. It does not stop a camera, a modified app or a user
   copying what is on screen.

## 3. Threat model

**In scope.** Active network attacker (observe/drop/delay/reorder/duplicate/
truncate/modify link messages); participant with a validly issued ring but not
the device key (cloned tag, alien keystore); replay of old taps, envelopes,
frames, extra messages and TERA records; policy tampering/recipient
substitution; AAD/context substitution; v1/v2/v3 cross-protocol reuse;
downgrade of the signed key schedule; weak-tap AOTBC manipulation within the
signed inputs; TERA rollback/replay attempts; revocation-list rollback/fork/
wrong-issuer; offline PIN guessing; coercion at the UI level (with the stated
CoRDe limits); a stolen/dead or compromised-key ring when a current revocation
list is held; one-time ring-pin reuse and one-connection reuse at the app
layer; viewer cache/plaintext leaving the app through normal UI paths.

**Out of scope.** Device compromise/malware/root/instrumented runtime; memory
dumps before/after best-effort wiping; modified endpoint app (including skipping
the biometric gate, `FLAG_SECURE` or the viewer); physical relay/distance
bounding and authenticity of AOTBC measurements; side channels (timing, power,
EM, cache, RF); physical NAND sanitisation, wear-levelling, journal/backup
recovery; quantum adversaries; availability/DoS and clock skew; production
issuer custody and HSM; RF/NFC hardware assurance; coercion that forces the
real PIN or inspects storage; a photograph of the screen.

**v3-specific adversary notes.**

- **Rollback/clone.** A tag copy at a lower/equal counter is rejected only
  after a higher counter was recorded; pin reads accept equal counters and
  first contact is TOFU. A clone at the current counter can pass in the
  TOFU/equal window; v3 session taps require a **strictly greater** counter
  than last seen and `>=` the pinned baseline, but a simultaneous clone/copy at
  the current signed counter is still not prevented. Device-signed, not
  issuer-signed; counters in plain prefs; identity reset clears them.
- **Offline revocation.** A revoked ring is rejected only by a verifier that
  holds the current signed list. A rollback to an older signed list by the
  verifier itself is rejected by epoch/fork rules; an un-updated verifier
  accepts old rings. There is no online distribution or transparency log.
- **AOTBC spoofing.** Hard gates and the signed extra round are real checks on
  signed inputs, but the sender chooses the inputs. A key-owning peer can sign
  fabricated passing values; the extra round is a liveness/freshness and
  transcript-binding control, not a relay/distance proof. Weights/threshold are
  arbitrary and uncalibrated.
- **Time-lock bypass.** `not_before` is enforced only by the cooperating app
  against a caller/device clock. The receiver's KeySlot already holds the key
  before `not_before`; a modified runtime or changed clock bypasses the gate.
  It is not cryptographic timed-release.
- **Biometric/Keystore app-level.** The release prompt is an app-layer gate; no
  Keystore `CryptoObject` or `setUserAuthenticationRequired` binds the identity
  key to user auth. A modified app or direct signer call bypasses it. The
  Keystore-backed identity key itself can still be used only by the app's
  process holding the alias; the prompt is not the key's access control.
- **Release trust anchor.** The debug public test key is not accepted by
  release; release pins a different anchor. But the default release anchor has
  no live private key (so it cannot be used for normal provisioning until an
  operator rebuilds with their key), release is debug-signed, and no HSM/
  custody/rotation exists. Release assets contain public vector-fixture seeds.

## 4. Security properties (current v2/v3)

| Property | Current mechanism | Status | Caveats |
|---|---|---|---|
| Ring issuer authenticity | Ed25519 issuer sig over `owner_id‖device_pub‖recovery_hash`; verifier pins its issuer | Implemented/Checked | Debug seed is public; release pins separate anchor with no live key; not a production trust anchor |
| Device identity binding | Tap/response/envelope/TERA signed by the device key in the ring; release identity TEE/StrongBox only | Implemented/Checked | Cloned ring alone cannot sign; release API 26–32 fails closed; debug wrapped-software is not hardware-backed |
| v2 tap transcript | `canonV2` domain+LP+canonical meta+optional response; strict decode | Implemented/Checked | v2 wire unchanged; `meta.tera` optional for legacy v2 |
| v2 full-transcript response | Response binds Tap1 hash, challenge, receiver id/ring, session; Tap2 signs it | Implemented/Checked | Challenge is sender-generated; freshness via ts+nonce |
| Replay/freshness | ±60 s; timestamped nonce map pruned only by age; capacity 4096 fail-closed; shared both roles; persistence via `ReplayStore` | Implemented/Checked | Clock-based; failed persistence is a disclosed limit; legacy plain snapshot accepted with implicit now |
| AOTBC admission | Mandatory `meta.aotbc`; strict fields; hard gates (`attestation=true`, tap_ms 50–5000, motion_var 0–0.5, retries 0–3); recompute score; match `trust_score` within 0.0005; valid score <0.70 triggers the signed extra round | Implemented/Checked | **Sender-reported heuristic, not a security control.** Spoofable; weights uncalibrated; extra round does not authenticate physical tap/relay; `attestation` is a signed boolean |
| AOTBC extra round (v3) | Fresh 32-byte challenge + 16-byte nonce; `TapExtraV3` signed by weak-tap owner; both directions; max 2 rounds; transcript hash bound into `LETHE:v3:master||extraHash`; stripped extra breaks MAC/GCM | Implemented/Checked | Liveness/freshness/transcript-binding only; no distance proof; device-reported inputs; no formal proof |
| Key exchange | Ephemeral X25519, zero peer/shared rejection, shared wiped | Implemented/Checked | Classical only; no PQ hybrid |
| v2 key schedule | HKDF master/manifest/receipt + per-chunk HKDF; session salt/domains | Implemented/Checked | **Not forward-secret**; master persisted wrapped in KeySlot |
| v3 key schedule | `chainRoot`; manifest from chainRoot; per-chunk one-way `K_{i+1}`; receipt from master; chained keys bound to `i`, `totalChunks`, direction | Implemented/Checked | **Not unrestricted forward secrecy:** `chainRoot` persisted for multi-view; compromise before final view exposes all chunks; manifest-MAC forgery follows; best-effort wipe |
| v3 flight | 0x03 frame; 168-byte AAD incl. direction; v3 AAD/manifest/receipt domains; deterministic nonce; streaming verify; exact frame count | Implemented/Checked | Nonce safety rests on unique per-chunk keys; schedule must equal signed envelope and package meta |
| Context binding | v2 164-B AAD; v3 168-B AAD; session, both pubs, policy digest, filename hash, index, total, (v3) direction | Implemented/Checked | v2/v3 are distinct; cross-schedule flight/envelope confused only via signature/binding checks (tested) |
| Flight integrity | keyed manifest MAC; v3 uses `manifestKey=HKDF(chainRoot,…)`; digest/size/count checked before release | Implemented/Checked | Keyed MAC closes v1 unkeyed manifest; v3 adds domain and chain-root binding |
| Receipt | v2 receipt key (master); v3 directional r2s receipt key (master + BE32(1)); constant-time verify | Implemented/Checked | Sender verifies before claiming success |
| Envelope/policy integrity | Ed25519 PCCP v2 signature; optional signed `schedule`; policy digest recompute; strict decode | Implemented/Checked | v3 schedule is inside the signed map; absence means v2; unsupported values fail closed |
| Policy authorization | Recipient pub/label selection; max views ≥1; not_before; expires_at; destruction; time-lock receipt/view split | Implemented/Checked | `not_before` is an **app-enforced view gate** and the receiver holds the key; `"*"`+label label-only; extra recipients not product-flow decryptable |
| TERA record integrity | 105-B device-signed record; parsed against carrying ring; two-record NDEF; owner self-attest with interrupted-attestation repair | Implemented/Checked (JVM/emulator store) | Device-self-signed, not issuer-signed; rewritable NDEF; hardware untested |
| TERA rollback/clone | Pin read `counter >= lastSeen`; v3 per-tap `meta.tera` in signed tap, `counter > lastSeen` and `>= pinned`; commit only after all gates; own-ring attestation gate app-layer | Implemented/Checked | **Not clone prevention:** TOFU first contact; pin read still accepts equal; simultaneous clone at current counter passes; plain SharedPreferences; identity reset clears counters; physical tag untested |
| v3 per-tap TERA binding | `meta.tera={counter,ring_hash16,record}`; 105-B record; missing/mismatch/replay fail closed for v3 taps; record inside signed meta | Implemented/Checked | Same clone/rollback limits; v2 legacy callers with `requireTera=false` can still accept tera-less v2 taps (not the product flow) |
| Revocation | Signed `LETHE:REVOKE:v1` canonical list; issuer pin; epoch rollback/fork rejected; corrupt state fail-closed; checks at ring load/import/provisioning, pin and session start | Implemented/Checked | **Offline/opt-in:** only verifiers holding the current list enforce; un-updated phones accept old rings; no online refresh; recovery needs offline issuer key + recovery code |
| CoRDe PIN classification | PBKDF2-HMAC-SHA256 (120,000 default), min 6 chars, both verifiers constant-work, DURESS preferred | Implemented/Checked | Short PIN guessing still possible offline; no unlock throttle; not memory-hard |
| CoRDe duress behavior | DURESS destroys all real KeySlots except one designated decoy (confirmed, orphan sweep), clears cache, then auto-opens the reserved package via the normal policy/viewer path; one view consumed | Implemented/Checked (emulator) | **Procedural, not undetectable:** primary PIN coercion defeats it; static copy/logs/Dev surfaces; no user study; decoy exemption uses unsigned `meta.id`; deletion non-atomic; auto-open consumes a view and is subject to the reserved package's own policy |
| Erasure timing | Final view: consume view before releasing key; destroy wrapping key + overwrite/unlink slot + wipe memory | Implemented/Checked | **Key destruction only:** no NIST/NAND claim; 64-byte prefix; cache handling below; already-viewed plaintext can be copied/photographed |
| Key/ephemeral wipe | Ephemerals/shared/master wiped in `finally`; abandoned extra-round ephemeral wiped by `abortHandshake`; loader/persist copies wiped; ratchet state/chunk keys wiped | Implemented/Checked (best-effort) | GC/JIT/crash copies; not memory-safe; Python bytes immutable |
| In-app-only viewer | `InAppViewer`; no WebView/share/export/external Intent; path restricted to `cache/opened/<packageId>/`; text non-selectable; no FileProvider/manifest handler | Implemented/Checked at manifest/helper level | No full Compose runtime test of each media renderer/malformed media; still camera/modified app |
| Cache lifecycle | Per-package `cache/opened/<id>` deleted on viewer close/leave; full cache (`opened/`,`stage/`,`lethe-verify/`,`transfer-verify/`) cleared at app start, lock/duress, delete, clear, Settings, CoRDe setup/disable | Implemented/Checked (helper/emulator) | Not cleared on backgrounding while viewer open; no NIST; already-shown plaintext can be photographed |
| `FLAG_SECURE` | `MainActivity.onCreate` adds `FLAG_SECURE`; `SecureWindowInstrumentationTest` asserts the window flag | Implemented/Checked | App-level; does not stop cameras; a modified build can remove it |
| One pin per transfer | `CeremonyGrant` one-shot + synchronized consume; ViewModel consumes before session, clears UI state; own-ring TERA attestation gate; failed/cancelled/auth-refused burns the pin | Implemented/Checked (JVM + instrumentation `OneCeremonyPerTransferInstrumentationTest`) | App-layer, not wire; a modified app can bypass; new pin + connection needed |
| One session per channel | `RealSessionV2.used` + `SingleUseChannels` weak-table claim; second run fails before bytes; new connection/pin required | Implemented/Checked (JVM/instrumentation) | One emulator loopback, not two phones; weak table lets unreferenced channels collect |
| Pre-accept GCM verification | `TransferV2/V3.verifyStaged` discard sink over every frame before ACK/receipt; failure deletes staged ciphertext | Implemented/Checked | View still consumes a view before later failure (disclosed); staged plaintext not persisted in the pre-accept pass |
| Release trust split | Release pins separate anchor, no factory seed, refuses debug test key; operator override via Gradle/env with guard | Implemented/Checked (build/DEX scan) | Default release anchor no live key; release debug-signed; public vector-fixture seeds in assets; no production custody |
| Release hardware/biometric | TEE/StrongBox Ed25519 required; API 33+; API 26–32 fails closed; biometric/device-credential prompt before product signing flows; debug bypasses | Implemented/Checked (unit/instrumentation policy + emulator) | App-level biometric; no real TEE/StrongBox/BiometricPrompt hardware run; wrapping-key level not exposed |
| UI disclosure | Settings "Security & limits" card; transfer/pin copy qualifies AOTBC, FSKE chainRoot, time-lock, CoRDe, hardware/release/demo issuer, erasure; "About & links" states local-only network use | Implemented (source) | Not a security control; text can drift from code without a test |

## 5. Security fixes implemented after the audits (current tree)

The 2027-01-01/02 audit findings are the baseline history; the list below is
the **current** state, not a repetition of historical gaps.

1. **One ring pin = one transfer.** `CeremonyGrant` (one-shot, synchronized,
   no restore, monotonic grant ids, defensive TERA copy) is consumed by
   `LetheViewModel.consumePinnedPeerForSession()` before a session starts;
   `withCeremonyConsumed()` clears all pin fields; failed/cancelled/discarded/
   authentication-refused attempts burn the pin; `clear` never restores.
   `OneCeremonyPerTransferInstrumentationTest` covers pin/start/cancel/failure/
   re-pin and the **own-ring TERA attestation gate** end to end.
2. **Own-ring TERA attestation gate.** After pinning the peer, the user must
   attest their own ring (`ATTEST_OWN`) before starting. This advances the own
   counter so the peer, which recorded the counter it read at pin time and
   requires a strictly greater per-tap counter, accepts the session tap. A new
   pin resets the gate. This is an app ceremony rule; the wire check is the
   per-tap TERA rule in `PROTOCOL_V3.md` §3.
3. **One session per channel/object.** `RealSessionV2.used` (`AtomicBoolean`)
   and `SingleUseChannels` (process-wide weak table) make a session/connection
   single-use; a second transfer needs a new connection and a new ring pin.
   `RealSessionHardeningTest` covers second-transfer/replay and abandoned
   extra-round wiping.
4. **In-app-only viewer; FileProvider/external path removed.** `InAppViewer`
   renders text/images/PDF/audio/video/binary inside LETHE; no WebView, share,
   export or external Intent; path is confined to
   `cache/opened/<packageId>/`. The manifest declares no `FileProvider`;
   `res/xml/file_paths.xml` is deleted; `openDecryptedWith` is gone.
   `VaultInAppOnlyTest` guards the manifest; no external handler exists.
5. **Cache cleared on viewer close.** `closeViewer()`/`clearOpenResult()` and
   the back/leave paths clear viewer state and delete
   `cache/opened/<packageId>` (`clearOpenedPackage`). Full cache clearing
   (`opened/`,`stage/`,`lethe-verify/`,`transfer-verify/`) runs at app start,
   lock/duress, delete, vault clear, Settings and CoRDe setup/disable.
   Instrumentation covers per-package deletion and the full clear. Residual:
   backgrounding while the viewer is open does not clear the copy.
6. **`FLAG_SECURE` restored and regression-tested.** `MainActivity` sets
   `FLAG_SECURE`; `SecureWindowInstrumentationTest.mainActivitySetsFlagSecure`
   asserts it. The baseline APKs built while it was disabled are obsolete;
   rebuild evidence is in `docs/test-results/`. The window flag blocks
   screenshots/recording, not a camera.
7. **Pre-accept GCM verification.** The receiver runs a discard-sink
   `verifyStaged` (every chunk key, AAD and tag) for v2 or v3 before sending
   the receipt; malformed flights delete the staged ciphertext and receive no
   ACK. `RealSessionV2Test`/`RealSessionV3ExtraTeraTest` and the JVM
   `verifyStaged` bad-tag tests cover it. A view may still be consumed before
   a later decrypt failure (documented).
8. **Early key/ephemeral wipe.** The bootstrap ephemeral is wiped on all
   paths; a pending extra round's ephemeral is cleared and wiped by
   `abortHandshake()` on every failure/cancel; completion wipes it in
   `finally`; v3 master is wiped after deriving chainRoot/manifest/receipt;
   ratchet state/chunk keys are wiped; loader/persist slot copies are wiped.
   This is best-effort (GC/JIT/crash copies remain).
9. **CoRDe auto-open into the in-app viewer.** The reserved package is
   validated at setup (`validateDecoyPackage`, without consuming a view). On
   DURESS: `destroyAllExceptDecoy` (confirmed; orphan sweep) → clear opened
   cache → view the reserved package through the ordinary policy/KeySlot/GCM
   path → show it in `InAppViewer`; one view is consumed and the reserved
   package's own policy applies. If auto-open fails after confirmed destruction,
   real keys stay destroyed and the error is generic. Instrumentation covers
   validate/auto-open/retry and cache deletion.
10. **AOTBC hard gates + signed extra round.** Hard ranges fail closed with no
    extra round; valid score <0.70 requires fresh signed extras (fresh
    challenge/nonce, both directions, max 2 rounds) before keys; the extra
    transcript hash is bound into `LETHE:v3:master||extraHash` and stripping it
    breaks MACs/GCM. Still sender-reported and not a relay/distance proof; the
    UI's "tap telemetry" wording reflects that.
11. **v3 FSKE ratchet + `chainRoot` caveat.** One-way per-chunk ratchet with
    domain-versioned keys/AAD/manifest/receipt and 0x03 frames. The chainRoot
    is retained in the KeySlot for multi-view and the UI "Security & limits"
    card states the pre-final-view compromise consequence. v2 schedule remains
    selectable and is not forward-secret.
12. **Replay hardening.** Timestamped map, 60 s window, 4096 fail-closed
    capacity (no eviction of fresh nonces), shared both roles, snapshot
    persistence; corrupt state fails closed. The 128-FIFO descriptions in older
    docs are historical.
13. **Signed issuer revocation + offline recovery.** Canonical `LETHE:REVOKE:v1`
    list with issuer pinning, strict parser, epoch/rollback/fork rejection,
    atomic store, corrupt-state fail-closed, checks at ring load/import/
    provisioning/pin/session; `issuer_cli.py revoke|verify-revocations|recover`
    is the offline authority. Offline/opt-in: un-updated verifiers accept old
    rings; the app cannot self-recover.
14. **Release trust-anchor split.** Release pins a separate anchor (default
    `8fe343fc…4cb09f44`, override via Gradle property/env with guard), has no
    factory seed and rejects the debug test key; debug pins the public test key
    and compiles the seed. Still a split, not a production trust anchor: the
    default release anchor has no live private key, release is debug-signed,
    and no HSM/custody/rotation exists.
15. **Release hardware/biometric policy.** Release requires API 33+ TEE/
    StrongBox Ed25519 (API 26–32 fails closed, no wrapped fallback; loading
    enforces it) and a biometric/device-credential prompt before product
    signing flows (`ensureSigningAuth` before transfer start and ring
    write/attest). Debug allows software/wrapped and bypasses the prompt.
    App-level biometric, no Keystore-bound user auth.
16. **UI claims.** Settings has a concise "Security & limits" card (research
    build, not formally verified, AOTBC heuristic, TERA clone limit, FSKE
    chainRoot, app-enforced time-lock, procedural vault lock, hardware
    untested/debug-signed, erasure not NAND, photographable plaintext). The
    main-UI developer notes were removed; the card is product-safety copy, not
    a "development" note.

## 6. Claim ledger (safe wording)

| Claim | Allowed? | Safe wording |
|---|---|---|
| "The Android app implements the v2 protocol end to end" | **Yes** | "The app (2.0.0) implements the v2 wire/core path and uses the v3 addendum by default. v1 wire code remains for legacy tests/reference." |
| "v3 is fully implemented" | **Qualified** | "The v3 additions in PROTOCOL_V3.md are implemented and covered by JVM/instrumentation/vector tests: `fske_ratchet_v3`, signed extra AOTBC round, per-tap TERA, revocation, release anchor/hardware/biometric policy, plus app-layer ceremony/viewer/FLAG_SECURE controls. Not formally verified and not hardware-validated." |
| "Byte-compatible between Kotlin and Python v2" | **Yes** | "Byte-identical outputs for the committed 816,305-B `lethe_v2_vectors.json` (SHA-256 `4e109aa6…c053ea`); Python v2 33/33, v3 10/10 on the 839,547-B `lethe_v3_vectors.json` (SHA-256 `97436a83…f44e06`)." |
| "All scripted attacks are blocked" | **Yes, as a deterministic battery** | "164/164 JVM tests (17 suites) and 68/68 instrumentation tests pass; these are scripted deterministic checks, not statistical evidence and not a proof." |
| "v2 is not forward-secret" | **Yes (v2 schedule)** | "The v2 per-chunk HKDF schedule has no ratchet; `masterKey` is retained wrapped in the KeySlot until erasure. The product default v3 schedule adds a one-way per-chunk ratchet, but retains `chainRoot` in the slot for multi-view, so compromise before the final view exposes all chunks. Not unrestricted forward secrecy." |
| "FSKE / forward-secure key evolution" | **Qualified** | "v3 implements a one-way per-chunk ratchet with `chainRoot` retained for multi-view. Do not claim full forward secrecy, post-compromise security or hardware-protected keys." |
| "AOTBC is measured / a security control" | **No / heavily qualified** | "AOTBC is sender-reported tap telemetry and an admission heuristic: the app measures and signs inputs; hard gates reject malformed/out-of-range inputs; a valid score below 0.70 requires a signed fresh-challenge extra round bound into the keys. The sender chooses the inputs, weights are uncalibrated, and it is not a relay/distance proof or a security control." |
| "AOTBC extra round prevents relay/clone" | **No** | "The extra round is a signed liveness/freshness and transcript-binding control. It is not distance bounding, relay-proof or clone-proof." |
| "TERA prevents cloning" | **No** | "TERA is a device-signed monotonic counter with local rollback evidence. First contact is TOFU; pin reads accept equal counters; a simultaneous clone at the current counter can pass. v3 session taps require a strictly greater counter than last seen and >= the pinned baseline, which narrows stale reuse, but this is not clone prevention." |
| "CoRDe resists coercion / undetectable" | **Qualified / No** | "CoRDe is a procedural duress path: a secondary PIN destroys all real KeySlots except the single designated decoy (confirmed, orphan sweep) and auto-opens the reserved package into the in-app viewer (consuming a view). Primary-PIN coercion defeats it; static copy/logs/Dev surfaces have limits; no coercion study; not undetectable." |
| "Release is verifier-only and has no issuer private key" | **Yes, scoped** | "Release compiles no factory issuer seed, pins a separate issuer anchor, and rejects the debug test public key. The default release anchor has no live private key, so provisioning release-accepted rings needs an operator key pair and rebuild. Release assets contain public vector-fixture seeds; release is debug-signed; no HSM/custody/rotation. This is a split, not a production trust anchor." |
| "Release issuer trust anchor / production trust split" | **No** | "Verified debug-factory / release-verifier split with a separate release anchor; the default release anchor is a placeholder with no live key. Not a production-provisioned trust anchor." |
| "Hardware-backed / TEE / StrongBox / biometric" | **Only with positive evidence** | "Release requires TEE/StrongBox Ed25519 (API 33+; API 26–32 fails closed) and an app-level biometric/device-credential prompt before product signing flows; debug allows software/wrapped and bypasses the prompt. No real-device TEE/StrongBox/BiometricPrompt validation exists; the API 34 emulator reported `software`; the biometric gate is not Keystore-enforced." |
| "Files open only in LETHE's in-app viewer" | **Yes (current tree)** | "The manifest declares no FileProvider and no external file handler; the viewer has no WebView/share/export/external Intent and only resolves paths under `cache/opened/<packageId>/`. Closing the viewer deletes that cache copy; full cache is cleared at app start/lock/duress/delete/clear/Settings. Not cleared on backgrounding while the viewer is open; a camera can photograph the screen." |
| "Screenshots/recording are blocked" | **Yes, while FLAG_SECURE is built in** | "`MainActivity` sets `FLAG_SECURE`; `SecureWindowInstrumentationTest` asserts the window flag. A camera can still photograph the screen; a modified build can remove the flag." |
| "One ring pin per transfer / one session per connection" | **Yes, app-level** | "`CeremonyGrant` + ViewModel consume the pin before a session; a failed/cancelled/auth-refused attempt burns it; own-ring attestation is required after pinning; `RealSessionV2.used` and `SingleUseChannels` make a session/connection single-use. These are app-layer controls, not wire, and a modified app can bypass them." |
| "Revocation is available / stolen rings stop working" | **Qualified** | "Offline signed issuer revocation lists are verified and enforced when imported. Only verifiers holding the current list enforce it; un-updated phones accept old rings; the app cannot self-recover; recovery needs the offline issuer key and recovery code." |
| "Time-lock / decryption is refused" | **No / qualified** | "`not_before` is an app-enforced view gate; the receiver's KeySlot already holds the key; a modified client or clock bypasses it. Not cryptographic timed-release." |
| "NIST SP 800-88 / physically erased" | **No** | "Erasure is logical key invalidation in a cooperating runtime: wrapping-key deletion, 64-byte slot prefix overwrite/unlink, best-effort memory wipe. No NAND/physical sanitisation, journal/backup or already-shown plaintext guarantee; cache clear is per the viewer lifecycle above." |
| "In-app-only viewer removes all plaintext copies" | **No** | "The viewer constrains normal UI paths and clears its per-package cache on close. A camera, user copy, modified app, device compromise, memory dump or backgrounding while the viewer is open is outside that guarantee." |
| "No network permissions" | **No** | "The app holds INTERNET and Wi-Fi/location/NFC/biometric permissions. It has no server/cloud/analytics endpoint; INTERNET is used for the local TCP peer link." |
| "Independent review" | **No** | "Internal AI-assisted review and adversarial audits (same model family); not an independent human/third-party review." |
| "Formally verified / Tamarin-proven" | **No** | "No formal verification. A Tamarin draft exists and is not machine-checked; no lemma proved; no game-based definitions/reductions." |
| "Post-quantum / quantum-safe" | **No** | "Classical Ed25519/X25519/HKDF-SHA256/HMAC/AES-256-GCM; no PQ hybrid." |

## 7. Residual limitations (must accompany every claim)

1. **No formal verification.** No machine-checked Tamarin run, no lemma, no
   game-based definitions or reductions. The draft covers the symbolic protocol
   only. Deterministic tests/vectors are engineering evidence.
2. **No hardware validation.** Physical NTAG215 ring+TERA write/read/attest/
   rollback, accelerometer AOTBC, NFC flows, Wi-Fi Direct group formation and
   two-phone transfer, StrongBox/TEE, BiometricPrompt and a real release-device
   run are unvalidated. The emulator has no NFC and the loopback tests are one
   emulator over TCP. Two phones + rings remain pending.
3. **AOTBC is sender-reported.** Hard gates and the signed extra round are real
   checks on signed inputs, but a key-owning peer can sign fabricated passing
   values; weights/threshold are uncalibrated; not a relay/distance or admission
   security control. The extra round is liveness/freshness/transcript binding
   only; `attestation` is a signed boolean, and the per-tap TERA proof is a
   separate field (not a binding of the AOTBC measurement to the tag beyond both
   being signed in the same tap).
4. **TERA is rollback evidence, not clone prevention.** Device-self-signed (not
   issuer-signed); first contact TOFU; pin reads accept equal counters; session
   taps require strict `>` and `>=` pinned baseline, but a simultaneous clone at
   the current counter can pass; tags are rewritable ordinary NDEF; counters are
   plain SharedPreferences; identity reset clears counters (including peer
   last-seen); physical tag behaviour is untested.
5. **v3 ratchet / chainRoot.** `chainRoot` is retained in the KeySlot for
   multi-view; compromise before the final view exposes all chunks and permits
   manifest-MAC forgery for that package. The one-way ratchet gives a per-chunk
   forward-secrecy property only for the live state after a chunk is processed;
   it is not unrestricted forward secrecy, post-compromise security or hardware
   protection. Memory wiping is best-effort.
6. **Time-lock.** App-enforced view gate; receiver holds the KeySlot key before
   `not_before`; a modified client/clock bypasses it. Not cryptographic
   timed-release.
7. **CoRDe.** Procedural, not undetectable; primary-PIN coercion yields the
   real vault; no coercion/usability study; static copy, logs and Dev surfaces
   have limits; duress deletion is non-atomic; decoy exemption uses unsigned
   `meta.id`; no unlock throttle beyond the existing 500 ms error delay; short
   PINs remain offline-guessable. Auto-open into the in-app viewer is not a
   guarantee of indistinguishability and consumes a view.
8. **Revocation is offline/opt-in.** Only verifiers holding the current signed
   list enforce it; un-updated phones accept old rings; no online distribution,
   transparency log or refresh; the app cannot self-recover; recovery requires
   the offline issuer key and recovery code. Revocation matching is by device
   key; an owner-only query is not a revocation decision.
9. **Release trust chain and issuer.** Debug seed is public test material;
   release has a separate anchor but its default has no live private key;
   release provisioning requires an operator key pair and rebuild; release
   assets contain public vector-fixture seeds; release is debug-signed; no HSM/
   offline custody/production rotation. The split is real but not a production
   trust anchor.
10. **Hardware/biometric policy is release-only and app-level.** API 26–32
    release fails closed; release keys must be TEE/StrongBox; the biometric/
    device-credential prompt is app-level (no Keystore `CryptoObject` or
    user-auth-bound key). Debug permits software/wrapped identity and bypasses
    the prompt. Wrapping-key security level is not exposed; no real-device
    TEE/StrongBox/BiometricPrompt validation.
11. **Erasure is cooperating-runtime key destruction.** No NIST SP 800-88 or
    physical NAND sanitisation; slot overwrite is a 64-byte prefix + unlink;
    filesystem journals/NAND/backups are out of scope; already-viewed plaintext
    can be photographed or copied; the in-app viewer removes its cache on close/
    leave, but not on backgrounding while open; memory dumps/GC copies remain.
12. **Unsigned app-private `meta.json`.** Display/peer-binding metadata is not
    signed; local tamper requires app compromise (out of scope). Additional
    recipient policies are carried/signed but the product session key is tied to
    the pinned peer; no per-recipient key wrap; `"*"` + concrete label is
    label-only.
13. **Classical primitives only.** No post-quantum hybrid. No side-channel/
    energy/performance baselines, no user study, no independent third-party
    review; all audits are internal same-model AI-assisted.
14. **Transport.** Plain TCP/Wi-Fi Direct, no TLS; identity from rings/signed
    taps/envelope/pinned keys, not transport. HELLO/READY and FLIGHT_META hints
    are unauthenticated; pre-auth READY discloses device name/public key to
    local hosts; DoS/clock skew and physical relay are out of guarantee.
15. **Viewer/media test gap.** There is no full Compose runtime test of every
    media renderer or malformed/large media file; manifest-level in-app-only
    guards and cache helper tests exist. A malformed media file may fail to
    render; it stays inside LETHE and the view may already be consumed.

## 8. Nonce, AAD and key-schedule analysis (v2 + v3)

**v2 schedule (unchanged).** `KeysV2.derive` uses HKDF-SHA256 with the 16-byte
`sessionId` salt. Distinct domains separate master/manifest/receipt/`FSKE`;
`chunkKey_i` includes `BE32(i)` and `BE32(totalChunks)` under
`LETHE:v2:FSKE`. `masterKey` is only an IKM and is never used directly as an
AEAD key. `shared` is wiped after derive; sender/receiver derive and wipe each
chunk key. **Audit correction (historical, still true for v2):** this schedule
is **not forward-secret**; there is no ratchet and `masterKey` is retained
wrapped in the KeySlot until erasure. The wire string `LETHE:v2:FSKE` is
retained for compatibility.

**v3 schedule.** `master = HKDF(shared, sessionId, "LETHE:v2:master")` (or
`"LETHE:v3:master"||extraHash` when an extra round ran); `chainRoot =
HKDF(master, sessionId, "LETHE:v3:FSKE:root"||BE32(N))`; `manifestKey =
HKDF(chainRoot, sessionId, "LETHE:v3:manifest")`; `receiptKey = HKDF(master,
sessionId, "LETHE:v3:receipt"||BE32(1))`; `chunkKey_i = HKDF(K_i, sessionId,
"LETHE:v3:FSKE:chunk"||BE32(i)||BE32(N)||BE32(d))`; `K_{i+1} = HKDF(K_i,
sessionId, "LETHE:v3:FSKE:next"||BE32(i+1)||BE32(N))`. `chainRoot` is
persisted as the slot key; every view re-derives the chain; `K_N` and per-chunk
keys are wiped. `manifestKey` is checked to equal `HKDF(chainRoot,…)`.

**Nonce construction.** v2 and v3 both use
`nonce_i = sessionId16[0..3] || BE32(i) || BE32(0)` (12 bytes). Within a
session the 32-bit index is unique and each nonce is paired with a fresh
chunk key; across sessions the fresh X25519 secret changes the keys and the
full session id enters HKDF. A `(key, nonce)` collision would require
ephemeral-key reuse or compromise. The four zero bytes are structure, not
entropy; safety rests on per-chunk key uniqueness. v3 uses the same nonce
layout with v3 keys and frame version `0x03`; the per-chunk key includes the
direction word (the flight uses 0).

**AAD.** v2 is 164 B: `"LETHE:v2:AAD"` (12) || session || sender_pub ||
receiver_pub || policyDigest || filenameHash || index || total. v3 is 168 B:
`"LETHE:v3:AAD"` (12) || the same fields || direction(0). Each ciphertext is
bound to session, both identities, policy digest, filename, chunk position and
flight length; v3 also binds the direction. The nonce is checked against
`chunkNonce(session, index)` in parsing, so reorder/duplicate/truncate fail
before/at GCM. Trailing bytes are rejected; non-final chunks must be 65 536
bytes; the final chunk 1..65 536; an empty file has 0 frames. `verifyStaged`
streams frames (no whole-file read) into a discard sink.

**Manifest/receipt.** v2 domains `LETHE:v2:manifest` / `LETHE:v2:receipt`.
v3 domains `LETHE:v3:manifest` / `LETHE:v3:receipt`; v3 manifest adds domain,
session, BE64 size, BE32 count, digest; v3 receipt adds `BE32(1)` before the
session and is keyed by the directional receipt key. Verification is
constant-time ASCII comparison. v2/v3 envelope `checkManifestMac` selects the
formula from the signed `schedule`; the vault and pre-accept pass use the same
schedule.

**Extra transcript.** v3 `extraHash = SHA256("LETHE:v3:extra-transcript" ||
0x00 || BE32(count) || LP(canonExtra_1) || …)` with all Tap1-owner extras
first (ascending round), then Tap2-owner extras. It is bound into the master
HKDF info as `"LETHE:v3:master" || extraHash`; without an extra round the v2
domain is used. This binds stripping/reordering/adding an extra to key
divergence and MAC/GCM failure.

**PCCP.** `policyDigest = SHA256("LETHE:v2:policy" ||
CanonicalJson({"policy":policy,"policies":policies}))` (v2/v3 unchanged).
Envelope `version` stays 2; v3 adds an optional signed `schedule` key inside
the unsigned map (absent for v2, so v2 canonical bytes are unchanged). Every
`enforcePolicy` recomputes `policyDigest` and compares it with the signed
`policy_digest`, then checks signature, session, policy selection, max views,
not_before, expiry and destruction. `not_before` is accepted/staged at receipt
(effective receipt time may be max(now, not_before)) and enforced at view;
expired signed policy destroys the slot; time-lock/recipient denials do not.

**Cross-protocol separation.** v2/v3 use distinct domains for v3 ratchet,
AAD, manifest, receipt, extra and revocation, and a frame version byte per
schedule. A v3 envelope/package carries `"schedule":"fske_ratchet_v3"` inside
the signature and the package meta must match; a v2 envelope has no schedule
field. The v2 `LETHE-TAP-v2`, `LETHE-RESPONSE-v2`, `LETHE:PCCP:v2` and
`LETHE:TERA:v2` domains are shared by design where the formats are unchanged;
version bytes, schedule tags and signed fields distinguish the message types.
Do not claim a formal proof of non-interchangeability; the vector/negative tests
are the evidence.

## 9. Remaining code-audit observations (accepted/disclosed)

1. **`viewPackage` metadata defaults.** The vault view falls back to stored
   `receiverName`/`receiverDevicePubHex` when a caller omits `viewerId`/
   `viewerPub`. The product ViewModel passes the local identity; non-product
   callers relying on metadata defaults are a defense-in-depth limitation
   (local metadata tamper requires app compromise).
2. **Ingest policy selection.** `ingestReceivedPackage` verifies envelope
   signature, peer key, session, digest, manifest MAC, manifest-key/schedule
   binding, max_views ≥ 1 and selects the policy for the receiver (or accepts a
   membership-checked selected policy); full time/expiry/recipient enforcement
   is re-applied at `viewPackage`. The product path comes from
   `RealSessionV2.runReceiver`, which enforces policy at receipt.
3. **Strict-decode parity.** Kotlin and Python are byte-identical on vectors;
   Kotlin strict decode is tightened for AOTBC/TERA/meta and unknown fields.
   General unknown-field/edge-case parity remains implementation evidence, not
   formal equivalence.
4. **`openBytes` holds plaintext in memory.** `openFile` uses a temp file and
   atomic move; `openBytes` returns a `ByteArray` and cannot zero the caller's
   copy. The vault path uses file/stream operations.
5. **AOTBC `attestation`.** The boolean is signed and hard-gated; the per-tap
   TERA proof is in the same signed tap, but the AOTBC measurement is not
   independently bound to the physical tag beyond being signed by the same
   device. The extra round checks signed inputs and transcript consistency, not
   the physical measurement.
6. **Replay snapshot persistence.** Failed persistence is logged and does not
   mask a handshake; it is a disclosed availability/replay-window limit.
   Identity reset clears TeraStore (including peer last-seen) and even if the
   replay cache persists, TERA baselines can reopen.
7. **Wipe paths.** Wiping is best-effort JVM zeroing. Early-return paths were
   hardened (abort extra, loader/persist copies), but GC/JIT/crash copies and
   library copies remain.
8. **Issuer/anchor and release flow.** The release split is real, but the
   default release anchor has no live private key; release provisioning needs
   an operator key pair and rebuild; release is debug-signed; assets contain
   public vector-fixture seeds. A release device on API 26–32 cannot create an
   identity (fails closed). A release identity requires TEE/StrongBox; the
   emulator's `software` identity is debug-only.
9. **UI privacy/gating.** The main UI now hides package metadata while CoRDe is
   locked and the Developer route is blocked while locked; Settings hides the
   package list and labels are neutral. Earlier audit leaks (Home/top bar
   metadata, static copy, logs, Dev/Transfer gating, disable-error
   distinguishability) were addressed in the current tree, but CoRDe remains
   procedural and logs/static copy can still reveal the feature's existence to
   someone inspecting the app.
10. **CoRDe meta-ID tamper and non-atomic duress.** Decoy exemption reads
    unsigned `meta.id`; local tamper requires app-private write (outside the
    stated model). Decoy deletion is non-atomic across a kill; `decoyId == null`
    with an enabled state destroys all keys; auto-open failure leaves real keys
    destroyed and reports a generic error.
11. **Transport hints and DoS.** `FLIGHT_META` MIME/size are unsigned hints;
    pre-auth READY discloses device name/public key to local hosts; a held
    connection can DoS; peer error strings reach UI/logs. No MITM bypass of
    signed data was found.
12. **Viewer media.** PDF/audio/video/image rendering and malformed/large files
    lack full Compose runtime tests; `resolveOpenedFile` confines paths and
    there is no external/share/WebView path, but a malformed file may fail to
    render (the view may already be consumed). The viewer has no runtime test
    that closing deletes the cache for every navigation path; the helper and
    manifest-level guards are tested.
13. **Schedule/API edge.** v2 callers can pass `schedule=null`; an AOTBC weak
    score on that path still binds `LETHE:v3:master||extraHash` (the v2 chunk
    schedule otherwise uses v2 keys). This is allowed by the shared state
    machine and not a product default; do not describe a v2-schedule weak-tap
    session as byte-identical to a no-extra v2 session.

## 10. Android platform security notes

- **Identity.** Debug: API 33+ Keystore Ed25519 probe, else Keystore-wrapped
  software seed (explicitly not hardware-backed). Release: API 33+ TEE/
  StrongBox Ed25519 only; API 26–32 and non-hardware keys fail closed; no
  wrapped fallback; loading enforces the same policy. Missing backing key never
  rotates silently; explicit reset only. The identity screen reports the
  observed security level; the API 34 emulator reported `software`.
- **Per-package wrapping.** Each package has its own AndroidKeyStore AES-256-GCM
  key; deleting it makes the wrapped slot useless. The public API used does not
  report the AES wrapping key's security level, so the app claims only
  deletion confirmation after strict alias-absence checks (64-byte slot prefix
  then unlink).
- **Storage.** `allowBackup=false`, no-backup storage for slots/revocations;
  the manifest has no FileProvider and no external-file VIEW/SEND handler.
  Plaintext cache lives under `cache/opened/<packageId>/`; per-package copy is
  deleted when the viewer closes/leaves; the full cache (`opened/`, `stage/`,
  `lethe-verify/`, `transfer-verify/`) is cleared at app start, lock/duress,
  package delete, vault clear, CoRDe setup/disable and Settings. It is not
  cleared on backgrounding while the viewer is open. `FLAG_SECURE` is set on
  the activity window and regression-tested; it blocks screenshots/recording,
  not a camera. No NIST SP 800-88 / physical-erasure claim.
- **Transport.** Plain TCP (manual IP) or Wi-Fi Direct; no TLS. Link
  encryption is transport-level, not peer authentication; identity comes from
  rings, signed taps/envelope and pinned keys. `INTERNET` is declared for local
  sockets only; no server endpoint, analytics or cloud.
- **Permissions.** INTERNET, Wi-Fi state/change/network state, NEARBY_WIFI_
  DEVICES, coarse/fine location, NFC, USE_BIOMETRIC. No server/cloud/analytics
  endpoint. Do not claim "no network permissions".
- **Hardware untested.** Physical NTAG215 two-record reads/writes, TERA
  increments/rollback, accelerometer AOTBC, Wi-Fi Direct group formation,
  two-phone transfer, StrongBox/TEE and BiometricPrompt are unvalidated. The
  two-phone hardware run is pending per `HARDWARE_TEST_GUIDE.md` and
  `EVALUATION_PLAN_V2.md`.

## 11. Evidence status

1. **Done (current tree):** v3 FSKE ratchet, extra round, per-tap TERA,
   revocation/recovery, release anchor split, release hardware/biometric
   policy, replay hardening, one-pin-per-transfer, one-session-per-channel,
   in-app-only viewer, cache clear on viewer close, `FLAG_SECURE` + test,
   pre-accept GCM verification, early wipe, CoRDe auto-open, Security & limits
   card. Evidence: 164/164 JVM (17 suites), 68/68 instrumentation (14 classes),
   Python v2 33/33, v3 10/10, revocation 130/130, lint 0/14, vector hashes
   `4e109aa6…` / `97436a83…`.
2. **Not done:** physical two-phone/NFC/Wi-Fi Direct/StrongBox/TEE/
   BiometricPrompt run; two-phone measurements; Tamarin/any formal
   verification; game-based definitions/reductions; independent third-party
   review; user study; performance/energy baselines.
3. **Not a research contribution yet:** no hardware evaluation, baselines,
   performance results, user study or formal proofs; low novel delta
   (engineering/systematisation report defensible). The patent disclosure
   (`PATENT_DISCLOSURE_V2.md`) states the same low-novelty conclusion; the v3
   additions do not change it.

## 12. Historical audit record (2027-01-01/02), kept as history

This section is **not the current state**. It records what the independent
audit (`AUDIT_LEAD_2027-01-02.md`) and the earlier reviews found at the
2027-01-01/02 baseline, so the fixes above can be checked against the original
defects. All counts here are baseline counts and are superseded by §0.

- **Baseline counts:** 146 JVM / 63 instrumentation at HEAD `6e623fe`; 163/65
  during the audit before the last fixes; earlier review counts 85/85 and 39/39
  are historical. The v2/v3 vectors were already at the current hashes; v3
  tests were already present in the baseline tree. The `FLAG_SECURE` regression
  was found disabled by a TEMP QA edit during the audit and restored in source
  during the audit; APKs built while it was disabled were obsolete.
- **User defect (a) at baseline:** the peer ring pin was not consumed and
  survived Home/cancel/DONE; a second file could reuse it. Current fix:
  `CeremonyGrant` + `withCeremonyConsumed` + `SingleUseChannels` + session
  `used` (the old v1 review's "one pin reused" issue is fixed in the current
  tree).
- **User defect (b) at baseline:** `openDecryptedWith` + `FileProvider`
  exposed `cache/opened` to external viewers. Current fix: FileProvider and
  file_paths removed, in-app viewer, cache clear on close, manifest guard.
- **Audit claim gaps (historical):** main UI lacked honest-limits copy; UI
  labels overstated AOTBC "proximity", FSKE, and time-lock; docs still said
  "no ratchet/not forward-secret", "CoRDe does not auto-open", "no
  FLAG_SECURE", "FileProvider exposes cache/opened", "release pins the same
  public test key", "no recovery flow"; test counts/hashes stale. These were
  the D-1/D-2/C-1/C-2/C-3/C-4/C-5/E-1 findings. The current tree addresses
  the code/UI/doc items as listed in §5 and the current counts/hashes above;
  the historical statements must not be reused as current claims.
- **Other historical fixes already in the baseline:** mandatory `meta.aotbc`,
  hard range gates, policy-digest recomputation, single designated decoy +
  orphan sweep, CoRDe corrupt-state fail-closed, disabled-lock real-PIN gate,
  time-lock accepted at receipt/denied at view, release factory split,
  streaming `verifyStaged`, emission of a device-signed per-tap TERA record.
- **Still-valid historical warnings (unchanged in current tree unless listed
  above):** CoRDe is procedural; AOTBC is a sender-reported heuristic; TERA is
  device-signed and TOFU/equal-counter at pin reads; issuer custody is not
  production; no NIST physical sanitisation; no formal proof; debug-signed
  release; Token/claim surfaces must state limits. See §7 for the current
  residual list.
- **Baseline APK hashes** (debug `228C4702…BAA2`, release `A56C31BF…4356C`,
  sizes 21,045,844 / 14,864,387 B) are historical; they predate the fixes and
  are not the current artifacts. Use the current TESTING/RESULTS evidence, not
  these values.

*End of SECURITY_V2.md. v2 wire/vectors remain authoritative for v2; v3
additions are specified in PROTOCOL_V3.md. No formal verification, no
hardware validation, no NIST sanitisation claim, no clone-proof TERA.*
