# LETHE v3 — Normative Addendum to PROTOCOL_V2.md

**Status:** normative implementation addendum for the Android app
`com.projectlethe.app` in `android/`. This document defines the **v3 additions**
to the v2 protocol. It does **not** replace [PROTOCOL_V2.md](PROTOCOL_V2.md):
the v2 wire formats, v2 key schedule, v2 frames and the committed v2 vectors
remain normative and byte-for-byte unchanged. v3 is **additive**; a v3
message/package is distinguishable from a v2 one and must never be silently
downgraded to v2 semantics.

**Snapshot:** 2027-01-02, Project_LETHE `6e623fe` plus the current-tree fixes
listed in §0.3. Code references are to
`app/src/main/java/com/projectlethe/app/`. Absolute evidence is under
`docs/test-results/`. This is an engineering specification and test map; it
contains **no formal proof** and no hardware-validation claim (see §8).

**Notation.** All integers are big-endian unless stated. `LP(x) = BE32(len(x)) || x`,
`BE32`/`BE64` are unsigned big-endian encodings of an integer; `ASCII(s)` and
`UTF8(s)` are byte encodings without a terminator; `CanonicalJson(x)` is the
CPython-equivalent compact, sorted-key, ASCII-escaped JSON used by v2
(`CanonicalJsonV2` in `V2.kt`). `SHA256`, `HKDF-SHA256`, `HMAC-SHA256`,
`Ed25519`, `X25519` and `AES-256-GCM` are the standard primitives. `abs()`
below is the absolute value; all comparisons are ordinary integer/byte
comparisons unless "constant-time" is stated.

## 0. Scope, versioning and conformance

### 0.1 Versioning

- `PROTOCOL_VERSION` / envelope `version` / tap `version` remain **2**.
  v3 is a **protocol-suite label** for the additive mechanisms below, not a
  new tap/envelope version. The app's `versionName` is `2.0.0`
  (`versionCode` 3) and `BuildConfig.LETHE_PROTOCOL_VERSION = 2`; the current
  UI does not display a version/protocol label (the earlier "v2 protocol build"
  label was removed). "v2/v3" is therefore a protocol-suite label used in the
  docs and tests, not an app version. This is a deliberate cosmetic
  inconsistency, not a protocol ambiguity.
- The v3 key schedule is selected by a **signed envelope field**
  `schedule = "fske_ratchet_v3"`. Its absence (`null`) selects the legacy v2
  per-chunk HKDF schedule. No other schedule is accepted in this tree:
  `V3.isSupportedSchedule(schedule)` accepts only `null` or
  `"fske_ratchet_v3"` and every decoder/transfer entry point fails closed with
  `PolicyError` / `StorageError` / `TransferError` for anything else.
- The product flow defaults to `fske_ratchet_v3`
  (`SenderConfigV2.schedule`); a caller may explicitly pass `null` to create a
  legacy v2 package. The v2 schedule remains decodable and testable.
- A v2 envelope carries **no `schedule` field** and its signed canonical bytes
  are therefore unchanged. A v3 envelope carries `"schedule":"fske_ratchet_v3"`
  **inside the signed PCCP map**. Stripping or changing it breaks the envelope
  signature. Package metadata `meta.schedule` must equal `envelope.schedule`
  (list/view/ingest/validate all fail closed on mismatch).
- A v3 flight uses frame version byte `0x03`, v3 chunk keys, v3 AAD and
  v3 manifest/receipt domains. A v2 flight uses `0x02` and the v2 domains.
  Mixed schedules are rejected (e.g. v3 envelope with a v2-frame flight);
  the v2/v3 shared tap, response, PCCP and TERA domains are reused where the
  format is unchanged, while v3 signs the added fields (`meta.tera`, the
  signed envelope `schedule`, extra messages) and uses v3 key/AAD/manifest/
  receipt domains, so v2 and v3 package key/signature computations are not
  interchangeable.
- The AOTBC extra round is a v3 feature implemented in the shared handshake
  state machine; when it is required, the transient master derivation is
  namespaced `LETHE:v3:master` and bound to the extra transcript (§2.6),
  regardless of which chunk schedule the envelope selects. With no extra round
  the master derivation stays `LETHE:v2:master` (this is why the v3 vectors'
  strong-tap case is byte-compatible with v2 derivation).

### 0.2 New domain strings (exact bytes)

All v2 domains remain as defined in `PROTOCOL_V2.md`. The v3 additions are:

| Name | Exact bytes | Use |
|---|---|---|
| schedule | `fske_ratchet_v3` | signed envelope `schedule` value |
| `V3.MASTER` | `LETHE:v2:master` | unchanged v2 master domain (no extra round) |
| `V3.FSKE_ROOT` | `LETHE:v3:FSKE:root` | `chainRoot` HKDF info prefix |
| `V3.FSKE_CHUNK` | `LETHE:v3:FSKE:chunk` | per-chunk key HKDF info prefix |
| `V3.FSKE_NEXT` | `LETHE:v3:FSKE:next` | ratchet step HKDF info prefix |
| `V3.MANIFEST` | `LETHE:v3:manifest` | manifest key + manifest MAC |
| `V3.RECEIPT` | `LETHE:v3:receipt` | receipt key + receipt MAC |
| `V3.AAD` | `LETHE:v3:AAD` | v3 chunk AAD prefix |
| `V3.EXTRA` | `LETHE-EXTRA-v3` | `TapExtraV3` signature preimage prefix |
| `V3.EXTRA_TRANSCRIPT` | `LETHE:v3:extra-transcript` | extra transcript hash prefix |
| `V3.EXTRA_MASTER` | `LETHE:v3:master` | master HKDF info prefix when extra used |
| tag | `tap_extra` | `TapExtraV3` tag |
| `V3.TAP_EXTRA_TAG` | `tap_extra` | same value |
| revocation domain | `LETHE:REVOKE:v1` | revocation-list signature preimage |
| revocation type | `LETHE_REVOCATION_LIST_V1` | transport `type` |
| signature prefix | `ed25519:` | revocation list signature |

Unchanged v2 domains still used by v3: `LETHE-TAP-v2`,
`LETHE-RESPONSE-v2`, `LETHE:PCCP:v2`, `LETHE:TERA:v2`,
`LETHE:v2:FSKE`, `LETHE:v2:AAD`, `LETHE:v2:policy`,
`LETHE:v2:manifest` (v2 schedule only), `LETHE:v2:receipt` (v2 schedule only),
`application/vnd.lethe.ring`, `application/vnd.lethe.tera`.
`V3.MASTER` deliberately reuses the v2 string; there is no
`LETHE:v3:master` without an extra transcript hash.

New constants: `V3.EXTRA_VERSION = 3`, `V3.MAX_EXTRA_ROUNDS = 2`,
`V3.EXTRA_MIN = 0.70`, `V3.FRAME_VERSION = 0x03`,
`V3.DIR_SENDER_TO_RECEIVER = 0`, `V3.DIR_RECEIVER_TO_SENDER = 1`.
Unchanged v2 constants used here: `AOTBC_MIN = 0.70`, `TP_WINDOW = 60` s,
`CHUNK = 65536`, `GCM_NONCE = 12`, `GCM_TAG = 16`,
`REPLAY_CAPACITY = 4096`.

### 0.3 Current-tree notes (what this addendum specifies)

The v3 mechanisms were implemented in `core/v2/FskeRatchetV3.kt`,
`core/v2/V3Extra.kt`, `core/v2/Revocation.kt`, extensions in
`core/v2/V2.kt`, `TapV2.kt`, `HandshakeV2.kt`, `KeysV2.kt`, `PolicyV2.kt`,
`TeraV2.kt` and the data/link/UI layers. App-layer controls in §6 were added
or fixed after the 2027-01-01 audits (one pin per transfer, one session per
connection, in-app-only viewer, cache clear on viewer close, `FLAG_SECURE` +
test, pre-accept GCM verification, early key/ephemeral wipe, CoRDe auto-open
into the in-app viewer, release anchor split, release hardware/biometric
policy). None of the app-layer controls in §6 is a wire format; they do not
change v2 bytes.

## 1. FSKE ratchet v3 (`fske_ratchet_v3`)

Source: `core/v2/FskeRatchetV3.kt`, `core/v2/KeysV2.kt`, `core/v2/V2.kt`,
`core/v2/PolicyV2.kt`, `data/VaultStoreV2.kt`. Vectors:
`tools/vectors/lethe_v3_vectors.json` §`schedule`/`session`/`flight`.

### 1.1 Derived keys

`shared` is the 32-byte X25519 shared secret (zero peer/shared rejected as in
v2). `sessionId16` is the 16-byte session id from the signed tap. All HKDF
calls use HKDF-SHA256 with salt = `sessionId16` and output length 32 bytes.

```
master      = HKDF(shared, sessionId, info, 32)
              info = ASCII("LETHE:v2:master")                       if no extra round
                   = ASCII("LETHE:v3:master") || extraHash(32)      if an extra round ran
chainRoot   = HKDF(master, sessionId, ASCII("LETHE:v3:FSKE:root") || BE32(N), 32)
manifestKey = HKDF(chainRoot, sessionId, ASCII("LETHE:v3:manifest"), 32)
receiptKey  = HKDF(master, sessionId, ASCII("LETHE:v3:receipt") || BE32(1), 32)
```

`N = totalChunks = ceil(plaintextBytes / 65536)`; an empty package has `N = 0`.
`chainRoot` is bound to `N`; the same master with a different `N` yields a
different root. `receiptKey` is directional receiver→sender (`BE32(1)`).
`master` is transient: it is wiped after the v3 keys are derived and is never
stored in the KeySlot. `manifestKey` and `receiptKey` are retained in the live
session; the persisted slot key is `chainRoot` (§1.5).

### 1.2 Chain and per-chunk keys

Set `K_0 = chainRoot`. For chunk index `i` in `0 .. N-1`:

```
chunkKey_i = HKDF(K_i, sessionId,
                 ASCII("LETHE:v3:FSKE:chunk") || BE32(i) || BE32(N) || BE32(d), 32)
K_{i+1}    = HKDF(K_i, sessionId,
                 ASCII("LETHE:v3:FSKE:next") || BE32(i+1) || BE32(N), 32)
```

where `d` is the direction (`0` sender→receiver, `1` receiver→sender). This
tree's product flight uses `d = 0` for chunk keys and the frame/AAD; `d = 1`
chunk keys are defined and vector-tested for domain separation but are not
used by the current flight (the receiver→sender direction is used by
`receiptKey`). Validation: `chunkKey` requires `0 <= i < N`;
`nextChainState` requires `0 <= nextIndex <= N`; `totalChunks >= 0`;
`sessionId` = 16 bytes; every key = 32 bytes; direction ∈ {0,1}; `chainRoot`
must not be all-zero; both `chainRoot` and `receiptKey` are checked non-zero
when a `SessionKeysV3` is constructed.

`FskeRatchetV3` is a streaming, one-way state machine:

- `sealNext(plaintext, aad)` / `openNext(sealed, aad)` derive
  `chunkKey_i = HKDF(K_i, …)`, use `nonce_i` and the supplied AAD, then wipe
  `chunkKey_i`, compute `K_{i+1}`, wipe the old `K_i`, and install `K_{i+1}`.
- After the final chunk (`i = N-1`), `K_N` is wiped immediately and the
  ratchet is finalized. After finalization or `close()`, any further
  `sealNext`/`openNext` throws; the state cannot be rewound.
- On any GCM/tag failure the chunk key is wiped, the remaining state is wiped
  and finalized, and the call fails closed. A failed open therefore cannot be
  retried with a partially advanced chain.
- `finalize()` is idempotent; `close()` additionally wipes the local salt copy.
  `isWiped` means finalized and the internal state is all zero.
- The constant `N` is part of every chunk key and the first ratchet step; an
  envelope with a different `chunk_count` cannot be opened with a root derived
  for another count (also checked explicitly in `TransferV3`).

### 1.3 v3 flight

Frame `i` (same outer layout as v2, version `0x03`):

```
frame_i   = 0x03 || nonce_i(12) || BE32(len(sealed_i)) || sealed_i
sealed_i  = AES-256-GCM(chunkKey_i, nonce_i, plaintext_i, AAD_i)   // ct || tag16
nonce_i   = sessionId16[0..3] || BE32(i) || BE32(0)                // 4+4+4 = 12
AAD_i     = ASCII("LETHE:v3:AAD") || sessionId16 ||
            sender_pub(32) || receiver_pub(32) || policyDigest32 ||
            SHA256(UTF8(filename)) || BE32(i) || BE32(N) || BE32(0)
```

The v3 AAD is **168 bytes** (the v2 AAD is 164; the extra bytes are the domain
change plus the trailing direction word). `chunkCount = 0` for an empty file;
there are then zero frames and zero ciphertext. For non-empty files, all
non-final chunks must decrypt to exactly 65 536 bytes and the final chunk to
1..65 536 bytes; the exact expected number of frames must be consumed; trailing
bytes, wrong nonce, wrong length or wrong version fail closed. The nonce is
checked against `chunkNonce(sessionId, i)` on every frame, so reorder/replay or
cross-session transplantation fails before or at GCM. `verifyStaged` decrypts
every frame to a discard sink before any receipt/accept.

### 1.4 Manifest and receipt

```
ciphertextDigest32 = SHA256(all frame bytes)
manifestMacHex     = HEX(HMAC-SHA256(manifestKey,
    ASCII("LETHE:v3:manifest") || sessionId16 ||
    BE64(ciphertextSize) || BE32(chunkCount) || ciphertextDigest32))
macHex             = HEX(HMAC-SHA256(receiptKey,
    ASCII("LETHE:v3:receipt") || BE32(1) || sessionId16 ||
    UTF8(manifestMacHex) || BE64(ciphertextSize)))
```

`manifestKey` must equal `HKDF(chainRoot, sessionId, v3:manifest)`; this
binding is enforced by `requireManifestBinding` before sealing/opening, and the
vault re-derives `manifestKey` from the stored `chainRoot` on each view.
Manifest and receipt MACs are compared constant-time. The PCCP envelope's
`manifest_mac` is checked by `EnvelopeV2.checkManifestMac`, which uses the v3
formula when `schedule == "fske_ratchet_v3"` (and the v2 formula otherwise);
`integrity_hash` remains `sha256:` + hex of the ciphertext digest.

### 1.5 Persistence and multi-view

- v3 `KeySlot` key = **`chainRoot`** (the 32-byte value). The slot never
  stores the v3 master key. `manifestKey` is derived from `chainRoot` on each
  use; `receiptKey` is not persisted.
- Each permitted view re-derives the chain from the persisted `chainRoot` and
  wipes per-chunk chain state and keys while streaming. This is why a
  multi-view package keeps working.
- `VaultStoreV2` requires the package metadata schedule to equal the signed
  envelope schedule; ingest, view, list and decoy validation all enforce it. A
  v3 ingest stores the received `chainRoot` (the `masterKey` field of
  `ReceivedPackageV2` in the v3 path), not the transient master. A legacy v2
  ingest still stores the v2 master key.

### 1.6 Limits (not unrestricted forward secrecy)

The ratchet is a real one-way per-chunk key ratchet, but it is **not** an
unrestricted forward-secrecy claim:

- `chainRoot` is retained in the KeySlot for the package's whole multi-view
  lifetime. Compromise of the stored `chainRoot` (or the KeySlot plus its
  per-package AndroidKeyStore wrapping key) **before the final view** exposes
  every chunk of that package. `manifestKey` is derived from `chainRoot`, so
  the same compromise also allows manifest-MAC forgery for that package.
- After chunk `i` has been processed and the live state was advanced, a
  compromise of the live `K_{i+1}` does not reveal chunks `0..i` (subject to
  the usual best-effort JVM memory-wiping limits). A compromise after the
  final chunk is too late to recover used chunk keys from the live state.
- Memory wiping is best-effort (`wipe`); GC/JIT/crash copies are out of scope.
- There is no formal proof, no side-channel analysis and no hardware root of
  trust for the in-memory keys beyond the Keystore-wrapped slot. The v3 vectors
  and tests are deterministic engineering evidence, not proofs.

## 2. AOTBC hard gates and the signed extra verification round

Source: `core/v2/V2.kt` (`AotbcInput`), `core/v2/HandshakeV2.kt`,
`core/v2/V3Extra.kt` (`TapExtraV3`, `TapCodecV3Extra`, `ExtraChallengeV3`),
`link/RealSessionV2.kt`. Vectors: `lethe_v3_vectors.json` §`aotbc_extra`,
§`v3_taps`. Ordinary `meta.aotbc` and the formula are unchanged from v2
(§2.2 of `PROTOCOL_V2.md`); this section tightens the admission behaviour for
v3 and defines the extra round.

### 2.1 Input fields and hard gates

`meta.aotbc` remains mandatory and has exactly the four fields
`{tap_ms: number, motion_var: number, retries: integer, attestation: boolean}`;
unknown/missing fields, wrong types and non-finite values are rejected at strict
decode and again at audit. `trust_score` must be a finite number in `[0,1]`.
The receiver recomputes

```
score = round3(0.20*s_dur + 0.20*s_mot + 0.20*s_ret + 0.40*s_att)
s_dur = 1 if 80 <= tap_ms <= 1500 else max(0, 1 - dist(tap_ms,[80,1500])/3000)
s_mot = 1 / (1 + 4*motion_var)
s_ret = max(0, 1 - 0.15*retries)
s_att = 1 if attestation else 0
round3(x) = floor(x*1000 + 0.5)/1000
```

and requires `abs(score - trust_score) < 0.0005`. Independent of the weighted
score, the **hard gates** fail closed immediately:

- `attestation` is true;
- `tap_ms` is finite in `[50, 5000]`;
- `motion_var` is finite in `[0, 0.5]`;
- `retries` is an integer in `[0, 3]`.

A hard-gate failure rejects the tap at decode/audit with no extra round. A tap
with valid gates and `score >= 0.70` is admitted normally. A tap with valid
gates and `score < 0.70` does **not** immediately fail: it marks the session
`extraRequired` and no session keys are derived until the signed extra round
below verifies. The score is never an HKDF input by itself; only the transcript
hash of the completed extra exchange is bound into the master (§2.6).

### 2.2 Extra-round flow

The extra round is symmetric in the two tap directions:

- If **Tap1** (the sender's tap) scored below 0.70, the **receiver** is the
  verifier. It sends a fresh `ExtraChallengeV3` for `"tap1"` and the sender
  (Tap1 owner) answers with a signed `TapExtraV3`. If still below 0.70, the
  verifier sends a fresh round-2 challenge; at most
  `V3.MAX_EXTRA_ROUNDS = 2` rounds are attempted for that weak tap.
- If **Tap2** (the receiver's tap) scored below 0.70, the **sender** is the
  verifier and the receiver (Tap2 owner) answers.
- If both taps are weak, both directions run and both sides complete a transcript
  of all accepted extras. Tap2 is still emitted when Tap1 is weak; the
  challenge-response and normal Tap2 audit still happen. `extraRequired` on
  each side is derived from the signed trust scores.
- Each retry uses a **fresh 32-byte challenge** and a **fresh 16-byte nonce**
  for each signed extra. A valid extra scoring `< 0.70` on round `< 2` causes
  the verifier to issue a fresh challenge for round `round+1`; a score `< 0.70`
  on round 2 fails closed. A score `>= 0.70` completes that direction.
- If a weak tap is signalled but no fresh `AotbcInput` is available (the
  product requires one; `SenderConfigV2.extraAotbc`/`extraAotbcProvider`, or
  `runReceiver`'s `receiverExtraAotbc`), the product fails closed without
  deriving keys.

### 2.3 Extra challenge request (unsigned link frame)

Transport object (canonical JSON; exactly these seven keys):

```json
{
  "kind": "extra_request",
  "for": "tap1" | "tap2",
  "session": "<32 lowercase hex>",
  "challenge": "<base64 32>",
  "tap1_hash": "<base64 32>",
  "tap2_hash": "<base64 32>",
  "round": 1 | 2
}
```

`kind` must be `extra_request`; `for` must be `tap1` or `tap2`; `session` must
be 32 lowercase hex characters; `challenge` 32 bytes; both hashes 32 bytes;
`round` is an integer in `[1, 2]`. The request is sent over peer link frame
type **`FrameType.EXTRA = 9`** (the next free type after `ERROR = 8`). The
request is not signed; its challenge/hashes/round are echoed inside the signed
`TapExtraV3` and are checked against the pending state, so tampering with the
request is detected. The channel is the same untrusted TCP/Wi-Fi Direct link.

### 2.4 `TapExtraV3` transport, fields and canonical bytes

Transport JSON (exactly these ten keys; unknown or missing fields fail closed):

```json
{
  "version": 3,
  "tag": "tap_extra",
  "sender_id": "<label of the weak tap's owner>",
  "ring": "<base64 of the 128-byte ring>",
  "extra_nonce": "<base64 16>",
  "extra_challenge": "<base64 32>",
  "tap1_hash": "<base64 32>",
  "tap2_hash": "<base64 32>",
  "meta": {
    "sender": "<label>",
    "receiver": "<label>",
    "session": "<32 lowercase hex>",
    "ts": 1790000000,
    "trust_score": 0.985,
    "aotbc": { "tap_ms": 420.0, "motion_var": 0.02, "retries": 0, "attestation": true },
    "round": 1
  },
  "signature": "<base64 64>"
}
```

- `version` must be `3`; `tag` must be `tap_extra`; `sender_id` non-empty.
- `ring` is 128 bytes and must unpack as a valid ring.
- `extra_nonce` 16 bytes; `extra_challenge` 32 bytes; `tap1_hash` and
  `tap2_hash` 32 bytes (the SHA-256 of each tap's `canonV2` bytes);
  `signature` 64 bytes.
- `meta` has exactly the keys `sender`, `receiver`, `session`, `ts`,
  `trust_score`, `aotbc`, `round`. `sender`/`receiver` non-empty strings;
  `session` 32 lowercase hex; `ts` an integer; `trust_score` a number in
  `[0,1]`; `aotbc` parsed by `AotbcInput.fromMap`; `round` an integer in
  `[1, 2]`; `abs(aotbc.score() - trust_score) < 0.0005`; and
  `meta.sender == sender_id`.

Canonical signed bytes (`TapExtraV3.canonExtra`):

```
canonExtra =
  ASCII("LETHE-EXTRA-v3") || 0x00 ||
  LP(UTF8("tap_extra")) ||
  LP(UTF8(sender_id)) ||
  ring(128) ||
  extra_nonce(16) ||
  extra_challenge(32) ||
  SHA256(canonV2(tap1)) ||
  SHA256(canonV2(tap2)) ||
  LP(UTF8(CanonicalJson(meta)))
signature = Ed25519(device key bound in ring, canonExtra)      // 64 bytes
```

`version` and `tag` are checked before canonicalization; `ring` is carried
and signed. The signature is verified under `ring.devicePub` after the ring's
issuer seal is checked by the receiver.

### 2.5 Verification algorithm (fail-closed)

The verifier (the peer that did not create the weak tap) checks, in effect:

1. A pending extra handshake exists and is for the same session; the supplied
   `tap1`/`tap2` canonical bytes equal the pending taps (no tap substitution).
2. The challenge's direction is the one this device verifies (`tap1` for the
   receiver verifying the sender; `tap2` for the sender verifying the
   receiver); the weak-tap flag is actually set for that direction.
3. The challenge equals the **outstanding** challenge in every field:
   `for`, `session`, `challenge`, `tap1_hash`, `tap2_hash`, `round` — this
   rejects stale/replayed challenges.
4. The signer ring and `sender_id` are the owner of the challenged tap; an
   optional expected signer ring (the NFC-pinned peer) must match.
5. Tag/version are `tap_extra`/3; the ring issuer seal verifies under the pinned
   issuer; the device signature verifies under the ring device key.
6. `meta.ts` is an integer and `abs(now - ts) <= 60` s.
7. `extra_nonce` has not been seen in the extra replay cache; the cache covers
   the 60 s window, is pruned only by age, and fails closed at capacity 4096
   instead of evicting a fresh nonce.
8. Session ids agree across tap1, tap2, extra meta and the pending session;
   `meta.sender == sender_id`; `meta.receiver == this device's label`.
9. `meta.round` equals the challenge round; `extra_challenge` equals the
   challenge bytes; both tap hashes equal SHA-256 of the actual taps.
10. `meta.aotbc` passes strict decode and all hard gates; its recomputed score
    matches `trust_score` within `0.0005`.
11. If the score is still `< 0.70` and the round is `< 2`, a fresh round
    `round+1` challenge is created for the same direction; if the score is
    `< 0.70` on round 2, the handshake fails closed.
12. Only after all checks pass is the extra nonce remembered, the extra stored
    in the pending transcript, and `passed[direction]` set when the score is
    `>= 0.70`.

The answering side mirrors these checks before signing: it verifies the
challenge session, direction, both tap hashes and that this device owns the
challenged tap; it applies the hard gates to the fresh measurement; a score
`< 0.70` on round 2 fails closed instead of emitting a doomed extra; the
`sender` label is the device name and `receiver` is the opposite label. The
answering side stores the extra in its own pending transcript but does not
derive keys until both devices have completed their verifier sides.

### 2.6 Transcript binding into keys

When all required directions have verified, both sides build the **same**
ordered transcript:

- all accepted extras owned by the Tap1 owner, ascending by round;
- then all accepted extras owned by the Tap2 owner, ascending by round.

Any extra whose ring/sender is not one of the two taps is rejected
("unexpected message"); an empty transcript with an extra required fails
closed.

```
extraHash = SHA256(
  ASCII("LETHE:v3:extra-transcript") || 0x00 || BE32(count) ||
  LP(canonExtra_1) || … || LP(canonExtra_count))
```

Then the transient master is

```
master = HKDF(shared, sessionId, ASCII("LETHE:v3:master") || extraHash(32), 32)
```

and the v3 key schedule of §1.1 starts from that master. Without an extra round
the v2 `LETHE:v2:master` domain is used. Consequences:

- Stripping an extra round (deriving keys from the unbound master) produces
  different `master`, `chainRoot`, `manifestKey` and `receiptKey`, so the
  manifest MAC and every GCM tag fail; the recipient cannot accept a stripped
  v3 flight.
- Replacing, reordering or adding an extra message changes `extraHash`; both
  sides must use the same transcript.
- If any required weak direction is not verified, `completeExtraHandshake`
  fails closed and no keys are returned. Legacy wrappers
  (`receiveTap`/`completeHandshake`) also fail closed with "extra verification
  required" on this path.
- On completion, the handshake ephemeral private key held for the pending round
  is wiped; on abort/failure/cancel `abortHandshake()` clears the pending state
  and wipes that ephemeral.

### 2.7 Limits

The extra round is a **signed liveness/freshness and transcript-binding
control**, not a distance, relay or clone proof. All four AOTBC inputs
(`tap_ms`, `motion_var`, `retries`, `attestation`) are measured on, and signed
by, the device that owns the weak tap; the receiver only recomputes consistency.
A peer that owns its device key can sign fabricated passing values. The
weights and threshold are arbitrary and uncalibrated; the hard gates remove the
obvious single-component-bad cases but do not authenticate the physical
measurement. `attestation` is a signed boolean; the per-tap TERA proof of §3 is
a separate signed field in the same tap. The extra round is not a security
control against a malicious key-owning peer; it is not a substitute for
distance bounding or a formal proof.

## 3. Per-tap TERA binding (`meta.tera`)

Source: `core/v2/TeraV2.kt` (`TeraV2`, `TapTeraProof`),
`core/v2/TapV2.kt`, `core/v2/HandshakeV2.kt` audit/commit,
`link/RealSessionV2.kt`, `ui/LetheViewModel.kt`, `ui/NfcScreen.kt`,
`data/TeraStore.kt`. The v2 TERA record format is unchanged.

### 3.1 Record and proof

The 105-byte TERA record remains

```
record = version(1)=0x02 || owner_id(16) || ring_hash16(16) ||
         counter(8 BE) || signature(64)
ring_hash16 = SHA256(ring.pack())[0:16]
preimage = ASCII("LETHE:TERA:v2") || 0x00 || version(1) || owner_id(16) ||
           ring_hash16(16) || counter(8 BE)
signature = Ed25519(device key bound in the ring, preimage)
```

`version` must be `0x02`; owner and ring hash must match the carrying ring;
counter is non-negative (a negative/high-bit value fails); the signature is
64 bytes and verifies under `ring.devicePub`. A record is not issuer-signed;
the issuer seal is checked separately on the ring that carries it.

A v3 tap carries the proof in its signed `meta`:

```json
"tera": {
  "counter": 7,
  "ring_hash16": "<32 lowercase hex>",
  "record": "<base64 of the 105-byte record>"
}
```

Rules: exactly the keys `counter`, `ring_hash16`, `record`; `counter` is an
integral 64-bit non-negative JSON integer (not a floating-point value);
`ring_hash16` is 32 lowercase hex characters (16 bytes); `record` decodes to
exactly 105 bytes. Structural checks run at strict tap decode
(`TapCodecV2.validateMetaStructure` → `TapTeraProof.structuralCheck`); the
cryptographic checks run in the audit. The proof is inside canonical `meta`, so
the device signature covers it; removing or changing it breaks the tap
signature. `meta.tera` is an optional key for the legacy v2 codec (absent is
allowed unless the device requires it); for v3 product devices it is **required**
(§3.2).

### 3.2 v3 construction and audit

- v3 taps built by `LetheDeviceV2.bootstrapTap`/`receiveTapV3`/`completeHandshakeV3`
  always carry `meta.tera` (`requireTera=true` on construction). The product
  `RealSessionV2` constructs the device with `requireTera = true` and supplies
  the device's current signed proof (`SessionIdentityV2.resolveTeraProof()`).
  `SessionIdentityV2` requires either both `teraCounter` and `teraRecord` or
  neither; in the product both are supplied from `TeraStore` plus a fresh
  `TeraV2.createRecord` for that counter; a malformed record or counter mismatch
  fails closed. The "neither" case is a legacy/test fallback that creates a
  device-signed record at an auto counter; it is not used by the product UI.
- Audit of a peer tap verifies the 105-byte record under the **carrying ring**
  and requires the `meta.tera` counter and ring hash to equal the decoded
  record. Missing `meta.tera` when `requireTera` is true, a wrong signature,
  wrong owner/ring hash, a base64/length error, or a counter/hash mismatch all
  fail closed.
- Per-peer monotonicity: the device keeps accepted counters keyed by the peer
  ring image; a tap with `record.counter <= lastSeen` for that ring is rejected
  (equal counters fail, unlike the pin read). If a pin baseline is set, a tap
  with `record.counter < pinned` is also rejected. The accepted counter is
  committed only after **every** audit/extra gate passes; a failed handshake
  must not advance it. The `onPeerTeraCounter` callback lets the host persist
  the accepted counter; `TeraStore.recordSeen` is monotonic-max.
- The key's first `lastSeen` for a peer is seeded from the pin-read baseline:
  `pinPeerRingV2` calls `TeraV2.checkPeerPin` (which rejects a counter lower
  than last seen; equal is accepted; first contact is TOFU) and records that
  pin-read counter immediately. The subsequent session tap must be **strictly
  greater** than that baseline. A captured TERA record from the pin read is
  therefore not enough to authorize a later session tap.
- Owner self-attestation (`ATTEST_OWN`) is separate from session taps: the
  tag record is checked against the local own counter. `counter == local`
  increments (`checkSelfAttestForUpdate`), and a valid `counter == local + 1`
  repairs an interrupted prior attestation; anything else fails closed as
  rollback/tamper. The new record is signed/written and read back; the local
  counter advances only after a verified read-back. Counter overflow at
  `Long.MAX_VALUE` fails closed.
- Product gate: after pinning the peer ring, the UI requires the user to
  **attest their own ring** before a transfer can start
  (`TransferUi.ownAttestedSincePin`; set only by
  `onOwnTeraCounterUpdated` while a peer ring is pinned, reset on a new pin and
  on session start). The own tap in the session uses the then-current
  `TeraStore.ownCounter`; the peer rejects it unless it is above the peer's
  recorded baseline. This is an **app-layer** ceremony gate; the core enforces
  only the signed `meta.tera` and counter rules. A second transfer requires a
  fresh peer pin, own attestation and session.

### 3.3 Limits

TERA is device-self-signed, not issuer-signed; the tag is ordinary rewritable
NDEF with no lock bits. First contact is TOFU. The pin read still accepts equal
counters (`<` check); the strict `>` rule applies at session taps. A
simultaneous clone at the current counter can pass within the TOFU/equal-counter
window; the per-tap rule narrows stale reuse but is **not clone prevention** and
does not replace the device key. Counters live in plain app-private
SharedPreferences (`lethe_tera`); identity reset clears them (including
peer last-seen counters), which can reopen a rollback window unless the user
re-reads rings. Physical NTAG215 behaviour is untested. See §8.

## 4. Signed issuer revocation list

Source: `core/v2/Revocation.kt`, `data/RevocationStore.kt`,
`data/RingStore.kt`, `ui/LetheViewModel.kt`, `ui/SettingsScreen.kt`,
`tools/revocation.py`, `tools/issuer_cli.py`. Vectors:
`lethe_v3_vectors.json` §`revocation`.

### 4.1 Transport format

An object with **exactly** these seven top-level keys:

```json
{
  "version": 1,
  "type": "LETHE_REVOCATION_LIST_V1",
  "issuer_pub": "<64 lowercase hex>",
  "epoch": 1,
  "issued_at": 1790000600,
  "entries": [
    { "owner_id": "<32 lowercase hex>", "device_pub": "<64 lowercase hex>",
      "revoked_at": 1790000500, "reason": "lost" }
  ],
  "signature": "ed25519:<128 lowercase hex>"
}
```

- `version` = 1; `type` exactly `LETHE_REVOCATION_LIST_V1`; `issuer_pub` 32
  bytes of lowercase hex; `epoch` integer >= 1; `issued_at` integer >= 0.
- Each entry has exactly `owner_id` (16 bytes, 32 lowercase hex),
  `device_pub` (32 bytes, 64 lowercase hex), `revoked_at` (integer >= 0),
  `reason` ∈ {`lost`, `compromised`, `recovered`}.
- Entries are sorted ascending by `(device_pub hex, owner_id hex)`;
  `device_pub` values must be unique. Duplicate/unsorted entries fail closed.
- `signature` is `ed25519:` followed by exactly 128 lowercase hex characters.
- Strict parsing rejects unknown/missing fields, duplicate JSON keys,
  NaN/Infinity, trailing data, malformed escapes, wrong types, floats for
  integer fields and out-of-range values. Whitespace/formatting of the JSON
  text is free because verification re-canonicalises the unsigned map.

### 4.2 Signature and list hash

```
signed = ASCII("LETHE:REVOKE:v1") || 0x00 || UTF8(CanonicalJson(unsignedMap))
unsignedMap = { version, type, issuer_pub, epoch, issued_at, entries }
signature = Ed25519(issuer_sk, signed)
```

`issuer_pub` is inside the signed map. The transport `signature` field is
`ed25519:` + hex. `listHash = SHA-256(hex) of the canonical transport JSON`
(signature included). A list is valid only if the signature verifies under
`issuer_pub` and, when an expected issuer is supplied, `issuer_pub` equals it
(constant-time); otherwise the verifier throws `RevocationIssuerError` or
`RevocationSignatureError`. Revocation matching is by **`device_pub`**; an
`owner_id`-only query is an operator/audit convenience. A recovered ring keeps
the same `owner_id` with a fresh device key, so revoking the old device does not
revoke the replacement.

### 4.3 Update rules: epoch, rollback, fork

- `parse(data, expectedIssuerPub, previous, verify)`: when `previous` is
  supplied, the new list must have an issuer equal to the previous list and an
  epoch **strictly greater** than `previous.epoch`; otherwise it throws
  (rollback/issuer error). `verify` defaults to true.
- `checkUpdate(new, previous, expectedIssuerPub)`: verifies both lists; issuer
  must match; a **lower** epoch is a rollback rejection; the **same** epoch with
  the same `listHash` is `"identical"` (a no-op); the **same** epoch with a
  different signed list is a **fork** rejection; a higher epoch is `"newer"`.
- `merge/append` (offline signing): appends/updates entries and signs at a
  strictly higher epoch (`previous.epoch+1` by default, or an explicit epoch
  strictly greater than previous). Re-revoking an already-revoked device keeps
  the earliest `revoked_at` and updates the reason; an `owner_id` conflict for
  the same `device_pub` is rejected; entries are sorted/deduplicated. Build,
  merge and append are issuer-tool operations, not app operations.
- `RevocationStore.importList` parses/verifies under the pinned issuer, applies
  `checkUpdate`, treats identical as a no-op, writes the canonical JSON
  atomically to `noBackupFilesDir/revocations/list.json` and atomically commits
  cached epoch/hash to app-private SharedPreferences. A failed commit attempts
  rollback. `current()` re-verifies the stored list under the pinned issuer and
  checks the cached epoch/hash; a missing/corrupt/mismatched state fails closed
  (throws) rather than behaving as "no list". A missing file with no cached
  state means no list was ever imported.

### 4.4 Issuer pinning and app enforcement

- The app's expected issuer for revocation is the same pinned issuer public
  key as ring verification (`PocIssuer.publicKey` / `BuildConfig`). The release
  build pin is the separate release anchor described in §5; debug pins the
  public test key. A revocation list signed by the debug test key is not
  accepted by a release verifier anchored to the release anchor, and vice
  versa.
- The app imports a list only through Settings (paste signed JSON; fields kept
  in composition memory), verifies and stores it as above. It does not fetch a
  list over the network. `RingStore` receives a revocation predicate and checks
  at stored-ring load, ring import and ring provisioning; the ViewModel
  re-checks the peer and own ring at peer pin, extra verification pin, session
  start and transfer start. A revoked ring or corrupt revocation state blocks
  the operation and fails closed.
- Offline/opt-in limitation: only verifiers that actually hold the current
  signed list enforce it. Phones that never imported a newer list continue to
  accept old rings; no online distribution, transparency log, push or periodic
  refresh exists. The app cannot self-recover a revoked ring.

### 4.5 Recovery (offline issuer tool)

`tools/issuer_cli.py` models the offline authority: `init`, `pub`, `request`,
`provision`, `verify`, `revoke`, `verify-revocations`, `show-revocations`,
`recover`. `recover` takes the issuer key, the old ring (hex or file) or
owner id, the recovery code and a new device public key; it verifies the old
ring (issuer, owner, recovery hash), derives a new ring with the same owner and
recovery hash and the new device key, and (when requested) signs a revocation
list entry for the old device with reason `recovered`, optionally merging into
an input list with a higher epoch. Recovery requires the offline issuer key and
the recovery code; the app itself cannot recover. The user must import the new
ring and the updated signed revocation list; old phones that do not have the
new list still accept the old ring. The archived CLI test output reports
130/130 checks (including 130 revocation/recovery cases) — engineering tests,
not a formal proof. See §7 and §8.

## 5. Release trust-anchor split, hardware and biometric policy

This section is build/platform policy, not wire format. Sources:
`app/build.gradle.kts` (D-TRUSTANCHOR / D-HW / D-BIO),
`data/HardwarePolicy.kt`, `data/IdentityStore.kt`, `data/KeystoreEd25519.kt`,
`data/BiometricGate.kt`, `ui/LetheViewModel.kt`, `ui/NfcScreen.kt`.

### 5.1 Issuer trust anchors

- **Debug** (`LETHE_FACTORY_MODE=true`): compiled with the documented public
  test issuer. Seed
  `5e1f6b2a9c4d8e7f0a3b1c2d4e5f60718293a4b5c6d7e8f90123456789abcdef`
  (public test material, not a secret), public key
  `95543b1eac77561e58ce8a29290769bcc94342589cdc50acd7de7d733e8dd416`. It can
  provision rings; this is a demo/test issuer, not a production trust anchor.
- **Release** (`LETHE_FACTORY_MODE=false`): verifier-only, empty factory seed
  (no factory private seed is compiled into release), and pins a separate
  production-style issuer public anchor. Default:
  `8fe343fc426934419e3f4e739278fd2826848b227dd5400ba888190d4cb09f44`.
  The matching private key for this default anchor is not stored in the
  repository, build script, Gradle properties or APK; the default release build
  therefore cannot mint rings. To provision release-accepted rings the operator
  must generate a keypair offline, rebuild release with their own anchor, and
  keep the private key in operator custody.
- The release anchor is resolved as: Gradle property
  `letheReleaseIssuerPub` → environment `LETHE_RELEASE_ISSUER_PUB` → the default
  above. The build fails if the value is not 64 hex characters or equals the
  documented debug/test public key. Release assets still contain committed
  public v1/v2/v3 vector-fixture seeds (separate, unpinned test material); they
  are not issuer anchors.
- The build is a **split**, not a production trust chain: release is still
  signed with the debug APK signing key (POC convenience), and the operator
  default anchor has no live key. `issuer_cli.py` is an offline model, not an
  HSM; no HSM/offline custody/production rotation process is implemented.

### 5.2 Hardware-backed identity (release fail-closed)

- `HardwarePolicy` treats only AndroidKeyStore Ed25519 `KeyInfo` security
  levels `tee` or `strongbox` as hardware-backed. `software`, `wrapped-software`,
  `secure-hardware` (pre-API-31 generic value) and `unknown` are not
  hardware-backed under this policy.
- Release sets `LETHE_REQUIRE_HARDWARE_BACKED=true`. Creating a fresh identity
  requires **API 33+**, a successful AndroidKeyStore Ed25519 probe, and a
  TEE/StrongBox security level on both the probe key and the generated identity
  key. Any failure fails closed, leaves no alias/metadata, and never falls back
  to wrapped software. On **API 26–32**, release fails closed with an
  actionable message (`Hardware-backed identity required… Android 13 / API 33+`).
  Loading an existing identity also enforces the policy: a stored wrapped
  software identity or a non-TEE/StrongBox Keystore key is rejected; an older
  OS that cannot load the stored Keystore identity fails closed.
- Debug sets `LETHE_REQUIRE_HARDWARE_BACKED=false`: it may use a
  Keystore-software Ed25519 key (emulator) or the explicitly labelled
  Keystore-wrapped software fallback. Those are not hardware-backed signing
  and are not accepted by a release build.
- The per-package AES-256-GCM wrapping key is a separate AndroidKeyStore key;
  the public API used does not expose its security level, so the app does not
  claim TEE/StrongBox for it.

### 5.3 Biometric / device-credential gate (app-level)

- Release sets `LETHE_BIOMETRIC_REQUIRED=true`; debug sets it false (the debug
  gate returns `NOT_REQUIRED` so emulator automation and tests proceed).
- `BiometricGate` uses `androidx.biometric.BiometricPrompt`:
  **API 30+** `BIOMETRIC_STRONG | DEVICE_CREDENTIAL`; **API 28–29** selects
  `BIOMETRIC_STRONG` if available, otherwise `DEVICE_CREDENTIAL` (the platform
  cannot combine the two); **API 26–27** prefers `BIOMETRIC_STRONG`, falling
  back to `BIOMETRIC_WEAK` when that is the only support. `canAuthenticate`
  must report success; cancellation, lockout, missing enrolment, an inactive
  activity and all prompt errors fail closed (boolean false / `AuthResult.ok`
  false). There is no timeout or "remember for 30 s" grace.
- The product signing flows call `LetheViewModel.ensureSigningAuth` **before**
  they start a transfer (manual host/join or Wi-Fi Direct socket) and before
  `WRITE_OWN`/`ATTEST_OWN` ring signing; only after a successful prompt do they
  invoke `identity.sign`/the signing flow. If the gate fails or is cancelled,
  the transfer is refused. The check is an app-layer gate: there is no
  AndroidKeyStore `CryptoObject`, no `setUserAuthenticationRequired` on the
  identity key, and no Keystore-enforced per-signature user-auth flag. A
  modified app or direct signer call bypasses it. Fail-closed applies to the
  cooperating UI; it is not a hardware-enforced authentication boundary.
- Debug bypasses the prompt by design; it is not a release property.

### 5.4 Related release facts and limits

- `versionName = 2.0.0`, `versionCode = 3`, `minSdk = 26`, `targetSdk = 34`,
  `compileSdk = 34`; release is debug-signed. The app holds INTERNET,
  Wi-Fi/Wi-Fi-Direct-adjacent, location, NFC and biometric permissions; there
  is no server/cloud/analytics endpoint. "No network permissions" must not be
  claimed. `INTERNET` exists for the local TCP link.
- The release manifest has no `FileProvider` and no external-file VIEW/SEND
  handler (guarded by instrumentation). See §6.
- The release APK default anchor is a placeholder in the sense that it has no
  live private key; the trust-anchor split itself is real and verified, but
  this build is not a production-provisioned trust chain. Physical API 33+
  TEE/StrongBox and BiometricPrompt behaviour have not been validated on real
  hardware; the API 34 emulator reported a software identity level.

## 6. App-layer controls (not wire format)

These controls are **application-layer** policy and lifecycle behaviour. They
are not encoded in taps, envelopes or frames and do not change v2 bytes. They
are necessary to make the product flow match the claims in §6 of
`SECURITY_V2.md`.

### 6.1 One physical ring pin = one transfer (`CeremonyGrant`)

Source: `domain/CeremonyGrant.kt`, `ui/LetheViewModel.kt`,
`ui/LetheUiState.kt`. A pin is created only after the caller has verified the
peer ring issuer seal, the issuer revocation status and the TERA record, and has
a measured AOTBC input that passes the hard admission gates (the ViewModel
performs those checks in `pinPeerRingV2` before `pin`). `CeremonyGrant.pin`
also requires the AOTBC hard gates and a 105-byte TERA payload.

- State: no pin → `PINNED` → `consumeForSession` → `CONSUMED` → a new `pin` →
  `PINNED`; `clear` drops both the active pin and the consumed marker and never
  restores a usable grant. Grant ids are monotonic; re-pinning invalidates the
  older grant; `consumeForSession` is synchronized so exactly one caller wins;
  the TERA bytes are defensively copied.
- The ViewModel consumes the grant **before** a session starts
  (`consumePinnedPeerForSession`), after requiring: pin present; verified peer
  TERA counter; AOTBC hard gates (and a fresh extra measurement if the pin
  score was below 0.70 and the extra round is required); the **own-ring
  attestation gate**; peer and own ring not revoked. It then clears the whole
  UI ceremony (`withCeremonyConsumed()` resets ring, TERA, AOTBC and pin
  fields and sets `pinConsumed`). A failed, cancelled, discarded or
  authentication-refused attempt burns the pin; starting again needs a fresh
  physical NFC read and a new own-ring attestation. Failure/cancel paths clear
  the grant and session pin.
- The session's own tap still carries a signed per-tap TERA proof (§3); the
  one-pin rule and the own-attestation gate are enforced by this app state plus
  the core counter checks. Tests: `CeremonyGrantTest` (11),
  `OneCeremonyPerTransferInstrumentationTest` (2, including the own-attestation
  gate and cancel/failure/re-pin paths), `UiStateTest` (with
  `withCeremonyConsumed`), `RealSessionHardeningTest`.

### 6.2 One session per channel/object (`RealSessionV2.used`, `SingleUseChannels`)

`RealSessionV2.beginSession` atomically claims the session object with an
`AtomicBoolean` and claims the `FrameChannel` in the process-wide
`SingleUseChannels` weak table. A second run on the same object or a session on
a connection that already carried one fails before any protocol bytes are
written. Claims are never released; a new transfer needs a new connection, a
new session object and a fresh ring pin. A closed/unreferenced channel can be
garbage-collected (weak keys). This is stronger than one pin per file: the
signed tap exchange, derived keys and the flight all belong to one file.
`RealSessionHardeningTest` covers a second transfer over the same session
object/connection and replay; `OneCeremonyPerTransferInstrumentationTest`
covers the user-visible pin lifecycle at the ViewModel layer.

### 6.3 In-app-only viewer and cache lifecycle

- `MainActivity`/`LetheRoot`/`InAppViewer`: a successful view writes plaintext
  atomically to `cache/opened/<packageId>/<safeName>`. The UI offers **View in
  Lethe**, not an external viewer. `InAppViewer` renders text, images, PDF
  (`PdfRenderer`), audio (`MediaPlayer`), video (`VideoView`) and a bounded hex
  dump for other types. There is **no WebView, share sheet, export or external
  Intent**; text is not selectable (no clipboard copy-out). The viewer resolves
  a path only if it is a regular file directly under
  `cache/opened/<packageId>/` after canonical-path checks (rejects `..`,
  symlinks and paths outside that directory).
- Closing the viewer (close button, system back, or leaving the package)
  clears the viewer/open state and deletes `cache/opened/<packageId>`
  (`VaultStoreV2.clearOpenedPackage`). Clearing the whole decrypted cache
  (`clearOpenedCache`) removes `opened/`, `stage/`, `lethe-verify/` and
  `transfer-verify/`; it runs at app start, lock/duress, package delete, vault
  clear, CoRDe setup/disable and Settings "Clear decrypted cache". CoRDe duress
  clears the opened cache before auto-opening the reserved package so it does
  not delete the reserved plaintext it is about to show. The cache is
  **not** cleared on backgrounding while the viewer is open; that is a
  documented residual. Already-viewed plaintext can be photographed or copied
  by a person; no viewer can prevent that.
- The manifest contains **no `FileProvider`** and no `res/xml/file_paths.xml`;
  `openDecryptedWith` and the external-copy path were removed.
  `VaultInAppOnlyTest` asserts no FileProvider authority and that LETHE is not
  an `ACTION_VIEW`/`ACTION_SEND` handler for external files.
  `VaultCoRDeIntegrationTest.clearOpenedPackageDeletesOnlyThatPackagesPlaintextCache`
  covers per-package cache deletion; `VaultV2IntegrationTest` covers full cache
  clearing. There is no full Compose runtime test of every viewer media
  renderer or malformed media (see §8); that is an honest test gap.
- CoRDe auto-open: after a **confirmed** destruction of every non-reserved
  KeySlot (`destroyAllExceptDecoy`), the reserved package is viewed through the
  ordinary policy/KeySlot/GCM path and the resulting `ViewOutcomeV2` is shown in
  `InAppViewer` (it consumes a view and is subject to the package's own
  policy; if the reserved package cannot be opened, no real package data is
  shown and the failure is generic). The reserved package is validated at lock
  setup (`validateDecoyPackage`) so it is immediately openable without
  consuming a view. This is a procedural duress path, not an undetectable one
  (see §7 and `SECURITY_V2.md`).
- `FLAG_SECURE`: `MainActivity.onCreate` calls
  `window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)`; screenshots and
  screen recording are blocked on the activity window.
  `SecureWindowInstrumentationTest.mainActivitySetsFlagSecure` asserts the
  flag. The app still cannot stop a camera photographing the screen.

### 6.4 Pre-accept GCM verification, early key/ephemeral wipe, and replay

- Before an ACK/receipt is sent, the receiver verifies size, integrity hash,
  manifest MAC, envelope signature, pinned sender key, recipient binding,
  session and policy, and then calls `TransferV3.verifyStaged` (or
  `TransferV2.verifyStaged` for the v2 schedule), which derives every chunk key
  and checks every GCM tag against the exact AAD while writing to a discard
  sink. A malformed/tampered flight cannot be accepted into a one-view package:
  on failure the staged ciphertext is deleted and no receipt is sent. The
  sender verifies the receipt MAC (v3 directional receipt) before reporting
  success.
- Early wipe: X25519 ephemerals and shared secrets are wiped in `finally` on
  success/failure; a pending extra round holds its ephemeral only in
  `PendingExtraState` and `abortHandshake()` clears and wipes it on every
  failure/cancel path; `completeExtraHandshake` wipes the pending ephemeral in
  `finally`; the v3 master is wiped after deriving `chainRoot`/manifest/receipt
  keys; `FskeRatchetV3` wipes chunk keys and chain states; `SealedKeySlotStore`
  wipes loader/persist copies; sender-side and receiver-side session objects
  wipe `keys`/`v3Keys` in `finally`. These are best-effort JVM wipes, not a
  memory-safety guarantee (GC/JIT/crash copies remain out of scope).
- Replay hardening (shared by v2/v3 in this tree): a timestamped nonce map
  (`nonceHex @ firstSeenSeconds`), pruned only after `TP_WINDOW = 60` s,
  capacity `REPLAY_CAPACITY = 4096`; a full cache of fresh nonces fails closed
  instead of evicting a live nonce. The extra round has the same window/cap for
  `extra_nonce`. A legacy plain-nonce snapshot is accepted with an implicit
  `now` timestamp. Corrupt persisted state fails closed. Persistence is wired
  through `ReplayStore`; a failed persistence commit is logged and does not mask
  the handshake result (a disclosed availability/replay-window limit).

### 6.5 UI disclosure

The main UI no longer carries stale developer notes. Settings has a concise
**Security & limits** card (ordinary Settings, not Developer mode) stating:
research build / not formally verified; AOTBC is device-reported tap telemetry
and not a relay/distance proof; TERA detects stale/replayed copies at the next
check but does not prevent a simultaneous clone; the v3 ratchet keeps a chain
root in the key slot for multi-view packages and compromise before the final
view exposes all chunks; the not-before time lock is an app-enforced view gate
and the receiver's key slot already holds the key; the vault lock is a
procedural duress lock and the primary PIN opens the real vault; physical
NFC/Wi-Fi Direct/TEE/StrongBox/biometrics are not hardware-validated and the
release APK is debug-signed; erasure is key destruction in a cooperating
runtime, not NAND sanitisation, and plaintext on screen can still be
photographed. The app's "About & links" card states that there are no accounts,
cloud or analytics and that the network permission is used only for the direct
phone-to-phone link. Screenshots/recording are blocked only while
`FLAG_SECURE` is actually set (tested in the current tree).

## 7. Vectors, tests and evidence

All items below are engineering evidence (deterministic tests/vectors), not
proofs and not hardware validation.

### 7.1 Reference vectors

| Bundle | Size | SHA-256 | Checks |
|---|---|---|---|
| v2 `tools/vectors/lethe_v2_vectors.json` | 816,305 B | `4e109aa6156e6f3133a962836d48890d87c43d651331a6c86c1a743079c053ea` | Python v2 **33/33** (`v2-python-output.txt`) |
| v3 `tools/vectors/lethe_v3_vectors.json` | 839,547 B | `97436a83ea42f1cc0b5156b0eb16a77aa2e7975ecf53d74b4c4a9a6243f44e06` | Python v3 **10/10** (`final-v3-python-output.txt`) |

The v2 bundle is byte-identical in `tools/vectors/`, `app/src/main/assets/` and
`app/src/test/resources/`, and its hash is unchanged by v3. The v3 bundle is
likewise mirrored in those three locations. `V3SelfTestTest` asserts the v2
vector hash is unchanged and the v3 hash is deterministic; the v3 Python output
lists schema/copies/v2-hash preservation, v3 identities/rings, ratchet schedule
and chain continuity/direction separation, flight frames/AAD/MACs, flight
open/verify/negatives, envelope schedule compatibility, timestamped replay
window, per-tap TERA binding/monotonic/pin negatives, AOTBC extra-round/key
binding/stripping negatives, and revocation vector/signature/update policy
(10 groups). `lethe_v3_vectors.json` contains sections `schema`, `schedule`,
`session`, `flight`, `v3_taps`, `aotbc_extra`, `revocation`, `pccp`,
`identities`, `rings`, `test_issuer`.

### 7.2 JVM and instrumentation

Current verified run (2027-01-02): **164/164 JVM tests, 17 suites**
(`app/build/test-results/testDebugUnitTest`, XML timestamp
`2027-01-02T10:35:03Z`); **68/68 instrumentation tests, 14 classes** on
`lethe_api34(AVD) - 14` (API 34 emulator, XML timestamp
`2027-01-02T10:36:48Z`; 0 failures/errors/skipped). The earlier audit snapshot
was 163/65; an earlier run quoted 66 instrumentation, which predates the two
`OneCeremonyPerTransferInstrumentationTest` cases and is superseded by the
68-test run. Lint: **0 errors, 14 warnings** (`final-lint.txt`). The archived
offline revocation/recovery CLI tests report **130/130**
(`final-revocation-test-output.txt`). APK sizes/hashes are owned by
`STATUS.md`/`TESTING.md` and `docs/test-results/`; this addendum does not
freeze them.

The JVM suites (17): `CeremonyGrantTest` 11, `CoreProtocolTest` 5,
`DataV2Test` 7, `HardwarePolicyTest` 7, `RealSessionHardeningTest` 4,
`RealSessionTest` 4, `RealSessionV2Test` 11, `RealSessionV3ExtraTeraTest` 11,
`ReplayHardeningTest` 4, `RevocationV3Test` 7, `TeraTapBindingTest` 6,
`UiStateTest` 6, `V2ProtocolTest` 61, `V2SelfTestTest` 3, `V3ExtraTeraTest` 6,
`V3ProtocolTest` 9, `V3SelfTestTest` 2. The instrumentation classes (14):
`HardwarePolicyInstrumentationTest` 4, `KeystoreIntegrationTest` 4,
`OneCeremonyPerTransferInstrumentationTest` 2, `ReplayStoreInstrumentationTest`
3, `RevocationStoreInstrumentationTest` 4,
`SecureWindowInstrumentationTest` 1, `TwoPhoneLoopbackTest` 1,
`TwoPhoneLoopbackV2Test` 1, `V2DataInstrumentationTest` 8,
`VaultCoRDeIntegrationTest` 6, `VaultInAppOnlyTest` 2,
`VaultIntegrationTest` 11, `VaultV2IntegrationTest` 16,
`VaultV3IntegrationTest` 5.

v3-specific JVM coverage: `V3ProtocolTest` (schedule/chain continuity,
per-chunk wipe, state-from-chainRoot multi-view, v2/v3 cross-confusion,
direction separation, all-size round-trips incl. empty, bounds);
`V3ExtraTeraTest` (threshold/no-extra keys, weak Tap1/Tap2/both, retry then
fail-closed at max rounds, hard-gate immediate failure, tampered
signature/ring/hash/stale/challenge/label/round, stripping breaks keys/MACs);
`RealSessionV3ExtraTeraTest` (signed extra in real sessions both directions,
both weak with two extras, tampered challenge/signature, no extra AOTBC
fail-closed, TERA pin/monotonic counters, incomplete TERA identity);
`TeraTapBindingTest` (meta.tera emit/require, tamper/mismatch, commit only
after all gates, pinned baseline/callback, own counter sync);
`RevocationV3Test` (parse/verify/canonicalize, strict parser corners, tampered
content/signature, rollback, wrong issuer, fork, schema/order errors);
`V3SelfTestTest`; `RealSessionHardeningTest`; `ReplayHardeningTest`.
Instrumentation covers v3 vault/ratchet views (create/ingest/multi-view/erase,
schedule mismatch/tamper, legacy v2 ingest), CoRDe validate/preserve/auto-open,
per-package cache deletion, one-pin-per-transfer including own attestation gate
and cancel/failure, the `FLAG_SECURE` assertion, manifest no-FileProvider/no
external handler, revocation store, replay store, hardware policy and the
loopback sessions.

### 7.3 Not covered

No physical NFC/NTAG215/TERA/AOTBC/Wi-Fi Direct/StrongBox/TEE/BiometricPrompt
run is archived; the emulator has no NFC and the loopback tests are one emulator
over TCP. There is no runtime Compose test of every `InAppViewer` media
renderer or malformed media, no full Compose test of viewer-close cache deletion
(the cache helper is instrumentation-tested), no Tamarin machine-checked proof,
no statistical/relay experiment and no user study. See §8 and
`HARDWARE_TEST_GUIDE.md`.

## 8. What v3 does not provide (residual limits)

1. **No formal verification.** No Tamarin lemma/`output.txt`, no game-based
   definitions/reductions, no proofs. Deterministic tests/vectors are
   engineering evidence only.
2. **No hardware validation.** NTAG215 ring+TERA write/read/attest/rollback,
   accelerometer AOTBC, physical NFC, Wi-Fi Direct group formation/two-phone
   transfer, StrongBox/TEE, BiometricPrompt and a real release build have not
   been exercised on hardware. The emulator reported `software` identity.
3. **AOTBC remains device-reported.** Hard gates and the signed extra round are
   real checks on signed inputs; the sender chooses the inputs, the receiver
   only recomputes; weights/threshold are uncalibrated. Not relay/distance
   proof; not an admission security control; the extra round is liveness/
   freshness/transcript binding only.
4. **TERA is rollback evidence, not clone prevention.** Device-self-signed;
   TOFU first contact; equal counters accepted at pin read (strict `>` only at
   session taps); simultaneous clone at the current counter can pass; rewritable
   NDEF, plain SharedPreferences counters; identity reset clears counters; not
   issuer-signed.
5. **chainRoot / multi-view tradeoff.** v3 persists `chainRoot` in the KeySlot
   for multi-view packages; compromise before the final view exposes all chunks
   and enables manifest-MAC forgery for that package. It is not unrestricted
   forward secrecy. Per-chunk forward secrecy in a single pass does not change
   that.
6. **Time-lock is app-enforced.** `not_before` is checked at view time by the
   cooperating app; the receiver's KeySlot already holds the key; a modified
   runtime or clock bypasses it. Not cryptographic timed-release.
7. **CoRDe is procedural.** Auto-opening the reserved package into the in-app
   viewer after confirmed destruction does not make the duress path
   undetectable: the primary PIN opens the real vault, no coercion study
   exists, deletion is non-atomic, the decoy exemption uses unsigned `meta.id`,
   and static copy/logs/Dev surfaces have limits.
8. **Revocation is offline/opt-in.** Only verifiers that imported the current
   signed list enforce it; un-updated phones accept old rings; the app cannot
   self-recover; recovery needs the offline issuer key + recovery code; no
   transparency log/refresh.
9. **Release trust chain and issuer.** The default release anchor has no live
   private key, so release provisioning requires an operator key pair and
   rebuild; release assets contain public vector-fixture seeds; release is
   debug-signed; no HSM/custody/rotation process. The debug factory seed is
   public test material. This is a split, not a production trust anchor.
10. **Hardware/biometric policy is app-level.** Release requires TEE/StrongBox
    Ed25519 and API 33+ (API 26–32 fail closed), and a biometric/device-credential
    prompt before product signing flows, but the biometric gate is not a
    Keystore `CryptoObject`/user-auth-bound key and can be bypassed by a modified
    app; debug allows software/wrapped identities and bypasses the prompt.
11. **Erasure is cooperating-runtime key destruction.** No NIST SP 800-88 /
    physical NAND sanitisation; the slot overwrite is a 64-byte prefix then
    unlink; filesystem journals/NAND/backups are out of scope; plaintext already
    viewed can be photographed or copied; the decrypted cache copy is removed on
    viewer close/leave/lock/duress/delete/clear/app start/Settings but not on
    backgrounding while the viewer is open.
12. **Unsigned app-private `meta.json`** still carries display/peer-binding
    metadata; local tamper requires app compromise (out of scope). Multi-policy
    additional recipients remain carried/signed but the product session key is
    tied to the pinned peer; no per-recipient key wrap; `"*"` + concrete label is
    label-only.
13. **Classical primitives only.** Ed25519/X25519/HKDF-SHA256/HMAC/AES-256-GCM;
    no post-quantum hybrid. No energy/side-channel/performance baselines, no
    independent third-party review, no user study. All audits/reviews are
    internal same-model AI-assisted.
14. **Link/transport:** plain TCP or Wi-Fi Direct with no TLS; identity comes
    from rings, signed taps/envelope and pinned keys, not from the transport.
    HELLO/READY and FLIGHT_META hints are unauthenticated; DoS/clock skew and
    physical relay are outside the guarantee.

## 9. Primary code map

| Area | Files |
|---|---|
| v3 constants and key schedule | `core/v2/FskeRatchetV3.kt` (`V3`, `SessionKeysV3`, `KeysV3`, `FskeRatchetV3`, `TransferV3`) |
| AOTBC gates / extra round | `core/v2/V2.kt` (`AotbcInput`), `core/v2/V3Extra.kt` (`TapExtraV3`, `TapCodecV3Extra`, `ExtraChallengeV3`), `core/v2/HandshakeV2.kt` (`receiveTapV3`, `completeHandshakeV3`, `receiveExtra`, `createExtra`, `completeExtraHandshake`, `abortHandshake`) |
| taps / TERA / meta | `core/v2/TapV2.kt`, `core/v2/TeraV2.kt`, `core/v2/HandshakeV2.kt` (`audit`, `commitTera`) |
| envelope / schedule | `core/v2/PolicyV2.kt` (`EnvelopeV2.schedule`, `checkManifestMac`), `data/VaultStoreV2.kt` (create/ingest/view/list/validate schedule binding) |
| revocation | `core/v2/Revocation.kt`, `data/RevocationStore.kt`, `data/RingStore.kt`, `tools/revocation.py`, `tools/issuer_cli.py` |
| trust / hardware / biometric | `app/build.gradle.kts`, `data/HardwarePolicy.kt`, `data/IdentityStore.kt`, `data/KeystoreEd25519.kt`, `data/BiometricGate.kt`, `ui/LetheViewModel.kt`, `ui/NfcScreen.kt` |
| app ceremony/viewer | `domain/CeremonyGrant.kt`, `ui/LetheViewModel.kt`, `ui/LetheUiState.kt`, `link/RealSessionV2.kt`, `link/FrameChannel.kt` (`SingleUseChannels`), `ui/InAppViewer.kt`, `ui/LetheRoot.kt`, `ui/OpenOutcome.kt`, `MainActivity.kt`, `AndroidManifest.xml` |
| evidence | `docs/test-results/`, `tools/vectors/lethe_v2_vectors.json`, `tools/vectors/lethe_v3_vectors.json`, `tools/check_v2_reference.py`, `tools/check_v3_reference.py`, `tools/test_revocation.py` |

## 10. Normative summary (MUST/SHOULD)

- v3 devices **MUST** use `fske_ratchet_v3` only when the signed envelope says
  so, **MUST** reject unsupported schedules, **MUST** require `meta.tera` on
  v3 taps, **MUST** fail closed on missing/malformed/inconsistent AOTBC and
  TERA fields, **MUST** require the signed extra round before deriving keys
  when a valid score is below 0.70, and **MUST** bind the extra transcript hash
  into `LETHE:v3:master || extraHash`. A v3 device **MUST NOT** accept a
  stripped extra round or a v2-frame flight under a v3 envelope.
- Implementations **MUST** keep `chainRoot` out of memory after the final view
  and **MUST NOT** claim unrestricted forward secrecy while the slot retains
  `chainRoot`.
- Revocation **MUST** be verified under the pinned issuer, **MUST** reject
  lower epochs and same-epoch forks, and **MUST** treat corrupt stored state as
  fail-closed. Distribution is offline and opt-in; **MUST NOT** be described as
  online/global revocation.
- Release builds **MUST** use the separate release anchor (never the debug test
  public key), **MUST** fail closed on API 26–32 or non-TEE/StrongBox identity
  in release, and **MUST NOT** compile the factory seed. The biometric gate is
  app-layer and **MUST NOT** be described as Keystore-enforced.
- App-layer controls in §6 **MUST** be described as app-layer, not as wire
  protocol: one pin per transfer, one session per channel, in-app-only viewer,
  cache clearing on viewer close, `FLAG_SECURE`, pre-accept GCM verification,
  early wipe. None of them changes v2 bytes.

*End of PROTOCOL_V3.md. v2 wire/vectors remain authoritative for v2; this
addendum is normative only for the v3 additions above.*
