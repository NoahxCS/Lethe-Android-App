> **v3 addendum (2027-01-02).** The current product flow is **v2/v3**. v3 adds
> `fske_ratchet_v3` (one-way per-chunk ratchet; `chainRoot` retained for
> multi-view), AOTBC hard gates + a signed weak-tap extra round bound into
> `LETHE:v3:master || extraHash`, per-tap signed TERA binding in `meta.tera`,
> a signed issuer revocation list (offline/opt-in), the release issuer-anchor
> split and release TEE/StrongBox + app-level biometric policy, and the
> app-layer one-pin/one-session/in-app-viewer/`FLAG_SECURE` controls. The
> normative v3 wire/schedule text is [PROTOCOL_V3.md](PROTOCOL_V3.md); v2
> wire/vectors remain authoritative for v2. Current evidence: **164/164 JVM
> (17 suites), 68/68 instrumentation (14 classes) on API 34 emulator, lint 0
> errors/14 warnings, Python v2 33/33, v3 10/10, revocation 130/130**.
> **No property below is formally verified and no hardware validation exists.**
> The 2027-01-01 audit findings retained in the body are historical where
> labelled; the residual limits in §6 are current.

# LETHE v2 — Threat Model and Security Property Definitions

Status: design/analysis document for the **implemented, fully wired v2 Android
product flow** (app 2.0.0). **No property below is formally verified. No
game-based security definitions, reductions, or proofs are formally defined
in this document or elsewhere in the project.** The properties are informal
symbolic/procedural obligations only. The symbolic model that attempts to
discharge some obligations exists only as a **DRAFT — NOT MACHINE-CHECKED** in
`verification/tamarin/lethe_v2.spthy` (see `TAMARIN_PLAN_V2.md` and
`verification/tamarin/README.md`); it has not been parsed/run/proved and no
lemma has been proved (no `output.txt`). The computational reading is the
standard one for Ed25519, X25519, HKDF-SHA256, HMAC-SHA256 and AES-256-GCM.
Code references are to
`app/src/main/java/com/projectlethe/app/core/v2/`, `data/`, `link/RealSessionV2.kt`,
`ui/`, and `tools/reference_v2.py`.

**Current corrections (v3 addendum, 2027-01-02).** AOTBC remains a
sender-reported heuristic with uncalibrated weights; v3 adds hard range gates
and a signed fresh-challenge extra round, but the sender still chooses the
inputs and the receiver only recomputes consistency (not relay/distance
bounding). TERA is device-self-signed and TOFU at first contact; the pin read
still accepts equal counters, while v3 session taps require a strictly greater
counter than last seen and at least the pinned baseline — this narrows stale
reuse but is **not clone prevention**. CoRDe is procedural, not undetectable;
it now auto-opens the reserved package into the in-app viewer after confirmed
destruction. Debug uses a public test issuer; release pins a **separate** anchor
whose default has no live private key (not a production trust chain). "Time
lock" is an app-enforced view predicate. Erasure is key destruction in a
cooperating runtime; the decrypted copy is now in-app-only and its per-package
cache is deleted when the viewer closes, but it is not cleared on backgrounding
while the viewer is open and is not NAND sanitisation. The historical
2027-01-01 audit statements (pre-fix FileProvider/external viewer, cache
persisting until manual clear, no FLAG_SECURE, no ratchet, CoRDe not
auto-opening) are superseded; see §7 and [SECURITY_V2.md](SECURITY_V2.md).

Evidentiary status used here:

- **Implemented/Checked** — code exists and is exercised by **164/164 JVM
  tests (17 suites)** and **68/68 instrumentation tests (14 classes)** on an
  API 34 emulator, Python **v2 33/33** and **v3 10/10**, and the archived
  offline revocation/recovery CLI **130/130**. Vectors: v2 816,305 B SHA-256
  `4e109aa6…c053ea`; v3 839,547 B SHA-256 `97436a83…f44e06`. Lint 0 errors/14
  warnings. Physical NFC/TERA/AOTBC/Wi-Fi Direct/StrongBox/TEE/BiometricPrompt
  behaviour is **not yet hardware-validated**.
- **Specified** — normative text/requirement not separately implemented or
  hardware-exercised.
- **Statically/empirically evaluated** — source review, lint, artifact/DEX
  inspection, benchmarks.
- **Formally verified** — **none**.

## 1. Participants and long-term state

- **Issuer (factory, offline).** Holds Ed25519 signing key `isk`. Verifiers
  pin `ipk` only. `issuer_cli.py` models `init`/`provision`/`revoke`/
  `verify-revocations`/`recover`; `PocIssuer` / `IssuerV2` source the pinned
  public key and factory seed from `BuildConfig`. Debug builds are
  factory-enabled with the documented non-production test seed
  (`5e1f…cdef`, pub `95543b1e…e8dd416`). Release builds are verifier-only
  (`LETHE_FACTORY_MODE=false`, empty seed), contain no factory seed in the
  APK, and pin a **separate** anchor (`8fe343fc…4cb09f44` by default; override
  by Gradle property/env with a build guard rejecting the debug/test key).
  **Current caveat:** debug's `ipk` is public test material, so anyone can
  mint rings the debug app accepts; release's separated anchor is real but its
  default has no live private key, so release provisioning requires an operator
  key pair and rebuild. Release assets contain separate public v1/v2/v3
  vector-fixture seeds (v2 seed `8df43a26…60e2`, pub `98e5a656…c8642`; plus v1
  and v3 fixture seeds), all unpinned. Release is debug-signed; no HSM/offline
  custody/production rotation is implemented. The issuer seal is not a
  production trust anchor.
- **Device A (sender) / B (receiver).** Each has an Ed25519 identity keypair
  `(sk_A, pk_A)`, `(sk_B, pk_B)` and a 128-byte ring
  `ring_A = owner_A ‖ pk_A ‖ H(recovery_A)[:16] ‖ Sig_isk(owner_A ‖ pk_A ‖
  H(recovery_A)[:16])`. Private keys are assumed uncompromised; rings are
  public.
- **Tag (NTAG215).** Stores the ring record (`application/vnd.lethe.ring`) and
  the TERA record (`application/vnd.lethe.tera`, 105 B:
  `0x02 ‖ owner(16) ‖ SHA256(ring)[:16] ‖ counter(8 BE) ‖ Sig_sk(domain ‖
  payload)`). The tag is copyable; a clone has bytes but not `sk`. Two-record
  NDEF read/write is wired in `NfcRing.kt`; physical NTAG215 behaviour is
  pending. In v3 every product tap also carries the signed 105-B proof in
  `meta.tera` (counter/hash/record), inside the tap signature.
- **App-private state.** Timestamped replay nonce memory (60 s window,
  capacity 4096, fail-closed; extra-round nonces in a second cache) persisted
  through `ReplayStore`; TERA own/last-seen counters per `ring_hash16`
  (`TeraStore`, plain SharedPreferences); CoRDe PIN vault (`PinVaultState`,
  `CoRDeStore`), single designated decoy id; wrapped KeySlots and per-package
  Keystore wrapping keys (`SealedKeySlotStore`); v3 `chainRoot` inside the
  wrapped KeySlot (v2 slots carry the master); signed revocation list +
  cached epoch/hash (`RevocationStore`, no-backup prefs); the single-use
  `CeremonyGrant` and link/`SingleUseChannels` claims (in-memory); in-app
  viewer state and the `cache/opened/<packageId>/` decrypted copy; pending
  receiver keys/staged ciphertext.

## 2. Attacker model

### 2.1 Symbolic (Tamarin) attacker

Dolev–Yao with the standard network: the attacker controls all TCP/Wi-Fi
Direct messages, can read, drop, delay, reorder, duplicate, splice and forge
terms built from public values and its own fresh names; can read public tag
contents and copy them; can register/own one or more honest-or-corrupt device
identities and rings it validly obtained (malicious participant); cannot
forge signatures or decrypt AEAD/HMAC without the key; cannot invert hash/KDF.
Corruption rules give the attacker `sk_A`/`sk_B` (device compromise) and/or
the app-private state (vault/counter/replay) for explicitly bounded lemmas.
The CoRDe branch adds a coercion event where the attacker learns the PIN
entered by the user but not the device's secret state. The draft model
implements a subset of these rules (see `verification/tamarin/README.md`) and
has not been run.

### 2.2 Computational notes

- EUF-CMA for Ed25519 on the domain-separated preimages; CDH/DDH-style
  assumption for X25519 (plus low-order/zero-point rejection as implemented
  in `Crypto.x25519Shared` and `reference_v2.x25519_shared`); HKDF-SHA256 as a
  PRF/dual-PRF with the session id as public salt; HMAC-SHA256 EUF; AES-256-GCM
  INT-CTXT and IND-CPA with per-chunk unique keys and nonces; SHA-256
  collision/preimage resistance for digests and filename/ring hashes.
- Deterministic nonces (`chunkNonce`) and deterministic per-chunk keys are
  safe only under the per-chunk key-uniqueness argument (see
  `SECURITY_V2.md` §8). **v2 schedule:** no ratchet; `masterKey` is persisted
  wrapped in the KeySlot until erasure, and compromise of `masterKey` (or the
  KeySlot + wrapping key) derives all chunk keys — not forward-secret.
  **v3 schedule:** `chainRoot` and a one-way `K_i → K_{i+1}` ratchet replace
  the per-chunk derivation from a retained master; the transient master is
  wiped, and AOTBC extras are bound as `LETHE:v3:master || extraHash`.
  However, `chainRoot` is persisted in the KeySlot for multi-view packages;
  compromise before the final view still exposes all chunks of that package
  (and allows its manifest-MAC forgery). Live-state compromise after chunk `i`
  does not reveal chunks `0..i`. This is **not unrestricted forward secrecy**.
  X25519 gives ordinary ephemeral session-key secrecy against long-term
  identity-key compromise; release identity keys are TEE/StrongBox Ed25519
  (API 33+) while the biometric gate is app-layer.
- Canonical JSON (`CanonicalJsonV2` in `V2.kt`, `python_json` in
  `reference_v2.py`) must be injective on the signed structures; the
  cross-language vectors are the evidence, not a proof.
- PBKDF2-HMAC-SHA256 for CoRDe PIN verifiers gives offline guessing cost
  120 000 iterations × salt16 per guess; not a memory-hard KDF.

### 2.3 Out-of-scope attacker capabilities

Device compromise before/during the protocol; malware inside the app process;
rooted/custom runtime; memory dumps; a malicious/modified receiver app that
skips `PccpV2.enforcePolicy`, the app-level ceremony rules, the biometric
prompt, `FLAG_SECURE` or the in-app viewer, or copies plaintext after a
permitted view; physical relay/distance bounding; measured AOTBC authenticity
(sender self-reports `tap_ms`, `motion_var`, `retries`, `attestation`);
side channels; flash/NAND forensics and backups; a photograph of the screen;
quantum adversaries; DoS/liveness and clock skew; production issuer custody;
RF/NFC hardware assurance; coercion that forces the real PIN or inspects app
internals; a verifier that never imports the current revocation list.

## 3. Security property definitions

Notation: `⟨x⟩` is a term, `→` an event order, `·` concatenation. Events are
those of the planned/drafted Tamarin model (`TAMARIN_PLAN_V2.md` §3–4). "Honest
run" means both parties execute the code paths named.

### P1 — Mutual authentication and agreement (injective)

**Definition (symbolic).** For every completed responder run `B` with peer
identity `pk_A` and transcript `T = (ring_A, ring_B, eph_A, eph_B, nonce_A,
nonce_B, challenge, session, ts_A, ts_B, meta_A, meta_B)`, there exists a
unique initiator run `A` with the same `T`, and vice versa; no two distinct
runs share the same `(challenge, session, eph_A, eph_B)` from the same
initiator.

**Mechanisms.** Signed `canonV2` taps (`TapV2.kt`); Tap2 challenge response
over `SHA256(canonV2(tap1))`, challenge, receiver id, receiver ring, session
(`TapCodecV2.canonicalResponse`); `completeHandshake` checks session,
challenge, labels and `verifyResponse`; audit order in `HandshakeV2.audit`;
`RealSessionV2` pins the peer ring key from NFC and enforces it on taps and
envelope in both directions. In the v3 product path every tap also carries the
signed per-tap TERA proof in `meta.tera` and, when a valid AOTBC score is
below 0.70, the flow requires a signed fresh-challenge extra round before
keys (§P9–P10); a v3 device constructed with `requireTera=true` rejects a
missing TERA proof.

**Obligations.**
- `Executable` for Tap1/Tap2 and completed handshake.
- `InjectiveAgreement_A` / `InjectiveAgreement_B` over the transcript
  components listed above (including the full Tap1 hash in the response).
- Freshness is a separate lemma (P5) because timestamp/nonce checks are
  stateful and bounded (60 s, timestamped cache with 4096 fail-closed).

**Caveat.** Labels are self-asserted strings; the identity that matters is
`ring.device_pub`. Peer-ring pinning against the NFC-read ring is a link/app
check (`PROTOCOL_V2.md` §8, `RealSessionV2`, `LetheViewModel.requirePinnedPeer`),
not part of `LetheDeviceV2`, so the model states it as an assumption/setup
rule.

### P2 — Key secrecy

**Definition.** For an honest completed session between `A` and `B` with
session id `sid`, the attacker never learns `shared`, `masterKey`,
`manifestKey`, `receiptKey`, or any `chunkKey_i` in the symbolic model, unless
it corrupts `sk_A`/`sk_B` or the ephemeral private key of that session.

**Mechanisms.** Ephemeral X25519 (`bootstrapTap`, `receiveTap`,
`KeysV2.newEphemeral`); zero peer/shared rejection; HKDF-SHA256 with distinct
domain info (`MASTER`, `MANIFEST`, `RECEIPT`, `FSKE`); chunk key includes
`BE32(i)` and `BE32(totalChunks)`; shared wiped after derive; ephemeral
private wiped in `finally`; no key bytes in taps/envelope
(`TapMessageV2.toTransportMap`, `EnvelopeV2.unsignedMap`); vault create/ingest
enforce the manifest-key schedule from `masterKey`/`sessionId`. In the v3
schedule the transient master is derived from the shared secret (plus the
extra transcript hash when an extra round ran), then `chainRoot`, manifest
and receipt keys follow PROTOCOL_V3 §1; the slot retains `chainRoot` (not the
v3 master). Release identity keys are TEE/StrongBox Ed25519 on API 33+.

**Obligations.** `Secrecy_masterKey`, `Secrecy_manifestKey`,
`Secrecy_receiptKey`, `Secrecy_chunkKey(i,total)`; key independence:
`masterKey ≠ manifestKey ≠ receiptKey` and `chunkKey(i) ≠ chunkKey(j)` for
`i ≠ j` or different `total`, under the PRF assumption / distinct info
strings in the symbolic model.

**Caveat.** Best-effort memory wiping is outside the symbolic model;
compromise-after-use (erasure) is modelled separately in P6. A v3
`chainRoot` compromise before the final view breaks this property for all
chunks of that package (P9).

### P3 — AEAD and stream integrity

**Definition.** If a receiver accepts ciphertext `C` for session `sid`,
filename `fn`, sender `pk_A`, receiver `pk_B`, policy digest `pd` and chunk
count `n`, then `C` is exactly the frame sequence produced by `sealBytes`/
`sealFile` by a holder of the session keys for those parameters; no
modification, reordering, duplication, truncation, extension or cross-context
transplant of frames is accepted.

**Mechanisms.** Per-chunk AES-256-GCM with `chunkKey_i`; AAD =
`"LETHE:v2:AAD" ‖ sid ‖ pk_A ‖ pk_B ‖ pd ‖ SHA256(fn) ‖ BE32(i) ‖ BE32(n)`
(`TransferV2.chunkAad`); nonce check `chunkNonce(sid, i)`; frame version
`0x02`; length bounds 16..65 552 and exact non-final 65 536 / final 1..65 536;
exact frame count, trailing bytes rejected (`parseFlightStream`); manifest
MAC over digest/size/count (`manifestMac`); envelope integrity hash and
manifest MAC checked before release (`checkCiphertextExpectations`,
`checkEnvelopeForCiphertext`); `verifyStaged` discard-sink pass (streams the
staged file through `FileInputStream`, no whole-file read); atomic
`openFile`. `RealSessionV2.runReceiver` verifies every GCM tag before sending
the receipt ACK; `attack14`–`attack19` and `tamperedFlightChunkRejectedBeforeAckAndStagedDeleted`
cover the negative cases. The v3 schedule changes the AAD to a **168-byte**
form with `LETHE:v3:AAD` and an extra trailing direction word, the frame
version to `0x03`, and the manifest/receipt domains to `LETHE:v3:manifest` /
`LETHE:v3:receipt`; `TransferV3.verifyStaged` runs the same discard-sink
pre-accept pass, and the envelope's signed `schedule` must match the package
metadata and the actual frame version. v3 chunk keys come from the one-way
`chainRoot` ratchet and are checked against the envelope's chunk count.

**Obligations.** `AEAD_Integrity`: accepted plaintext was sealed in the same
`(sid, pk_A, pk_B, pd, fn, i, n)` context. `NoFrameReplayOrReorder`.
`Manifest_Binding`: accepted flight matches the signed envelope's
`manifest_mac`, `ciphertext_size`, `chunk_count`, `integrity_hash`.
`NoCrossSessionFlight`: ciphertext from another session or policy set is
rejected. Note that `pd` is a hash; the model treats `policyDigest(policySet)`
as an injective function and models the recomputation obligation (P4).

### P4 — Policy authorization

**Definition (informal obligation; not a formally defined game).** If a
receiver opens a package and returns plaintext to a viewer with label `v` and
device key `pk_v`, then the sender signed an envelope containing a policy set
in which `selectPolicy` selects a policy `π` such that `π.max_views ≥ 1`,
`now ≥ π.not_before` (if set), `now ≤ π.expires_at` (if set),
`π.destruction = cryptographic_erasure`, and `π.recipient_pub = pk_v` or
(`π.recipient_pub = "*"` and `π.recipient = v` or `"*"`); and the ciphertext
was sealed under the session bound to that envelope. `"*"` with a concrete
label is **label-only** (labels are user-renamable and unauthenticated);
`not_before`/`expires_at` are app-enforced wall-clock predicates (not
cryptographic time-lock; the receiver holds the wrapped `masterKey` in its
KeySlot before `not_before`); the two-phone primary policy is bound to the
pinned peer key, while additional recipient policies are selected only in
core/vault tests.

**Mechanisms.** PCCP signature over canonical unsigned map with domain
`LETHE:PCCP:v2` (`EnvelopeV2.canonSigned`); `PccpV2.enforcePolicy` recomputes
`policyDigest(env.policy, env.policies)` and compares it with
`env.policyDigest` in every overload, then order signature → digest →
session → selection → max_views → not_before → expires_at → destruction;
multi-policy first-match `selectPolicy`; envelope `session_id` checked
against `keys.sessionId`; `policyDigest` in AAD; view counter and KeySlot are
app/vault state (`VaultStoreV2`). Time-lock (`not_before` in the future) is
accepted and staged at receipt (passing an effective receipt timestamp that
satisfies `not_before` while still rejecting expired/invalid policies); view
enforcement denies "policy not yet valid (time-locked)" without consuming or
destroying the slot. Expired signed policy destroys the slot; time-lock and
recipient-binding denials do not. `attack32` asserts policy-digest mismatch
rejection in all `enforcePolicy` overloads. The v3 key-schedule tag is an
optional signed envelope field: absent means the v2 schedule, present must be
`fske_ratchet_v3`; any other value fails closed, and the package/vault view
must find the same schedule in `meta.schedule`. The schedule is therefore
covered by the policy envelope signature and by the vault's cross-checks.

**Obligations.** `PolicyAuthorization`: a successful open event implies a
signed matching policy predicate held at open time. `Policy_Tamper`: any edit
to policy fields, `policies`, `policy_digest`, `session_id`, sizes, MAC or
digest invalidates the signature or the binding checks. `Session_Policy_Bind`:
frame AAD `pd` equals the digest of the enforced policy set.

**Caveats.** (a) `now` is caller-supplied; time predicates are modelled as a
trusted clock event. (b) View-count enforcement (`max_views`) is stateful
KeySlot logic in the app; the symbolic model can model a counter slot and a
destroy transition, but Android Keystore semantics are abstracted. (c)
`sender_pub` is verified against the signature in core and against the pinned
NFC peer ring in `RealSessionV2` and `VaultStoreV2.viewPackage`; the draft
model treats pinning as a setup assumption. (d) Additional recipient policies
are created, signed and selected in core/vault tests; the two-phone UI binds
the primary policy to the pinned peer ring key, so the receiver selects the
primary in that flow.

### P5 — Replay and freshness resistance

**Definition.** A tap message accepted by an honest device is either fresh
(within `TP_WINDOW = 60` of the verifier clock) and its nonce was not
previously accepted by that device, or the verifier is outside the model
(clock compromise). Old taps, old Tap2 answers, old envelopes and old frames
cannot be accepted as new sessions.

**Mechanisms.** `|now − ts| ≤ 60` (`HandshakeV2.audit`); a timestamped
`nonceHex @ firstSeenSeconds` map (both roles share it in the current tree),
pruned only by age, capacity `REPLAY_CAPACITY = 4096`; remember only after
every gate; a full cache of fresh nonces fails closed instead of evicting a
live nonce; a legacy plain-nonce snapshot is accepted with implicit `now`.
`meta.session`/challenge binding in `completeHandshake`; frame index/nonce
binding; envelope `session_id` and manifest MAC. `LetheDeviceV2` accepts a
snapshot and exposes `replayMemory`; `RealSessionV2` wires persistence through
`ReplayStore`. The extra round has a second 60 s / 4096 cache for
`extra_nonce`, and `meta.tera` counters are separately monotonic (P7).

**Obligations.** `Replay_Reject` (nonce seen ⇒ reject), `Freshness`
(accepted ⇒ `|now − ts| ≤ 60`), `NoCrossSessionReplay` (session id from a
previous run cannot be reused with a new challenge/eph), `BoundedMemory`
(the cache is age-pruned at 60 s and fails closed at 4096 fresh nonces; an
attacker holding >4096 fresh nonces within the window causes denial rather
than eviction — a disclosed availability/capacity limit, not a replay
acceptance). Note: timestamps are not monotonic and a future-skewed `ts`
up to +60 s is accepted; this is a design choice. A failed replay-store
commit is a disclosed persistence limit. The 128-entry FIFO described in the
historical audit is superseded.

### P6 — Erasure state / no key after destroy

**Definition.** After a package's final permitted view completes its
destruction step (wrapping key deleted, slot zeroed/unlinked, in-memory key
wiped), no sequence of protocol messages to the cooperating runtime yields
the package key or plaintext again; the ciphertext remains but is
unreadable.

**Mechanisms.** `VaultStoreV2.viewPackage` (enforce signed policy → verify
digest/session/manifest/peer before destructive cleanup → consume view before
releasing key → verify/decrypt with same AAD+FSKE → atomic plaintext write →
eager `destroyIfConsumed` on final view), `SealedKeySlotStore` (delete
Keystore wrapping key, confirm alias absence, zero/unlink slot), wipe memory;
`TransferV2.openFile` temp/atomic cleanup prevents partial plaintext
acceptance on failure. Emulator tests cover one-view/two-view erasure,
expiry destruction, tampered ciphertext fail-closed, deletion and CoRDe
destruction/decoy.

**Obligations.** `Erasure_NoKeyAfterDestroy`: once `Destroy(slot)` occurs, no
`KeySlotOpen(slot)` event and no `Plaintext(slot)` event follows without a
corruption event. `Erasure_ViewBound`: at most `max_views` opens per package.
`NoPartialPlaintext`: failed verification leaves no accepted plaintext
(`openFile` deletes temp; model as observable output only on success).

**Caveat.** This is a *cooperating runtime* property about the **key**, not
plaintext erasure. In the current tree the decrypted copy is app-private and
in-app-only: there is no FileProvider/external viewer, and the per-package
`cache/opened/<packageId>/` copy is deleted when the viewer closes/leaves
(and full cache is cleared at app start, lock/duress, delete, vault clear,
Settings and CoRDe setup/disable). It is **not** cleared on backgrounding
while the viewer is open, and it does not cover a receiver that keeps a copy,
a camera photograph, JVM/GC copies, crash dumps, or NAND remnants.
`FLAG_SECURE` is set and regression-tested, which blocks screenshots/recording
but not a camera. "Zero/unlink" is a 64-byte prefix overwrite plus unlink, not
physical sanitisation; no NIST SP 800-88 claim. v3 `chainRoot` lives in the
KeySlot until final erase; a pre-final-view compromise of the slot exposes all
chunks (P9). KeySlot objects loaded on non-final views may retain copies until
GC; wiping is best-effort.

### P7 — TERA monotonicity

**Definition.** For an honest device `A` and its tag, the device-signed TERA
counter strictly increases across owner self-attestations; a peer that has
seen counter `c` for `ring_A` rejects any later tag presentation with counter
`< c`. **Caveats:** TERA is device-self-signed, not issuer-signed; first
contact is TOFU (accepts any counter, including 0 or a stale copy); equal
counters are accepted (strict `<`), so a copied tag at the current counter
passes; a simultaneous clone at the current counter is undetectable; counters
are stored in plain SharedPreferences and identity reset clears them (unless
code remediation narrows this); tags are rewritable ordinary NDEF. In the
hardware UI a tag with missing/invalid TERA is rejected at the NFC read
(the read throws/aborts); it does not construct an `attestation=false` path.
The v3 product flow additionally binds a signed `meta.tera` proof
`{counter, ring_hash16, record}` into every tap (inside the tap signature);
the carrying ring must verify the 105-B record and match counter/hash, a
missing/mismatch/replay fails closed, a session tap must have
`counter > lastSeen` and `counter >= pinned`, and the accepted counter is
committed only after all audit/extra gates pass. The **pin read** still uses
the original `>=` check, so equal counters at pin read are accepted. The
product also requires an own-ring attestation after pinning before a session
starts (app-layer), so the next session tap is above the peer's recorded
baseline. The hardware UI still requires a valid TERA read; the v2 baseline's
"core trusts the boolean and does not consult TERA" is historical.

**Mechanisms.** `TeraV2.createRecord`, `parseAndVerify` (version, owner,
`ringHash16`, Ed25519 over `"LETHE:TERA:v2" ‖ 0x00 ‖ payload`),
`increment` (overflow check), `checkSelfAttest` (`counter == localCounter`),
`checkPeerPin` (`counter ≥ lastSeenCounter`),
`checkSelfAttestForUpdate` (equal → increment; local+1 repair; otherwise
fail); local counter keyed by `ring_hash16` in `TeraStore`; `NfcRing`
two-record NDEF read/write and `NfcScreen` modes
`READ_PEER`/`READ_VERIFY`/`WRITE_OWN`/`ATTEST_OWN`; `AotbcInput` formula caps
`s_att=0` ⇒ max score `0.20+0.20+0.20+0 = 0.6` (but the hard gate now rejects
`attestation=false` before scoring). `TapTeraProof` and `meta.tera` implement
the per-tap binding (`HandshakeV2.audit`, `commitTera`); vectors and
`TeraTapBindingTest`/`RealSessionV3ExtraTeraTest` cover it. Physical NTAG215
behaviour is pending.

**Obligations.** `TERA_StrictIncrease` (honest self-attest increments),
`TERA_NoRollback` (peer pin rejects lower counter), `TERA_Binding` (record
verifies only for the ring whose hash/owner it carries),
`TERA_Missing_Rejects_Read` (UI read fails on missing/invalid TERA; not a
core AOTBC cap obligation). **Not claimed:** clone prevention within the
window before the next increment; equal-counter clone rejection; first-contact
authenticity; issuer attestation of the counter; rollback of both tag and
app-private counter store (device compromise); hardware tag behaviour. The
v3 per-tap rule **is** claimed as a signed, enforced tap-level monotonicity
check (strict `>` at session taps, `>=` pinned), not as clone prevention.

### P8 — CoRDe duress indistinguishability

**Definition (informal, procedural; no game is formally defined).** Under
the coercion model where the attacker observes the UI outcome and the PIN
entered, but not the device's internal state, a DURESS PIN is intended to
produce a view indistinguishable from a normal unlock of the decoy vault:
real KeySlots are destroyed, the UI is filtered to only the designated decoy
(in the current tree the reserved package is then auto-opened into the
in-app viewer after confirmed destruction, consuming a view), no real key or
real plaintext is revealed.
A REAL PIN opens the real vault. A wrong PIN yields NONE. `CoRDe.createState`
rejects equal/empty PINs (no minimum length at audit unless code remediation
landed — see STATUS) and requires a non-blank decoy id; `classify` evaluates
both PBKDF2 verifiers unconditionally and prefers DURESS over REAL.

**Obligations (symbolic).** `CoRDe_Classify_Sound` (PIN class matches the
verifier), `CoRDe_Duress_Destroys_Real` (DURESS ⇒ real slots destroyed before
any real plaintext event), `CoRDe_Duress_NoRealKey` (DURESS ⇒ no real key
released), `CoRDe_Real_Opens` (REAL ⇒ normal open), and a weak
`CoRDe_Observational_Equivalence` for the decoy path (same observable events
as a normal decoy open). PBKDF2 is abstracted as a one-way function; guessing
resistance is computational, not symbolic.

**Implementation status.** `CoRDeStore` persists verifiers and fails closed
on corrupt state (`isEnabled` true/locked, `classify` NONE); `VaultStoreV2`
enforces a single designated decoy (`markDecoy`) and `destroyAllExceptDecoy`
destroys every other KeySlot including orphan slots, confirming each;
`validateDecoyPackage` checks a reserved package at setup without consuming a
view; on DURESS `CoRDeVaultOps.destroyRealKeysAndOpenDecoy` clears the opened
cache and views the reserved package through the normal policy/KeySlot/GCM
path, and the ViewModel installs that outcome as an in-app `ViewerUi`;
`LetheViewModel` scrubs cache/pending keys/staged ciphertext on lock/duress
and logs neutral notices; `VaultScreen`/`SettingsScreen` hide decoy/duress
markers and package lists while locked/enabled. Post-review R1:
`LetheViewModel.disableCoRDe` requires re-entering the real PIN to disable
CoRDe/vault lock from Settings; a duress or wrong PIN is rejected without
disabling the lock or unlocking the vault. Emulator tests cover corrupt state
fail-closed, single-decoy invariant, failed-duress retry, decoy survival,
reserved-package validation, confirmed destruction + auto-open into the viewer,
and per-package cache deletion. This is **Implemented/Checked** at emulator/
logic level (68/68 current instrumentation); a physical-phone coercion/usability
study has not been done.

**Caveat (audit).** Indistinguishability is not cryptographic zero-knowledge
and is **not achieved strictly**: it is a procedural/UI property. A coerced
user who enters the real PIN yields the real vault; a coercer inspecting
storage sees destroyed KeySlots; static app copy and the claim ledger mention
CoRDe/duress/decoy; the audit log records cleanup/setup metadata reachable via
Dev; Home leaked package metadata while locked and Dev/Transfer were not
gated at audit; the disable-lock error distinguishes duress; decoy exemption
relies on unsigned `meta.id` (local tamper outside model); duress deletion is
non-atomic; no coercion usability study. The current tree hides package
metadata while locked on Home/Vault/top bar, blocks Developer while locked,
uses neutral copy/logs, and a reserved-package validation step; but CoRDe
remains procedural and the feature's existence is visible in Settings/static
copy and to anyone inspecting app-private storage. Auto-open consumes a view
and is subject to the reserved package's own policy. Code-fix/test status is
in STATUS/TESTING.

### P9 — v3 key evolution and the `chainRoot` limit

**Definition.** For an honest v3 session, after chunk `i` has been processed,
compromise of the live chain state/keys does not reveal chunks `0..i`; the
transient master is not retained; each view re-derives the chain from the
persisted `chainRoot`. The slot key is `chainRoot`, not the master.

**Mechanisms.** `KeysV3.chainRoot/manifestKey/receiptKey/chunkKey/
nextChainState`; `FskeRatchetV3` wipes the chunk key and the old state on
every step and wipes `K_N` at the end; `TransferV3` checks the manifest-key
binding, chunk count and every frame under the v3 AAD; the vault stores
`chainRoot` in the wrapped KeySlot and re-derives the ratchet for each view.
`chainRoot` is bound to `totalChunks`; `finalize()` on failure prevents a
partial chain from continuing.

**Obligations.** `V3_ChunkForwardSecrecy` (live state after chunk `i` does not
yield earlier chunk keys), `V3_KeyDomainSeparation`, `V3_NoCrossScheduleOpen`,
`V3_ManifestBindingToChainRoot`. **Not claimed:** secrecy of chunks from a
compromise of the stored `chainRoot` before the final view; post-compromise
security; hardware protection; a formal proof.

### P10 — signed AOTBC extra round

**Definition.** If a v3 tap's valid-gate score is below 0.70, no session keys
exist until the weak tap's owner signs a fresh-challenge extra message with a
fresh nonce and the verifier checks it; the accepted extra transcript is
bound into the master key. Hard-gate failures fail closed immediately; at
most two rounds per weak tap.

**Mechanisms.** `AotbcInput.requireAdmissionGates`; `TapExtraV3`/
`TapCodecV3Extra`; `ExtraChallengeV3` (fresh 32-byte challenge, 16-byte
nonce in the signed response, both tap hashes, 1..2 rounds); `HandshakeV2.
receiveExtra/createExtra/completeExtraHandshake`; `RealSessionV2` drives the
frames in both directions and supplies fresh measurements; keys are derived
only from `completeExtraHandshake`, whose transcript hash is concatenated
after `LETHE:v3:master`. Stripping/reordering/changing an extra changes the
derived keys and breaks manifest/GCM verification.

**Obligations.** `Extra_Fresh_Challenge`, `Extra_Owner_Signature`,
`Extra_Transcript_Binding`, `Extra_HardGates`, `Extra_MaxRounds_FailClosed`,
`Extra_NoKeysBeforeVerified`. **Not claimed:** relay/distance bounding,
authenticity of the physical measurement, or that a key-owning peer cannot
fabricate passing inputs. The extra round is liveness/freshness/transcript
binding, not a relay/clone proof.

### P11 — signed issuer revocation

**Definition.** A verifier that holds a valid signed revocation list under its
pinned issuer rejects a ring whose device key is listed; it accepts an update
only if the epoch is strictly newer (or the list is identical), and rejects
rollback, same-epoch forks, wrong-issuer and corrupt stored state.

**Mechanisms.** `Revocation.kt` (`RevocationV3.parse/build/merge/append/
checkUpdate`, strict JSON parser, `RevocationList.verify`); `RevocationStore`
atomic file + cached epoch/hash re-verification; checks in `RingStore`
load/import/provisioning and in the ViewModel at peer pin/session start;
`issuer_cli.py revoke|verify-revocations|show-revocations|recover`.

**Obligations.** `Rev_IssuerPinned`, `Rev_StrictParse`, `Rev_NoRollback`,
`Rev_NoFork`, `Rev_CorruptState_FailClosed`, `Rev_RevokedRing_Rejected_WhenHeld`.
**Not claimed:** global/online revocation; rejection by a verifier that never
imported the list; self-recovery by the app; issuer-key compromise resistance.

### P12 — app-layer one-pin, single-session and viewer controls

**Definition.** In the cooperating app, one physical peer-ring pin authorizes
at most one session attempt; one connection/session cannot carry a second
transfer; a valid session additionally requires an own-ring attestation after
the pin; a successful view is shown only in the in-app viewer; closing the
viewer removes its per-package cache; `FLAG_SECURE` is set on the window.

**Mechanisms.** `CeremonyGrant` + `LetheViewModel.consumePinnedPeerForSession/
withCeremonyConsumed`, `RealSessionV2.used`, `SingleUseChannels`,
`SessionIdentityV2.resolveTeraProof` (own proof), `InAppViewer`/
`resolveOpenedFile`, `VaultStoreV2.clearOpenedPackage`/`clearOpenedCache`,
`MainActivity` `FLAG_SECURE`, `SecureWindowInstrumentationTest`,
`OneCeremonyPerTransferInstrumentationTest`, `VaultInAppOnlyTest`.

**Obligations.** `Ceremony_OneShot`, `Ceremony_BurnedOnFailure`,
`Ceremony_OwnAttestRequired`, `Session_SingleUse`, `Channel_SingleUse`,
`Viewer_PathScope`, `Viewer_CloseClearsPackage`, `Window_FlagSecure`.
**Not claimed:** enforcement against a modified app; a guarantee that no
plaintext remains in memory/GC/crash dumps; a guarantee that backgrounding
while the viewer is open clears the copy; prevention of a camera photograph.
The controls are app-layer, not wire, and do not change v2 bytes.

## 4. Proof obligations, assumptions and trust

**Status: none of these obligations is proved; no game-based definitions or
reductions are formally defined; the Tamarin draft has not been run.** The
table lists intended obligations and assumptions only.

| # | Obligation (unproved) | Assumptions | Planned lemma (see `TAMARIN_PLAN_V2.md`) |
|---|---|---|---|
| O1 | Tap1/Tap2 agreement (injective) | EUF-CMA Ed25519; canonical encoding injective; rings issuer-valid | `executable`, `agreement_A`, `agreement_B` |
| O2 | Key secrecy (master/manifest/receipt/chunk) | X25519 CDH + zero checks; HKDF PRF; distinct info | `secrecy_master`, `secrecy_manifest`, `secrecy_receipt`, `secrecy_chunk` |
| O3 | AEAD/stream integrity, no reorder/truncate/replay | AES-GCM INT-CTXT; nonce/key uniqueness; AAD canonical | `aead_integrity`, `no_frame_reorder`, `manifest_binding` |
| O4 | Policy authorization | PCCP EUF-CMA; canonical JSON; trusted clock; view counter abstracted; digest recomputation included | `policy_authorization`, `policy_tamper` |
| O5 | Replay/freshness | Trusted clock within model; bounded FIFO explicitly modelled | `replay_reject`, `freshness` |
| O6 | Erasure / no key after destroy | Cooperating runtime; KeySlot destruction atomic in model; no memory copies | `erasure_no_key`, `view_bound` |
| O7 | TERA monotonicity / rollback | Device key uncompromised; app counter not rolled back | `tera_monotonic`, `tera_no_rollback` |
| O8 | CoRDe duress behaviour | App wiring correct; PBKDF2 one-way; attacker observes UI only | `corde_classify`, `corde_duress_destroy`, `corde_no_real_key` |
| O9 | v3 key evolution / chainRoot limit | X25519 CDH; HKDF PRF; chainRoot retained for multi-view; no formal proof | Not in the draft model |
| O10 | Signed AOTBC extra round | Device key uncompromised; sender-reported measurement; no relay model | Not in the draft model |
| O11 | Revocation update/issuer rules | Issuer key uncompromised; verifier holds the list; no online freshness model | Not in the draft model |
| O12 | App-layer one-pin/single-session/viewer controls | Cooperating app; no modified runtime; UI lifecycle correct | Not in the draft model |

**Global assumptions.** Issuer private key uncompromised (except a corruption
rule for factory-compromise discussion); device private keys uncompromised
unless a lemma explicitly corrupts them; app-private storage not writable by
the network attacker; AndroidKeystore deletes keys irreversibly (abstracted as
a destroy transition); canonical JSON injective; hash/KDF modelled as
ideal/PRF functions; `now` comes from a trusted clock event; PIN space large
enough that online/offline guessing is out of symbolic scope. Current-tree
additions to the assumptions: release keys are TEE/StrongBox Ed25519 on API
33+; the biometric prompt is an app-layer gate (not a Keystore access
control); the revocation list was imported from the pinned issuer and is the
current list; `chainRoot` is available to the app only from the wrapped
KeySlot; AOTBC inputs are signed by the peer that reports them. **None of
O1–O12 is proved.**

## 5. Adversarial battery mapping

`V2ProtocolTest.kt` has **26 invariants** (`invariant01`–`invariant26`) and
**32 attacks** (`attack01`–`attack32`) = 58 named battery cases, plus 3
additional tests = **61 tests** in the current tree (the additional tests
cover policy-digest mismatch, staged-verify bad tag and other post-audit
cases); `V2SelfTestTest` runs shared self-test suites (22
invariants, 30 attacks, 14 cross-language vector checks). `tools/
check_v2_reference.py` has **33 checks**; `tools/check_v3_reference.py` has
**10 groups**; `tools/test_revocation.py` has **130 checks**. The mapping below
is the v2 test-to-property evidence map; the v3 addendum maps its own tests in
P9–P12 and `PROTOCOL_V3.md` §7. JVM results are in
`app/build/test-results/testDebugUnitTest` (current run 164/164, 17 suites) and
archived `docs/test-results/`; instrumentation is in the current
`app/build/outputs/androidTest-results/connected/debug/` XML (68/68, 14
classes) and archived `docs/test-results/` (the prior 39/39 and 65/65
archives are historical).

| # | Attack (test name) | Mechanism under test | Property |
|---|---|---|---|
| attack01 | `malformedTapJsonRejected` | Strict decode (`TapCodecV2.fromJsonObject`, `AotbcInput.fromMap`) | P1 |
| attack02 | `swappedEphPubFailsSignature` | `canonV2` includes `eph_pub`; Ed25519 verify | P1 |
| attack03 | `replayedNonceRejected` | Timestamped nonce cache (current: 60 s/4096 fail-closed; the 128-FIFO description is historical) | P5 |
| attack04 | `staleTimestampRejected` | `|now − ts| ≤ 60` | P5 |
| attack05 | `weakAotbcRejected` | Threshold 0.7 fail-closed | P1/admission |
| attack06 | `aotbcComponentMismatchRejected` | `aotbcScore` recompute vs `trust_score` | Admission integrity |
| attack07 | `forgedRingRejected` | Issuer seal verification | P1 |
| attack08 | `cloneAlienKeystoreRejected` | Device signature under ring key | P1 |
| attack09 | `wrongReceiverLabelRejected` | `meta.receiver == name` in audit | P1 |
| attack10 | `wrongSessionRejected` | Session equality in `completeHandshake` | P1, P4, P5 |
| attack11 | `challengeMismatchRejected` | Challenge equality | P1 |
| attack12 | `responseTranscriptSwapRejected` | Response binds `tap1Hash`, challenge, receiver ring/id, session | P1 |
| attack13 | `zeroX25519PeerRejected` | Zero peer/shared rejection | P2 |
| attack14 | `tamperedAadContextRejected` | AAD binds session/pubs/policy/filename/index/total | P3 |
| attack15 | `reorderedChunksRejected` | Nonce = `chunkNonce(sid, index)`; index in AAD | P3 |
| attack16 | `truncatedAndTrailingBytesRejected` | Exact frame count; trailing bytes reject; length rules | P3 |
| attack17 | `wrongChunkKeyAndTamperedBodyRejected` | Per-chunk HKDF subkey (domain `FSKE`) + GCM tag | P3 |
| attack18 | `manifestMacForgeryRejected` | HMAC manifest with `manifestKey` | P3 |
| attack19 | `receiptMacForgeryRejected` | HMAC receipt with `receiptKey` | P3 |
| attack20 | `policyEditBreaksSignature` | PCCP Ed25519 signature | P4 |
| attack21 | `expiredPolicyRejected` | `expires_at` predicate | P4 |
| attack22 | `notBeforeTimeLockRejected` | `not_before` predicate | P4 |
| attack23 | `wrongRecipientPubRejected` | `recipient_pub` selection | P4 |
| attack24 | `wrongSessionBindingRejected` | Envelope `session_id` vs session | P4, P3 |
| attack25 | `multiPolicyNoMatchRejected` | Multi-policy first-match selection | P4 |
| attack26 | `teraRollbackAndReplayRejected` | `checkSelfAttest`/`checkPeerPin` counter rules | P7 |
| attack27 | `teraTamperAndWrongRingBindingRejected` | TERA signature + owner/ring hash binding | P7 |
| attack28 | `cordeSetupAndClassificationAttacks` | PIN distinctness, duress-first classification | P8 |
| attack29 | `v1V2CrossProtocolSignaturesRejected` | Domain separation / version | P1, downgrade |
| attack30 | `envelopeJsonStrictRejectsMalformed` | Strict envelope decode | P4 |
| attack31 | `tapJsonAotbcMalformedRejected` | Strict AOTBC field/type/range decode, mandatory `meta.aotbc` | Admission |
| attack32 | `policyDigestMismatchRejectedByAllEnforceOverloads` | `policyDigest(env.policy, env.policies) == env.policyDigest` in all `enforcePolicy` overloads | P4 |

**Invariants** cover positive checks: issuer pin/ring (`invariant01`),
constants/primitives (02), canonical JSON vs CPython (03), policy JSON nulls
(04), AOTBC formula cases (05), tap canonical layout (06), identical v2 keys
(07), key schedule formula (08), response layout/binding (09), handshake with
measured AOTBC (10), flight roundtrip all sizes (11), empty file zero frames
(12), frame format/nonce/AAD (13), manifest/receipt formula (14), discard-sink
staging/envelope open (15), atomic temp rename (16), PCCP seal/fromJson/
signature/integrity/manifest (17), time-lock/expiry boundaries (18),
multi-policy selection (19), TERA layout/verify (20), TERA self-attest/peer
pin (21), CoRDe PBKDF2/classify (22), domain separation v1/v2 (23), envelope
session binding/wildcard (24), freshness boundary (25), tap/envelope JSON
roundtrip (26).

**Additional integration evidence beyond the core battery.** `RealSessionV2Test`
(11): full send/receive flight, NFC-pinned ring checks both directions,
replayed Tap1 across sessions via snapshot, tampered chunk rejected before
ACK with staged file deleted, forged receipt MAC, weak AOTBC, recipient-pub
mismatch, time-locked policy accepted at receipt and enforced at view,
FLIGHT_META display-name mismatch. v3 suites: `V3ProtocolTest` (9),
`V3ExtraTeraTest` (6), `RealSessionV3ExtraTeraTest` (11),
`TeraTapBindingTest` (6), `RevocationV3Test` (7), `V3SelfTestTest` (2) — the
ratchet schedule/wipe/multi-view/cross-schedule and extra-round/TERA/
revocation rules in P9–P11. App-layer: `CeremonyGrantTest` (11),
`RealSessionHardeningTest` (4, one-session/one-channel, abandoned extra
ephemeral, Tap2 replay), `ReplayHardeningTest` (4),
`OneCeremonyPerTransferInstrumentationTest` (2: one-pin and own-attestation
gate end to end, cancel/failure/re-pin), `UiStateTest` (6), plus
`SecureWindowInstrumentationTest` (1) and `VaultInAppOnlyTest` (2). Current
instrumentation (68/68, 14 classes) also includes Keystore identity/wrapping
(4), v1 vault (11), v1 loopback (1), v2 data (8 incl. CoRDe corrupt-state
fail-closed and store persistence), v2 vault (16 incl. single-decoy
invariant, failed-duress retry, time-lock denial without slot consumption,
tampered envelope/manifest/peer/ciphertext, expiry, one/two-view erasure,
deletion), v3 vault (5: chainRoot not master, multi-view, schedule mismatch,
legacy ingest), CoRDe auto-open and cache deletion (6), revocation store (4),
replay store (3), hardware policy (4), and v2 two-phone loopback over real
sockets (1). `DataV2Test` (7) covers build-config/issuer split, ring
validation, variance computation.

**Not covered by the battery (and therefore not claimed):** physical
hardware validation of AOTBC separation/relay, accelerometer authenticity,
TERA simultaneous clone, NTAG215 two-record hardware behaviour, Wi-Fi Direct
group formation; Keystore key deletion irreversibility outside emulator;
clock rollback; memory-dump resistance; side channels; DoS; downgrade via
installing a v1 build; UI coercion indistinguishability study; production
issuer custody; physical flash sanitisation; post-quantum security. The
adversarial audits additionally showed that the battery does **not** test:
fabricated high AOTBC accepted (this is a property of the sender-reported
design, not something a test can rule out), TERA first-contact/equal-counter
clone acceptance, Home/restart/Dev-log indistinguishability, plaintext cache
after final view, or time-lock decrypt with the master key; and that the
debug issuer trust anchor is public test material. Current-tree gaps remain:
no real-device release TEE/StrongBox/BiometricPrompt run; no full Compose
viewer media/malformed-file test; no physical two-phone/NFC/Wi-Fi Direct run;
no Tamarin machine check. CoRDe now rejects short PINs (min 6) and the
one-pin/own-attestation controls are covered, but CoRDe's coercion
indistinguishability is still not established.

## 6. Explicit out-of-scope list (repeat for reviewers)

1. Compromised device, malware in-process, rooted/custom runtime, memory
   dumps before or after wiping.
2. Malicious receiver that bypasses policy/KeySlot or exfiltrates plaintext
   or keys after a permitted view; a modified app that bypasses the one-pin
   ceremony, own-attestation gate, one-session rule, in-app viewer,
   `FLAG_SECURE` or the app-level biometric prompt.
3. Physical relay/distance bounding; authenticity of AOTBC measurements;
   the `attestation` boolean unless tied to TERA by the hardware flow.
4. Side channels (timing, power, EM, cache, NFC RF), fault injection.
5. Flash/NAND sanitisation, wear-levelling, journaling, backups, cloud sync.
6. Quantum adversaries; no post-quantum hybrid in v2.
7. Availability/DoS, liveness under clock skew; the replay cache fails closed
   at 4096 fresh nonces within the 60 s window rather than evicting.
8. Production issuer custody and APK signing chain; the debug test issuer
   seed is public and debug-only; release pins a separate anchor but its
   default has no live private key and release is debug-signed; no HSM/
   custody/rotation. Release assets contain public vector-fixture seeds.
9. Physical NTAG215 behaviour: tearing, lock bits, write endurance, two-record
   NDEF size limits; Wi-Fi Direct/NFC radio assurance.
10. Coercion that forces the real PIN, inspects storage, or refuses the
    decoy; coercion-resistance is procedural. UI hiding/prompt copy is
    implemented but the UI is a research prototype; auto-open consumes a view
    and remains subject to the reserved package's policy.
11. Formal verification of Android/JCE/BouncyCastle implementations or of the
    Python reference; the Tamarin model is a draft covering the symbolic
    protocol only (and has not been checked).
12. Any "unhackable", "NIST SP 800-88", unconditional "hardware-backed/TEE",
    "BiometricPrompt-enforced key access", "clone-proof TERA", "relay-proof
    AOTBC", "online revocation", "self-recovering ring", or "post-quantum"
    claim.
13. A camera photograph of plaintext on screen; backgrounding while the
    viewer is open (the per-package cache is not cleared on that event);
    memory dumps, GC/JIT/crash copies, and physical flash/NAND recovery.
14. A verifier that never imported the current signed revocation list; a
    rollback of the verifier's own stored list is rejected by epoch/fork
    rules, but there is no online freshness/transparency guarantee.
15. Formal verification, hardware validation and an independent third-party
    review of the v3 additions (the Tamarin draft does not cover them).

## 7. Relationship to the v1 model

v1 (`docs/SECURITY.md`) had no domain separation, empty AAD, unkeyed
manifest, random nonces, no per-chunk keys, no TERA/CoRDe/per-chunk schedule,
and caller-supplied AOTBC. The v1 threat model remains valid for the historical
v1 code/tests retained for regression; this document supersedes it for the
product. The product UI, `NfcRing.kt` (two NDEF records), `VaultStoreV2`,
`RealSessionV2`, `CoRDeStore`, `TeraStore` and `PocIssuer` now run v2/v3 (v3
default schedule and additions as specified in `PROTOCOL_V3.md`); v1 `core/`,
`RealSession.kt`, `VaultStore.kt` and v1 selftests are not reachable from
product navigation. Physical hardware limitations remain as stated in §5 and
§6. The v3 additions do not change the low-novelty/defensive-publication
assessment in `PATENT_DISCLOSURE_V2.md`.
