# LETHE v2/v3 — Architecture

**Snapshot 2027-01-02.** Scope: Android app in `android/`
(`com.projectlethe.app`, `versionName 2.0.0`, `versionCode 3`). This document
maps modules to responsibilities and data flow. Normative wire bytes are in
[PROTOCOL_V2.md](PROTOCOL_V2.md) for the v2 wire and
[PROTOCOL_V3.md](PROTOCOL_V3.md) for the v3 additions. Security analysis and
claim limits are in [SECURITY_V2.md](SECURITY_V2.md).

**Current evidence:** 164/164 JVM tests (17 suites), 68/68 instrumentation tests
(14 classes, API 34 emulator), Python v2 33/33 and v3 10/10, archived offline
revocation/recovery 130/130, lint 0 errors/14 warnings. Vector hashes:
v2 `4e109aa6…c053ea`, v3 `97436a83…f44e06`. No formal verification and no
physical hardware validation.

**v3 in one paragraph.** v2 wire/vectors are preserved. The product defaults
new packages to the v3 `fske_ratchet_v3` schedule (0x03 frames, 168-byte AAD,
v3 manifest/receipt domains; `chainRoot` held in the KeySlot for multi-view).
v3 taps carry a signed per-tap TERA proof in `meta.tera`; a valid AOTBC score
below 0.70 triggers a signed fresh-challenge extra round whose transcript hash
is bound into `LETHE:v3:master || extraHash`; an offline signed issuer
revocation list can reject rings; release pins a separate issuer anchor and
requires TEE/StrongBox Ed25519 + an app-level biometric prompt. App-layer
controls (one pin per transfer, one session per channel, in-app-only viewer,
`FLAG_SECURE`, cache clear on viewer close, pre-accept GCM verification) are
described in §3.6–§3.8 and are **not** wire format.

## 1. Layering

```
┌─────────────────────────────────────────────────────────────────────────┐
│ ui/   Compose screens + LetheViewModel + LetheUiState + InAppViewer       │
│       (Home, Transfer, Nfc, Vault/Package, Device, Settings, Dev)        │
├─────────────────────────────────────────────────────────────────────────┤
│ link/   FrameChannel (+SingleUseChannels), PeerLink, WifiDirectManager,   │
│         RealSessionV2 (HELLO/READY, TAP, EXTRA, ENVELOPE, FLIGHT, ACK)    │
├─────────────────────────────────────────────────────────────────────────┤
│ domain/ CeremonyGrant (one-shot peer-ring pin)                           │
├─────────────────────────────────────────────────────────────────────────┤
│ data/   IdentityStore, KeystoreCrypto, KeystoreEd25519, HardwarePolicy,   │
│         BiometricGate, PocIssuer, RingStore, NfcRing, TeraStore,          │
│         AotbcCollector, CoRDeStore, CoRDeVaultOps, RevocationStore,       │
│         ReplayStore, VaultStoreV2, SealedKeySlotStore, DevLog, DevSettings│
├─────────────────────────────────────────────────────────────────────────┤
│ core/v2/  V2, TapV2, KeysV2, HandshakeV2, PolicyV2, TransferV2,           │
│           FskeRatchetV3, V3Extra, TeraV2, Revocation, CoRDe               │
├─────────────────────────────────────────────────────────────────────────┤
│ core/   v1 wire code (Tap, Handshake, Keys, Transfer, Policy) + shared    │
│         primitives used by v2/v3 (Crypto, Ring, KeySlot, LetheException,  │
│         helpers, PythonJson)                                             │
└─────────────────────────────────────────────────────────────────────────┘
```

`core/v2` uses BouncyCastle + platform JCE; `KeysV2.IssuerV2` reads
`BuildConfig`, so it is not strictly pure JVM. `data/` and `link/` use Android
APIs (Keystore, NFC, Wi-Fi P2P, SharedPreferences, no-backup files, sensors);
`ui/` is Compose + `AndroidViewModel`. v1 wire files (`Tap`, `Handshake`,
`Keys`, `Transfer`, `Policy`, `RealSession.kt`, `VaultStore.kt`) remain only for
legacy tests/reference; shared primitives (notably `core/Crypto.kt`,
`core/Ring.kt`, `core/KeySlot.kt`, helpers) are on the v2/v3 path.

The product flow has no single-phone ceremony and no peer ring-paste fallback
(`CeremonyScreen.kt`/`domain/CeremonyRunner.kt` were removed; `CeremonyGrant`
is the current domain helper). `AppContainer` wires `VaultStoreV2`, `TeraStore`,
`CoRDeStore`, `RevocationStore`, `ReplayStore`; `LetheViewModel` uses
`RealSessionV2` and `CeremonyGrant`.

## 2. Module map

### 2.1 `core/` — v1 wire legacy + shared primitives

| File | Responsibility |
|---|---|
| `core/Crypto.kt` | Ed25519/X25519/HKDF/HMAC/SHA-256/AES-256-GCM primitives used by v1/v2/v3; `wipe` helper |
| `core/Ring.kt` | 128-byte ring format, provision/verify/unpack, NDEF MIME constant |
| `core/KeySlot.kt` | 68-byte self-wiping view-budget slot (`tryView`, `destroyIfConsumed`), reused by the v2/v3 vault; the key stored differs by schedule (v2 master; v3 `chainRoot`) |
| `core/Tap.kt`, `Handshake.kt`, `Keys.kt`, `Transfer.kt`, `Policy.kt` | v1 wire protocol retained for legacy tests/vectors; not the product flow |
| `core/Bytes.kt`, `PythonJson.kt`, `JsonSupport.kt`, `LetheException.kt` | byte/hex/base64 helpers, Python-compatible canonical JSON (v1), strict error types |

### 2.2 `core/v2/` — v2 protocol + v3 addendum

| File | Responsibility |
|---|---|
| `V2.kt` | v2 constants/domains (`PROTOCOL_VERSION=2`, tap/response/master/manifest/receipt/FSKE/AAD/policy/PCCP/TERA, MIME types), `AOTBC_MIN=0.7`, hard gates (`MIN_TAP_MS=50`, `MAX_TAP_MS=5000`, `MAX_MOTION_VAR=0.5`, `MAX_RETRIES=3`), `TP_WINDOW=60`, `CHUNK=65536`, `round3`, `aotbcScore`, `AotbcInput.requireAdmissionGates`, `lp`/`be32`/`be64`, `CanonicalJsonV2` |
| `TapV2.kt` | `TapMessageV2`/`canonV2`; strict transport decode; `meta.aotbc` mandatory (`meta.tera` optional structurally, cryptographically checked in audit); `TapCodecV2.signMessage`/`canonicalResponse`/`verifyResponse` (full-transcript binding); `requireTera` option |
| `KeysV2.kt` | v2 `SessionKeysV2`, `KeysV2.newEphemeral/derive/chunkKey`; master derivation binds `LETHE:v3:master || extraHash` when an AOTBC extra round ran; `IssuerV2` reads the pinned public key and debug factory seed from `BuildConfig`. Release builds have no factory seed and refuse provisioning |
| `HandshakeV2.kt` | `TapFieldV2`, `LetheDeviceV2`: `bootstrapTap`, `receiveTap`/`receiveTapV3`, `completeHandshake`/`completeHandshakeV3`, `bootstrapExtra`/`createExtra`/`receiveExtra`/`completeExtraHandshake`/`abortHandshake`. Audit order: issuer seal → device sig → freshness → replay → labels → AOTBC hard gates → TERA → replay capacity → remember nonce. Returns `ExtraRequired` with no keys when a valid score is <0.70. Extra ephemeral is wiped on abort/completion |
| `PolicyV2.kt` | `PolicyV2`, `EnvelopeV2` (version 2; optional signed `schedule`), `PccpV2.policyDigest/seal/fromJson/verifySignature/checkIntegrity/checkManifestMac/selectPolicy/enforcePolicy`; `checkManifestMac` selects v2/v3 formula from the signed schedule; policy recomputation in every enforce path |
| `TransferV2.kt` | v2 `FlightV2Stats`, `TransferV2.sealFile/openFile/sealBytes/openBytes/verifyStaged/chunkAad/chunkNonce/manifestMac/receiptMac/verifyReceiptMac`; 0x02 frame; atomic temp→rename; discard-sink pre-accept verify |
| `FskeRatchetV3.kt` | v3 constants (`V3`: schedule, domains, frame version, extra constants), `SessionKeysV3`, `KeysV3` (chainRoot/manifest/receipt/chunk/next/master derivation), `FskeRatchetV3` (streaming one-way ratchet, wipe/finalize, fail-closed on tag failure), `TransferV3` (0x03 frame, 168-byte AAD, v3 manifest/receipt MACs, seal/open/verifyStaged, schedule checks) |
| `V3Extra.kt` | `TapExtraV3`, `TapCodecV3Extra` (strict codec, `signExtra`, `validateExtraMeta`), `ExtraChallengeV3`, `ExtraPendingV3`, `ReceiveOutcomeV3`/`CompleteOutcomeV3`, `VerifiedExtraV3`, `ExtraCompleteResultV3` |
| `TeraV2.kt` | 105-byte TERA record create/parse/verify/sign/increment, `ringHash16`, `checkSelfAttest`, `checkSelfAttestForUpdate` (equal→increment, local+1 repair, else fail), `checkPeerPin` (lower rejected; equal accepted; TOFU); `TapTeraProof` for `meta.tera` |
| `Revocation.kt` | `RevocationV3` (strict parse/build/merge/append/checkUpdate), `RevocationList` (signature, canonical JSON, list hash, isRevoked by device_pub, owner query), `RevocationEntry`, strict JSON parser; errors for format/signature/issuer/epoch/fork |
| `CoRDe.kt` | `PinClass`, `PinVerifier` (PBKDF2-HMAC-SHA256), `CoRDe.createState/classify/validatePin`, `PinVaultState`; constant-work evaluation of both verifiers; min PIN length 6; procedural only |

### 2.3 `data/` — Android storage, keys, NFC, sensors, policy

| File | Responsibility |
|---|---|
| `PocIssuer.kt` | BuildConfig issuer split: debug factory seed + public test key; release verifier-only, separate anchor, no factory seed; `provisionRing` throws in verifier builds; `selfCheck` |
| `IdentityStore.kt` | First-run Ed25519 identity. Debug: API 33+ Keystore probe, else Keystore-wrapped software. Release: API 33+ TEE/StrongBox Keystore only, else fail closed (API 26–32 included), no wrapped fallback; load enforces policy; never silently rotates; explicit reset |
| `HardwarePolicy.kt` | TEE/StrongBox = hardware-backed; `acceptsIdentity` enforces release policy; `hardwareRequiredMessage`; wrapped fallback is debug-only |
| `BiometricGate.kt` | App-level `BiometricPrompt`/device-credential gate: API 30+ strong+credential, 28–29 best available, 26–27 strong/weak; cancellation/lockout/missing enrolment errors fail closed; debug bypasses; no Keystore `CryptoObject`/user-auth flag |
| `KeystoreCrypto.kt`, `KeystoreEd25519.kt` | AndroidKeyStore AES-256-GCM wrapping helpers; API 33+ Ed25519 probe/generate/sign/raw-verify, security level |
| `RingStore.kt` | Persists the device's 128-byte ring; debug auto-provision; verifier builds import only; issuance/import/provisioning run the revocation predicate; no silent replacement |
| `NfcRing.kt` | NDEF read/write for ring-only (v1) or ring+TERA (v2/v3); strict MIME/length/issuer/TERA validation; read-back verification; `readV2(requireTera=true)`, `writeV2` |
| `TeraStore.kt` | Plain SharedPreferences (`lethe_tera`) keyed by `ring_hash16`: `lastSeenCounter` (monotonic max), `ownCounter`, `recordSeen`, `setOwnCounter`, `clear`; identity reset clears all |
| `AotbcCollector.kt` | Accelerometer magnitude sampling, population variance (conservative 1.0 if <3 samples), `measure(tapMs,retries,attestation)`; measurements are device-reported |
| `CoRDeStore.kt` | App-private `lethe_corde` PIN state; `setup/classify/disable/isEnabled/decoyId`; corrupt state fails closed (locked, classify NONE); no unlock throttle beyond the existing error delay |
| `CoRDeVaultOps.kt` | `destroyRealKeysAndOpenDecoy`: confirmed `destroyAllExceptDecoy`, clear opened cache, then normal policy/KeySlot/GCM view of the reserved package; returns outcome or generic failure |
| `RevocationStore.kt` | Verified signed list at `noBackupFilesDir/revocations/list.json` + cached epoch/hash prefs; `current()` re-verifies under pinned issuer and cache; `importList` parses/verifies/checkUpdate + atomic write/rollback; missing file/no cache = no list; corrupt state throws; `clear` admin |
| `ReplayStore.kt` | Shared both-role replay snapshot (timestamped `nonce@firstSeen`); legacy plain entries accepted with implicit now; persistence failure is logged, not masked |
| `VaultStoreV2.kt` | v2/v3 vault: `createPackage`, `listPackages`, `viewPackage` (envelope/peer/session/policy/MAC → KeySlot.tryView → decrypt → eager erase), `ingestReceivedPackage` (verify, store ciphertext only, v3 chainRoot or v2 master), `deletePackage`, `clearAllPackages`, `clearOpenedCache`, `clearOpenedPackage`, `validateDecoyPackage` (openable without consuming a view), `markDecoy`, `destroyAllExceptDecoy` (orphan slot sweep, confirmed), `destroyAllRealKeys` (deprecated). Stores v3 `chainRoot`; manifest key re-derived; view consumes a view before decryption (documented) |
| `SealedKeySlotStore.kt` | Wrapped KeySlot per package in `noBackupFilesDir/slots`; one AndroidKeyStore AES key per slot; create/load/inspect/destroyIfConsumed/destroyForPolicyExpiry/deleteSlot; confirmed deletion; wipes loader/persist copies |
| `VaultStore.kt` | v1 legacy vault; not used by product UI |
| `DevLog.kt`, `DevSettings.kt` | Non-secret in-app audit log; developer switch (legacy knobs unused) |

### 2.4 `domain/`

| File | Responsibility |
|---|---|
| `CeremonyGrant.kt` | One-shot peer-ring pin: synchronized `pin`/`consumeForSession`/`clear`; no restore; monotonic ids; defensive TERA copy; `isPinned`/`isConsumed`; failure/cancel cannot restore. App-layer only |

### 2.5 `link/` — untrusted peer transport

| File | Responsibility |
|---|---|
| `FrameChannel.kt` | `FrameType` (HELLO 1, READY 2, TAP 3, ENVELOPE 4, FLIGHT_META 5, FLIGHT_CHUNK 6, ACK 7, ERROR 8), `Frame`, `FrameChannel`, TCP `type(4)‖len(4)‖payload`, max 2 MiB; `SingleUseChannels` weak-table one-session-per-connection claims. Frame type 9 is the signed AOTBC extra round (`RealSessionV2.FRAME_EXTRA`) |
| `PeerLink.kt` | TCP helpers (`openServer`, `accept`, `connect`, `localAddresses`, default port 8988) |
| `WifiDirectManager.kt` | WifiP2pManager host/joiner wrapper, group-owner address, permission/location checks |
| `RealSessionV2.kt` | Transport-agnostic sender/receiver. `used` AtomicBoolean + `SingleUseChannels` on `beginSession`; `requireTera=true`; supplies own TERA proof; drives Tap1/Tap2, AOTBC extra round in both directions (frame 9), envelope with signed `schedule`, v3 or v2 seal, pre-accept `verifyStaged` before receipt, v3 receipt; wipes keys/ephemerals in `finally` and aborts pending extra rounds. Time-locked policies are accepted/staged at receipt and enforced at view |
| `RealSession.kt` | v1 legacy session; not product UI |

### 2.6 `ui/` — Compose presentation

| File | Responsibility |
|---|---|
| `MainActivity.kt` | `FragmentActivity` (for BiometricPrompt); edge-to-edge; `window.addFlags(FLAG_SECURE)`; sets `LetheRoot` |
| `LetheRoot.kt` | Navigation/tabs and nested routes; viewer is the innermost surface (system back closes viewer first); redirects/block package/Dev routes while CoRDe-locked; fatal recovery screen (retry, factory-only provision, import ring, reset, device public key) |
| `LetheViewModel.kt` | Single ViewModel: bootstrap identity/ring/TERA/revocation/vault/logs/CoRDe; transfer state machine; peer pin with issuer + revocation + TERA + AOTBC hard gates; own-ring attestation gate; `consumePinnedPeerForSession`; `ensureSigningAuth` (release biometric gate) before transfer start and ring sign; `openViewer/closeViewer` with cache deletion; `acceptReceived`/`discardReceived`; vault view/delete/clear/cache; CoRDe enable/unlock (REAL/DURESS/NONE; duress → confirmed destruction → auto-open into viewer; neutral copy)/lock/disable (real PIN required); `importRevocationList`; `scrubLockedState` clears cache/pending keys/staged ciphertext on lock/duress/locked refresh |
| `LetheUiState.kt` | Immutable state: `TransferUi` (role, mode, stage, peer ring/TERA/AOTBC, extra required/measurement, ownAttestedSincePin, pinConsumed, notBefore, extra policies, received/sent summaries), `ViewerUi?`, revocation status, CoRDe/vault lock state; `withCeremonyConsumed()` clears all pin material; `visiblePackages` hides all while locked and only the designated decoy in duress |
| `InAppViewer.kt` | Full-screen in-app-only viewer. Renders UTF-8 text (bounded), images, PDF (`PdfRenderer`), audio (`MediaPlayer`), video (`VideoView`), binary hex. No WebView/share/export/external Intent; text non-selectable; canonical path must be a regular file under `cache/opened/<packageId>/`; close/back calls host close (which deletes the cache copy). No full runtime test of every renderer/malformed media |
| `HomeScreen.kt` | Hero actions (Send, Receive, Open vault), device card, recent packages via `visiblePackages`; no single-phone demo |
| `TransferScreen.kt` | Two-phone flow: role; read peer ring (NFC) with AOTBC hard gates and own-ring attestation; payload/policy (views, expiry, app-enforced not-before, note, advanced additional policies); link (Wi-Fi Direct host/join, manual IP); status/pre-accept/accept/discard/cancel; copy qualifies AOTBC as telemetry |
| `NfcScreen.kt` | NDEF reader/writer for ring+TERA: `READ_PEER`, `READ_VERIFY`, `WRITE_OWN`, `ATTEST_OWN`; release biometric gate before ring signing; read-back verification; TERA self-attest repair; hard gates/retries; no `attestation=false` path |
| `VaultScreen.kt` | Locked gate; package list/cards/detail; policy verification chips; view (view button), time-locked/key-destroyed states; envelope JSON; delete; cache notes |
| `OpenOutcome.kt` | `ViewOutcomeCard` (View granted / Key destroyed / cleanup pending; **View in Lethe** button, not external), denied/error cards; copy states in-app-only and cache removal on close |
| `DeviceScreen.kt` | Issuer mode, identity/security level, ring+TERA, write/read/attest/import/provision/rotate, issuer-custody note, revocation status |
| `SettingsScreen.kt` | Device name; vault-lock setup (reserved package chips, primary/secondary PIN, min 6, confirm); neutral vault-lock controls; revocation list import and status; **Security & limits** card; cache clear; developer switch; audit log clear; links; network-permission wording (local link only, no "no network permissions") |
| `DevScreen.kt` | v2/v3 selftest buttons (v2 invariants/attacks/vectors, v3 vectors), AOTBC/TERA/policy notes, v2 flight benchmark, audit log; v1 suites only in factory builds; Dev blocked while locked |
| `Components.kt`, `UiFormat.kt`, `theme/Theme.kt` | UI components/formatting/theme |

### 2.7 `selftest/` and `tools/`

| File | Responsibility |
|---|---|
| `selftest/ProtocolSelfTestV2.kt`, `ProtocolAttackBatteryV2.kt`, `V2VectorChecks.kt` | v2 invariants/attack script/vector checks |
| `selftest/V3VectorChecks.kt` | v3 vector checks (v2 hash unchanged; v3 vector hash/contents) |
| `selftest/ProtocolSelfTest.kt`, `ProtocolAttackBattery.kt`, `ReferenceVectorChecks.kt`, `TestSupport.kt` | v1 legacy suites/helpers; v3 extra/TERA helpers in tests |
| `tools/reference_v2.py`, `generate_v2_vectors.py`, `check_v2_reference.py` | v2 reference/generator/33-check harness |
| `tools/check_v3_reference.py`, `generate_v3_vectors.py` | v3 reference checks (10 groups)/generator |
| `tools/issuer_cli.py` | Offline factory CLI: init/pub/request/provision/verify/revoke/verify-revocations/show-revocations/recover |
| `tools/revocation.py`, `test_revocation.py` | Signed revocation-list/recovery reference and test suite (archived 130/130) |
| `tools/vectors/lethe_v2_vectors.json` | 816,305 B, SHA-256 `4e109aa6156e6f3133a962836d48890d87c43d651331a6c86c1a743079c053ea` |
| `tools/vectors/lethe_v3_vectors.json` | 839,547 B, SHA-256 `97436a83ea42f1cc0b5156b0eb16a77aa2e7975ecf53d74b4c4a9a6243f44e06` |
| `tools/factory_test_key.json` | Documented debug factory keypair (not a secret) |

## 3. Data flow

### 3.1 Provisioning (debug factory build)

```
first launch
  IdentityStore.loadOrCreate() → Ed25519 identity
      debug:   API 33+ Keystore probe (software/TEE accepted) or wrapped-software fallback
      release: API 33+ TEE/StrongBox Keystore only; API 26–32 fails closed; no fallback
  RingStore.getOrCreate(identity)
      └─ PocIssuer.factoryMode ? Ring.provision(devicePub, recoveryCode, testSeed)
                                : throw (import required)
  Device → Write ring + TERA to NFC tag
      └─ NfcRingScreen(WRITE_OWN): release biometric gate → TeraV2.createRecord(identity, ownCounter)
      └─ NfcRing.writeV2(tag, ring, issuerPub, teraPayload)
           NDEF: [ring MIME 128 B] [TERA MIME 105 B] → read-back verify
```

Verifier/release: first launch needs an imported ring. `RingStore.importRing`
validates issuer seal under the pinned release anchor, `ring.devicePub ==
identity.publicKey`, and (if a revocation list is imported) that the ring is
not revoked. Provisioning in release is disabled unless the operator rebuilt
with a key they custody.

### 3.2 Ring attestation and peer pin (NFC OOB)

```
Owner self-attest (Device → Attest ring (TERA increment))
  NfcRingScreen(ATTEST_OWN):
    release biometric gate (ensureSigningAuth) before signing
    NfcRing.readV2(tag, issuerPub, requireTera=true) → ring + TERA record
    tag ring must equal this phone's ring
    TeraV2.checkSelfAttestForUpdate(payload, ring, TeraStore.ownCounter(ring))
        equal → next=local+1; local+1 → repair; else fail closed
    newPayload = TeraV2.createRecord(ring, identity, next)
    NfcRing.writeV2(...) → read-back verify; setOwnCounter only after success
    onOwnTeraCounterUpdated(next): sets TransferUi.ownAttestedSincePin if a peer ring is pinned

Peer pin (Transfer → Read the other phone's ring (NFC) → NfcRingScreen(READ_PEER))
  AotbcCollector samples while the screen is open
  tag callback: t0=...; NfcRing.readV2(otherTag, issuerPub, requireTera=true); t1
  aotbc = AotbcCollector.measure(t1-t0, retries, attestation=true)
  onPeerRead(...) → ViewModel.pinPeerRingV2(ring, teraPayload, aotbc):
    ring.verify(issuerPub); reject own ring; revocation check (peer)
    aotbc.requireAdmissionGates(); score
    TeraV2.checkPeerPin(tera, ring, TeraStore.lastSeenCounter(ring))   // >=, TOFU
    ceremonyGrant.pin(ring, teraPayload, aotbc)                       // one-shot grant
    TeraStore.recordSeen(ring, counter)                               // pin baseline
    store peerRing/peerTeraCounter/peerAotbc/extraRequired; ownAttestedSincePin=false
  on failure: retries++, show error, stay on screen
```

The pin read does not authorize a session by itself: a transfer also needs
the own-ring attestation gate (§3.3) and a readable TERA baseline. The
revocation check and AOTBC hard gates can reject before `ceremonyGrant.pin`.
A cancelled/failed extra verification tap is retried with a fresh NFC read;
the pin baseline is not advanced by the extra tap.

### 3.3 Two-phone transfer (v2/v3)

```
Phone A (sender)                                   Phone B (receiver)
  HELLO {role,name,device_pub,nonce,ts} ─────────►
                                                    ◄── READY {role,name,device_pub,nonce,ts}
  Tap1 (signed; ring,eph,nonce,challenge,
        meta{sender,receiver,session,ts,
             trust_score,aotbc,tera}) ─────────────►  audit: issuer, sig, freshness, replay,
                                                      labels, AOTBC hard gates/score, per-tap TERA
                                                      (peer counter > lastSeen, >= pinned),
                                                      ring == NFC pin; maybe extraRequired
                                                    ◄── Tap2 (signed + full-transcript response,
                                                         meta with receiver's AOTBC/tera)
  audit Tap2 + response; maybe extraRequired
  ── signed AOTBC extra round (both weak directions, frame 9) ──►
      verifier sends fresh challenge; weak-tap owner returns signed TapExtraV3;
      receiveExtra checks owner/ring/signature/freshness/nonce/session/labels/hashes/
      AOTBC/gates/round; score<0.70 and round<2 → fresh challenge; round 2 → fail closed
  ── completeExtraHandshake: transcript hash bound into master; commit TERA ──►
  ACK {tap2_ok} ────────────────────────────────►
  PCCP envelope (version 2, signed; policy; recipient_pub = pinned peer;
      optional signed schedule="fske_ratchet_v3") ─►  verify sig, sender == pinned ring,
                                                      session, schedule supported, policy
  FLIGHT_META (size, chunks, MAC, digest, hints) ─►
  FLIGHT_CHUNK* (v2 0x02 frames or v3 0x03 frames) → receive staged; verify size, digest,
                                                      manifest MAC, pre-accept verifyStaged
                                                      (all chunk keys/AAD/GCM tags, discard sink)
                                                    ◄── ACK {received, bytes, manifest_mac, mac}
  verify receipt MAC (v2 or v3 directional)             on any failure: delete staged, no ACK
  (send temp deletes after)                            ReceivedPackageV2 (staged ciphertext + keys)
                                                       └─ UI: Awaiting receiver acceptance,
                                                          "Pre-accept verified"
                                                       └─ Accept → VaultStoreV2.ingestReceivedPackage
                                                            (verify; store ciphertext; v3 stores
                                                             chainRoot, v2 stores master; wipe staged)
                                                       └─ Discard → wipe keys, delete staged
```

App-layer guards before any of the above: `LetheViewModel.consumePinnedPeerForSession()`
requires the pinned peer, TERA baseline, AOTBC (and extra measurement if
needed), **own-ring attestation after the pin**, and non-revoked peer/own
rings; it consumes the `CeremonyGrant` and clears the UI pin state before the
session. `RealSessionV2.beginSession` then claims the session object and the
`FrameChannel` (`SingleUseChannels`); a second transfer needs a new connection,
session object and pin. `ensureSigningAuth` (release biometric prompt) runs
before the session launch; failure clears the grant. A weak-tap extra round
has no keys until `completeExtraHandshake`; an abandoned round is cleared/wiped.
Only one file travels per pin/session.

### 3.4 Vault view, cache and erasure

```
Vault tab
  if CoRDe enabled and locked → VaultLockedGate ("Enter PIN to unlock vault");
       visiblePackages empty on Vault/Home/top bar; scrubLockedState() already
       cleared cache/pending keys/staged ciphertext
  else list visiblePackages (duress: only the designated reserved package)

VaultStoreV2.viewPackage(id, viewer, viewerPub, now)
  verify envelope signature; sender_pub == pinned peer; integrity/session/manifest MAC;
  schedule == meta.schedule
  PccpV2.enforcePolicy(env, viewer, viewerPub, now, sessionId)
     expired → destroyForPolicyExpiry (only after signature/peer checks)
     time-locked / wrong recipient → deny; slot and view untouched
  SealedKeySlotStore.loadSlot(id).tryView(now)     // consumes a view, unwraps slot key
  v2: manifestKey = HKDF(master, v2:manifest); TransferV2.openFile
  v3: manifestKey = HKDF(chainRoot, v3:manifest); TransferV3.openFile
      (re-derives the one-way chain for this view; wipes chunk keys/states)
  atomic write to cache/opened/<id>/<safeName>; wipe master/manifest
  slot.destroyIfConsumed(now) → final view: delete Keystore alias (confirmed) +
      64-byte slot overwrite + unlink → mark keyDestroyed
  return ViewOutcomeV2 (preview/openedFile/stats/viewsRemaining)
UI: View granted / Key destroyed; "View in Lethe" opens InAppViewer
  viewer close/back/leave → clear viewer/open state + delete cache/opened/<id>
  second attempt after final view → "Access denied. Cryptographic key has been destroyed."
```

`ChainRoot` (v3) is the persisted slot key, so a final-view erasure removes the
only stored key; a compromise before that point exposes the package (see
`SECURITY_V2.md` §7). The cache copy is not plaintext erasure: it is deleted on
viewer close/leave and by the full-cache paths (app start, lock/duress, delete,
vault clear, Settings, CoRDe setup/disable), but not on backgrounding while the
viewer is open. `FLAG_SECURE` blocks screenshots/recording (not a camera).
`cache/opened/` is never exposed via FileProvider or an external handler; the
manifest has none.

### 3.5 CoRDe / vault-lock duress path

```
Settings (lock off) → enableCoRDe(realPin, duressPin, decoyId)
  validate PINs (non-empty, differ, min 6, not all same char)
  validateDecoyPackage(decoyId, viewer): signature/peer/session/MAC/schedule/
      payload digest/policy (including time-lock/expiry/views/recipient) and a live
      KeySlot with >=1 view — WITHOUT consuming a view
  markDecoy(decoyId,true); CoRDeStore.setup; scrub; vaultLocked=true
  Settings switches to neutral "Vault lock" card

Vault gate: PIN → CoRDeStore.classify(pin)  (constant-work)
  REAL   → vaultUnlocked=true; all packages visible; notice "Vault unlocked"
  DURESS → scrubLockedState(); CoRDeVaultOps.destroyRealKeysAndOpenDecoy:
             destroyAllExceptDecoy(decoyId) (confirmed; orphan .slot sweep)
             clearOpenedCache()
             viewPackage(decoyId, viewer, viewerPub) via normal policy/KeySlot/GCM
           → vaultDuress=true; open=outcome; viewer=ViewerUi.fromOutcome(outcome)
           → reserved plaintext is shown in the in-app viewer (one view consumed;
             subject to the reserved package's own policy); no real keys/plaintext
           → same neutral "Vault unlocked" notice/log
  NONE   → "Incorrect PIN"; stays locked
  corrupt state → isEnabled=true (locked), classify NONE (cannot unlock)
lockVault() → scrub; vaultLocked=true, viewer=null
disableCoRDe(pin) → real PIN required (R1); duress/wrong rejected; on success
                    clear verifier state/decoy flag and unlock normally
```

If destruction cannot be confirmed, no auto-open is attempted and the error is
fail-closed. If auto-open fails after confirmed destruction, real keys stay
destroyed and the error is generic. CoRDe is procedural and not undetectable;
the reserved package is auto-opened now (the older "filters but does not
auto-open" text is historical).

### 3.6 Revocation path

```
Settings → paste signed JSON → RevocationStore.importList:
  parse/verify under pinned issuer → checkUpdate(previous):
    lower epoch → rollback error; same epoch + same hash → no-op;
    same epoch + different list → fork error; higher epoch → accept
  atomic write list.json + cached epoch/hash prefs; failed commit rolls back
current() on every check: re-verify stored list under pinned issuer + cache match;
  corrupt/missing/mismatched state throws (fail closed); no file + no cache = no list
checks: RingStore stored-ring load/import/provisioning; ViewModel peer pin,
  extra pin, requirePinnedPeer, session start (peer and own ring)
offline/opt-in: only verifiers holding the current list enforce; the app cannot
  self-recover; tools/issuer_cli.py recover requires offline issuer key + recovery code
```

### 3.7 Release/build policy (not wire)

- `app/build.gradle.kts`: debug factory mode true with the documented test
  seed; release verifier-only with an empty seed and the separate release
  anchor (default `8fe343fc…4cb09f44`, override via
  `-PletheReleaseIssuerPub=` or `LETHE_RELEASE_ISSUER_PUB=`, guard rejects
  malformed/equal-to-debug-test values). Release sets
  `LETHE_REQUIRE_HARDWARE_BACKED=true` and `LETHE_BIOMETRIC_REQUIRED=true`;
  debug sets both false. Both APKs are debug-signed (POC).
- Release identity: API 33+ only; probe + generated key must be TEE/StrongBox
  Ed25519; any failure leaves no alias and fails closed (API 26–32 included).
- Release signing gates: `LetheViewModel.ensureSigningAuth` calls
  `BiometricGate` before transfer start and `NfcScreen` before WRITE_OWN/
  ATTEST_OWN. The prompt is app-level; no Keystore `CryptoObject`/user-auth
  binding.
- Release assets contain public vector-fixture seeds; release default anchor
  has no live private key; production provisioning needs an operator key pair
  and rebuild.

### 3.8 Viewer, window and cache controls

- `MainActivity` sets `FLAG_SECURE`; `SecureWindowInstrumentationTest`
  asserts it. Screenshots/recording are blocked on that window; a camera is
  not.
- `InAppViewer` is the only consumer of the decrypted cache copy. It resolves
  a path only under `cache/opened/<packageId>/` after canonical checks. There is
  no share/export/WebView/external Intent and no FileProvider.
- Viewer close, system back and leaving the package clear the per-package
  cache; full cache clearing is described in §3.4. CoRDe duress clears the cache
  before auto-opening the reserved package so the reserved plaintext is not
  deleted.
- Cache clearing is not a guarantee against a camera, a modified app, memory
  copies or NAND remnants. The viewer has no full runtime test of every media
  renderer or malformed media.

## 4. Trust boundaries

| Boundary | Trusted? | Notes |
|---|---|---|
| App process + AndroidKeyStore | Trusted at the stated model | Malware/root/memory dump out of scope. Release identity TEE/StrongBox Ed25519 on API 33+; debug may be software/wrapped; wrapping-key level not exposed |
| NFC OOB (ring + TERA) | Trusted as identity pin; data is public | Ring is public; cloning bytes never yields the device key. v3 per-tap signed TERA adds counter monotonicity; pin read is `>=`, session is strict `>` and `>=` pinned; clone/TOFU limits remain |
| TCP / Wi-Fi Direct | **Untrusted** | No TLS. HELLO/READY are hints; authenticity from signed taps/PCCP/pinned rings; confidentiality from v2/v3 AEAD; receipt MAC; extra-round frame is untrusted but the signed extra is verified against pending challenges |
| Factory/issuer | **Not a production trust anchor** | Debug public test key; release separate anchor whose default has no live key; release no factory seed; no HSM/custody/rotation; debug-signed release; public vector-fixture seeds in assets |
| Cooperating receiver runtime | Trusted to enforce policy/erasure/app-layer controls | A modified endpoint skipping policy, KeySlot destruction, one-pin/one-session, biometric, `FLAG_SECURE` or viewer is outside the guarantee |
| Local filesystem/backups | App-private no-backup storage | Ciphertext/envelope persist; slots/revocations in no-backup dirs; decrypted copy under `cache/opened/<id>` only for the viewer, deleted on viewer close/full-cache paths (not on backgrounding while open); no NIST/NAND claim |
| Viewer/window | App-level isolation | No FileProvider/share/export/external Intent; `FLAG_SECURE`; camera/user copies out of scope |
| Revocation | Offline/opt-in | Only verifiers holding the current signed list; un-updated phones accept old rings; no online freshness/transparency |

## 5. Link frame summary

`FrameType`: HELLO(1), READY(2), TAP(3), ENVELOPE(4), FLIGHT_META(5),
FLIGHT_CHUNK(6), ACK(7), ERROR(8), and **EXTRA(9)** for the signed AOTBC extra
round (extra request/response objects). Frame format `type(4) | length(4) |
payload`, max 2 MiB. HELLO/READY and FLIGHT_META are unauthenticated hints;
identity/authorization come from the rings, signed taps, signed PCCP, per-tap
TERA, signed extra and pinned keys.

## 6. Wire summary (v2 + v3 addendum)

**v2 (authoritative in PROTOCOL_V2.md, unchanged).** Domains: `LETHE-TAP-v2`,
`LETHE-RESPONSE-v2`, `LETHE:v2:master`, `LETHE:v2:manifest`,
`LETHE:v2:receipt`, `LETHE:v2:FSKE`, `LETHE:v2:AAD`, `LETHE:v2:policy`,
`LETHE:PCCP:v2`, `LETHE:TERA:v2`. Ring 128 B. Tap JSON `version:2`,
`tag`, `sender_id`, `ring`, `eph_pub`, `nonce`, `challenge`,
`meta{sender,receiver,session,ts,trust_score,aotbc[,tera]}`, `signature`,
`response?`. Keys: X25519 → HKDF master/manifest/receipt; per-chunk HKDF with
`LETHE:v2:FSKE`; nonce `session[0..3]‖BE32(i)‖BE32(0)`. Frame
`0x02‖nonce(12)‖BE32(len)‖AES-256-GCM`; 164-byte AAD. Manifest/receipt HMACs
with v2 domains. PCCP v2 envelope (version 2, optional no `schedule`). TERA
105 B, `LETHE:TERA:v2`.

**v3 additions (authoritative in PROTOCOL_V3.md).** Schedule
`fske_ratchet_v3`; domains `LETHE:v3:FSKE:root`, `LETHE:v3:FSKE:chunk`,
`LETHE:v3:FSKE:next`, `LETHE:v3:manifest`, `LETHE:v3:receipt`,
`LETHE:v3:AAD`, `LETHE-EXTRA-v3`, `LETHE:v3:extra-transcript`,
`LETHE:v3:master`, tag `tap_extra`, revocation `LETHE:REVOKE:v1` /
`LETHE_REVOCATION_LIST_V1`. `master = HKDF(shared, sessionId, "LETHE:v2:master")`
or `"LETHE:v3:master"||extraHash`; `chainRoot = HKDF(master, sessionId,
"LETHE:v3:FSKE:root"||BE32(N))`; `manifestKey = HKDF(chainRoot, sessionId,
"LETHE:v3:manifest")`; `receiptKey = HKDF(master, sessionId,
"LETHE:v3:receipt"||BE32(1))`; `chunkKey_i = HKDF(K_i, sessionId,
"LETHE:v3:FSKE:chunk"||BE32(i)||BE32(N)||BE32(d))`; `K_{i+1}=HKDF(K_i,
sessionId, "LETHE:v3:FSKE:next"||BE32(i+1)||BE32(N))`. v3 frame
`0x03‖nonce(12)‖BE32(len)‖sealed`, 168-byte AAD with trailing direction 0,
v3 manifest/receipt domains. Envelope version 2 with optional signed
`schedule`. Tap `meta.tera={counter, ring_hash16, record}`. Extra
`TapExtraV3` transport (version 3, tag `tap_extra`, sender_id, ring,
extra_nonce 16, extra_challenge 32, tap1_hash/tap2_hash 32, meta 7 fields,
signature) and unsigned `ExtraChallengeV3` `{kind:"extra_request", for,
session, challenge, tap1_hash, tap2_hash, round 1..2}` on frame 9. Revocation
list `{version:1,type,issuer_pub,epoch,issued_at,entries,signature}`;
signed `"LETHE:REVOKE:v1"||0x00||canonical(unsigned JSON)`.

## 7. Evidence map

- JVM 164/164 (17 suites), instrumentation 68/68 (14 classes) on API 34
  emulator; Python v2 33/33, v3 10/10; revocation 130/130; lint 0/14.
- v2 vectors `4e109aa6…c053ea`; v3 vectors `97436a83…f44e06`.
- Runtime/tests named in `PROTOCOL_V3.md` §7 and `SECURITY_V2.md` §0/§11:
  `V3ProtocolTest`, `V3ExtraTeraTest`, `RealSessionV3ExtraTeraTest`,
  `TeraTapBindingTest`, `RevocationV3Test`, `V3SelfTestTest`,
  `CeremonyGrantTest`, `RealSessionHardeningTest`, `ReplayHardeningTest`,
  `OneCeremonyPerTransferInstrumentationTest`, `SecureWindowInstrumentationTest`,
  `VaultInAppOnlyTest`, `VaultCoRDeIntegrationTest`, `VaultV3IntegrationTest`,
  revocation/replay store tests, hardware-policy tests.
- **Not covered:** physical NFC/NTAG215/TERA/AOTBC/Wi-Fi Direct/StrongBox/TEE/
  BiometricPrompt; real release-device run; full Compose viewer media/malformed
  file tests; Tamarin/formal proof; two-phone hardware measurements; user
  study. See `HARDWARE_TEST_GUIDE.md` and `EVALUATION_PLAN_V2.md`.

*End of ARCHITECTURE_V2.md. v2 wire/vectors remain authoritative for v2; v3 is
specified in PROTOCOL_V3.md. No formal proof, no hardware validation.*
