> **v3 addendum and current-tree note (2027-01-02).** This document remains the
> normative specification for the **v2 wire, v2 key schedule, v2 frames and
> the v2 vectors**; those bytes are unchanged. The current product flow is
> **v2/v3**: v3 adds `fske_ratchet_v3` (a one-way per-chunk ratchet that keeps
> a `chainRoot` in the KeySlot for multi-view), the signed AOTBC extra
> verification round bound into `LETHE:v3:master || extraHash`, per-tap signed
> TERA binding in `meta.tera` (v3 taps require it), the signed issuer
> revocation list, the release issuer-anchor split and release
> TEE/StrongBox + app-level biometric policy, plus app-layer one-pin/
> one-session/in-app-viewer/`FLAG_SECURE` controls. Those additions are
> specified normatively in [PROTOCOL_V3.md](PROTOCOL_V3.md). Current evidence:
> **164/164 JVM (17 suites), 68/68 instrumentation (14 classes) on API 34
> emulator, lint 0 errors/14 warnings, Python v2 33/33, v3 10/10, archived
> revocation 130/130**; v2 vectors SHA-256 `4e109aa6…c053ea`, v3
> `97436a83…f44e06`. **No formal proof and no hardware validation.** The
> historical audit notes retained below are labelled; where this document
> describes the v2 baseline (e.g. no ratchet, TERA not in the tap, CoRDe not
> auto-opening, plaintext cache persisting), that is v2-era text and is
> superseded for the current product by PROTOCOL_V3.md and STATUS/TESTING.

# LETHE v2 — Normative Protocol Specification

Status: **normative implementation target** for the Android app in `android/`.
This is a **versioned protocol bump** (v1 wire formats are preserved in
`core/` and the original vector harness; the product flow uses v2).

All integers are big-endian unless stated. `LP(x) = BE32(len(x)) || x`.
`ASCII(s)` is UTF-8/ASCII bytes with no terminator. `concat` is byte
concatenation. `SHA256`, `HMAC-SHA256`, `HKDF-SHA256`, `Ed25519`, `X25519`,
`AES-256-GCM` are the standard primitives (BouncyCastle/JCE). `PythonJson`
means compact, sorted-key, ASCII-escaped JSON exactly like CPython
`json.dumps(obj, sort_keys=True, separators=(",", ":"), ensure_ascii=True)`.

Domain strings (exact bytes):

| Name | Bytes |
|---|---|
| TAP | `LETHE-TAP-v2` |
| RESPONSE | `LETHE-RESPONSE-v2` |
| MASTER | `LETHE:v2:master` |
| MANIFEST | `LETHE:v2:manifest` |
| RECEIPT | `LETHE:v2:receipt` |
| FSKE | `LETHE:v2:FSKE` |
| AAD | `LETHE:v2:AAD` |
| POLICY | `LETHE:v2:policy` |
| PCCP | `LETHE:PCCP:v2` |
| TERA | `LETHE:TERA:v2` |
| TERA_MIME | `application/vnd.lethe.tera` |
| RING_MIME | `application/vnd.lethe.ring` |

`PROTOCOL_VERSION = 2`. `AOTBC_MIN = 0.7`. `TP_WINDOW = 60` seconds.
`CHUNK = 65536` bytes. `GCM_NONCE = 12`, `GCM_TAG = 16`.

## 1. Device identity and ring (unchanged 128 B)

Ed25519 identity; 16-byte UUID owner id; ring image is the v1 128-byte layout:

```
owner_id(16) || device_pub(32) || recovery_hash(16) || issuer_sig(64)
issuer_sig = Ed25519(issuer_sk, owner_id || device_pub || recovery_hash)
```

NTAG215 user memory 504 bytes. Ring is public data. Cloning the ring bytes
never yields the device private key.

### 1.1 Factory issuer split

- Verifier builds pin the 32-byte issuer public key only.
- Factory builds (`BuildConfig.LETHE_FACTORY_MODE = true`) additionally hold
  a factory-test issuer seed so one test phone can provision rings for the
  other. Debug builds are factory-enabled; release builds are verifier-only
  and only accept ring images already provisioned by the matching factory.
- `android/tools/issuer_cli.py` is the offline factory tool: `init` generates
  an issuer keypair; `provision` signs a device provisioning request into a
  128-byte ring image. Production generates a fresh issuer keypair offline
  and ships only its public key in the verifier build.
- Test issuer seed (debug factory only, NOT a production secret; documented
  test material, public in the repo/test files):
  `5e1f6b2a9c4d8e7f0a3b1c2d4e5f60718293a4b5c6d7e8f90123456789abcdef`
  public key:
  `95543b1eac77561e58ce8a29290769bcc94342589cdc50acd7de7d733e8dd416`
- **Trust-anchor caveat (current tree; the historical audit wording is
  superseded):** debug and release no longer pin the same key. Debug pins the
  documented public test key (`95543b1e…e8dd416`) derived from the public test
  seed, so anyone can mint rings the **debug** app accepts; debug is a demo
  issuer. Release is verifier-only, compiles no factory seed, and pins a
  **separate** anchor (default `8fe343fc…4cb09f44`; override via
  `-PletheReleaseIssuerPub=` or `LETHE_RELEASE_ISSUER_PUB=`; a build guard
  rejects malformed values and the debug test key). The default release anchor
  has no live private key in the repository, build script or APK, so release
  provisioning requires an operator key pair and a rebuild. Release assets
  still contain committed public v1/v2/v3 vector-fixture seeds (separate,
  unpinned). The split is real, but it is **not a production trust anchor**:
  release is debug-signed, no HSM/offline custody/rotation exists, and the
  release defaults cannot mint rings. See PROTOCOL_V3.md §5.
- Cross-language vector fixture issuer (separate test-only key embedded only in
  `lethe_v2_vectors.json`, never in `BuildConfig` and never accepted by the
  pinned verifier issuer): seed
  `8df43a263d7e2b71538b3819041e9dd74930b595aba24406901355e03f7060e2`,
  public key
  `98e5a656bd340e693042c15fc61593c931e2cf3c1f910b275a2e20b1f90c8642`.

## 2. Tap transcript v2

Transport JSON (field order irrelevant, not signed as a whole):

```json
{
  "version": 2,
  "tag": "tap1" | "tap2",
  "sender_id": "<label>",
  "ring": "<base64 of 128-byte ring>",
  "eph_pub": "<base64 32>",
  "nonce": "<base64 16>",
  "challenge": "<base64 32>",
  "meta": {
    "sender": "<label>",
    "receiver": "<label>",
    "session": "<32 lowercase hex chars = 16 random bytes>",
    "ts": 1790000000,
    "trust_score": 1.0,
    "aotbc": {
      "tap_ms": 420.0,
      "motion_var": 0.02,
      "retries": 0,
      "attestation": true
    }
  },
  "signature": "<base64 64>",
  "response": null | "<base64 64>"
}
```

`meta.aotbc` is **mandatory** in v2 (removed optional/legacy path): strict
decode rejects any tap without a well-formed `aotbc` object, and the gate
recomputes the score and requires it to match `trust_score` (which must be in
`[0,1]`). Hardware flows measure it; self-tests supply an explicit
`AotbcInput`.

Canonical signed bytes (`canonV2`):

```
canonV2(M) =
  ASCII("LETHE-TAP-v2") || 0x00 ||
  LP(UTF8(tag)) ||
  LP(UTF8(sender_id)) ||
  ring(128) ||
  eph_pub(32) ||
  nonce(16) ||
  challenge(32) ||
  LP(UTF8(PythonJson(meta))) ||
  (response(64) if response is not null else nothing)
```

`signature = Ed25519(device_sk, canonV2(M))`; verifier checks under
`ring.device_pub`. `signature` is 64 bytes. `version` must be `2`.
Strict decode rejects unknown tags, wrong lengths, non-finite trust score,
non-integer ts, malformed session hex, tap1 with response, tap2 without
response. `meta.sender == sender_id`; `meta.receiver` equals the addressed
device label.

### 2.1 Challenge response v2 (full-transcript binding)

```
tap1Hash32 = SHA256(canonV2(tap1))
responseCanon =
  ASCII("LETHE-RESPONSE-v2") || 0x00 ||
  tap1Hash32(32) ||
  challenge(32) ||
  LP(UTF8(receiver_id)) ||
  receiver_ring(128) ||
  LP(UTF8(session_hex))
response = Ed25519(receiver_device_sk, responseCanon)   // 64 bytes
```

Tap2 carries `response`. Sender verifies with `tap2.ring.device_pub`,
`receiver_id = tap2.sender_id`, original `tap1` hash, original challenge,
`session_hex`.

### 2.2 Admission heuristic and AOTBC formula (sender-reported, not a security control)

```
clamp(x,a,b) = min(max(x,a),b)
s_dur = 1.0 if 80 <= tap_ms <= 1500
        else max(0.0, 1.0 - dist(tap_ms, [80,1500]) / 3000.0)
s_mot = 1.0 / (1.0 + 4.0 * motion_var)      // motion_var >= 0 (m/s^2)^2 variance
s_ret = max(0.0, 1.0 - 0.15 * retries)      // retries >= 0 integer
s_att = 1.0 if attestation else 0.0
score = round3(0.20*s_dur + 0.20*s_mot + 0.20*s_ret + 0.40*s_att)
round3(x) = floor(x*1000.0 + 0.5) / 1000.0
```

Decode/audit validate `meta.aotbc` types/ranges (finite `tap_ms >= 0`,
`motion_var >= 0`, integer `retries >= 0`, boolean `attestation`), require
`trust_score` finite and in `[0,1]`, recompute `score`, and require
`abs(score - trust_score) < 0.0005`. A missing or inconsistent `aotbc` object
is rejected fail-closed. Current-tree admission **hard gates** additionally
reject `attestation != true`, `tap_ms` outside `[50,5000]`, `motion_var`
outside `[0,0.5]`, or `retries` outside `[0,3]` before the score is used
(these are implementation hardening on top of the v2 baseline). A **valid-gate**
score below 0.70 no longer fails immediately in the shared v2/v3 state machine:
it marks the session `extraRequired` and requires the signed v3 extra round
(PROTOCOL_V3.md §2) before keys are derived; the legacy `receiveTap`/
`completeHandshake` wrappers throw "fail-closed until verified" on that path,
so an implementation that does not support the extra round still fails closed.
Score is **never** an HKDF input by itself; only the completed extra transcript
hash is bound into the master (v3). The 0.7 threshold, hard gates and extra
round remain heuristic admission controls.

**Honest limit (audit):** the four inputs are measured and signed by the
sender being admitted; the receiver only recomputes the formula consistency
against those self-reported numbers and never compares them with its own
measurement. A peer holding its own device key can sign fabricated passing
values, `attestation` is not bound to TERA in core, and the weights/threshold
are arbitrary and uncalibrated (one bad component can still pass). This is a
sender-reported heuristic / telemetry field, **not** a relay-distance or
physical-tap security control. The historical "core defaults to a passing
`DEFAULT_AOTBC`" issue is fixed in the current tree (callers must pass an
`AotbcInput`); the current v3 taps also carry `meta.tera` in the same signed
meta, but that does not authenticate the AOTBC physical measurement. The
extra round is liveness/freshness/transcript binding only.

Audit order: issuer seal -> tap device signature -> freshness `abs(now - ts)
<= 60` -> timestamped replay cache (60 s window, 4096 fail-closed; the old
128-FIFO text is historical) -> addressing/sender labels -> AOTBC hard gates
and score consistency -> TERA record/counter checks (v3) -> replay capacity
-> remember nonce. Challenge-response is checked in completeHandshake; a valid
weak score returns `extraRequired` instead of keys. A full replay cache fails
closed. The extra round has its own 60 s/4096 nonce cache.

## 3. Key schedule v2

```
shared      = X25519(eph_priv, peer_eph_pub)        // reject zero peer/shared
sessionId16 = meta.session bytes (16)
masterKey   = HKDF-SHA256(ikm=shared, salt=sessionId16,
              info=ASCII("LETHE:v2:master"), L=32)
manifestKey = HKDF-SHA256(ikm=masterKey, salt=sessionId16,
              info=ASCII("LETHE:v2:manifest"), L=32)
receiptKey  = HKDF-SHA256(ikm=masterKey, salt=sessionId16,
              info=ASCII("LETHE:v2:receipt"), L=32)
```

Per-chunk key derived with the `LETHE:v2:FSKE` domain string (`totalChunks` =
number of chunks, `i` = 0-based). The wire domain string is unchanged for
byte compatibility:

```
chunkKey_i = HKDF-SHA256(ikm=masterKey, salt=sessionId16,
             info=ASCII("LETHE:v2:FSKE") || BE32(i) || BE32(totalChunks), L=32)
```

**Naming correction (audit):** this is a deterministic per-chunk HKDF key
schedule, **not "Forward-Secure Key Evolution" and not forward-secret**. There
is no ratchet or key-evolution state. The sender derives chunk keys in order
and wipes each after use; the receiver re-derives each index from `masterKey`.
The sender retains `masterKey` through the flight and the receiver stores the
wrapped `masterKey` in its per-package KeySlot until the package is erased
(not wiped after the flight). Compromise of `masterKey` (or KeySlot + wrapping
key) derives every chunk, manifest and receipt key and decrypts the whole
file. **For the v2 schedule this remains true.** The v3 addendum
(PROTOCOL_V3.md §1) adds a one-way per-chunk ratchet under a separate signed
schedule, but it retains `chainRoot` in the KeySlot for multi-view, so it is
not unrestricted forward secrecy either. The v2 schedule remains selectable
(`schedule` absent) and is not upgraded in place.

`shared` and all derived keys are wiped after use (best-effort).

## 4. Sealed flight v2 (per-chunk HKDF subkeys + AEAD context + authenticated manifest)

Chunk count `totalChunks = ceil(plaintextBytes / 65536)`; empty file => 0
frames. Frame (v2):

```
frame_i = 0x02 || nonce_i(12) || BE32(len(sealed_i)) || sealed_i
sealed_i = AES-256-GCM(chunkKey_i, nonce_i, plaintext_i, AAD_i)  // ct||tag16
nonce_i = sessionId16[0..3] || BE32(i) || BE32(0)                 // 4+4+4=12
```

AAD (`AAD_i`, exact bytes):

```
AAD_i =
  ASCII("LETHE:v2:AAD") ||
  sessionId16 ||
  sender_pub(32) ||
  receiver_pub(32) ||
  policyDigest32 ||
  filenameHash32 ||
  BE32(i) ||
  BE32(totalChunks)

filenameHash32 = SHA256(UTF8(filename))
```

`filename` is the envelope filename (e.g. `report.pdf.enc`).
`sender_pub` = sender ring device key; `receiver_pub` = receiver ring device
key. `policyDigest` defined in §5. Plaintext chunk max 65536; all chunks
except the last must decrypt to exactly 65536 bytes; the last to 1..65536.
Exact `totalChunks` frames must be consumed; trailing bytes reject.

Ciphertext digest / manifest:

```
ciphertextDigest32 = SHA256(concatenation of all frame bytes)
manifestMacHex = HEX(HMAC-SHA256(
   manifestKey,
   ASCII("LETHE:v2:manifest") || sessionId16 ||
   BE64(ciphertextSize) || BE32(totalChunks) || ciphertextDigest32))
```

`ciphertextSize` = total frame bytes. Receiver verifies digest and MAC before
releasing plaintext, and verifies every GCM tag (pre-accept verification pass
uses a discard sink; it does not persist plaintext).

Receipt ACK (`receiptKey`):

```
macHex = HEX(HMAC-SHA256(receiptKey,
   ASCII("LETHE:v2:receipt") || sessionId16 ||
   UTF8(manifestMacHex) || BE64(ciphertextSize)))
```

The v3 addendum defines different frames/AAD/domains (frame `0x03`, 168-byte
AAD, `LETHE:v3:manifest`/`receipt`, `chainRoot` schedule); see PROTOCOL_V3.md
§1. A v3 package is never opened with the v2 formulas and vice versa.

## 5. PCCP v2 envelope (policy binding, time lock, multi-policy)

Policy object (`PolicyV2`):

```json
{
  "max_views": 1,
  "not_before": null,
  "expires_at": null,
  "recipient": "bravo",
  "recipient_pub": "<64 lowercase hex ed25519 device pub>" | "*",
  "destruction": "cryptographic_erasure",
  "note": ""
}
```

- `max_views` integer >= 1.
- `not_before` integer Unix seconds or null (policy-enforced view-time gate:
  deny if `now < not_before`). This is **not cryptographic time-lock**: the
  receiver already holds the wrapped `masterKey` in its KeySlot before
  `not_before`, and a modified client or changed clock bypasses the check.
  Receipt accepts a future `not_before` and stages the package; the predicate
  is applied at view time by the cooperating app.
- `expires_at` integer Unix seconds or null (deny if `now > expires_at`).
- `recipient` human label; `recipient_pub` is the **cryptographic** recipient
  binding (hex device pubkey) or `"*"` for any holder of the session key.
- Additional recipient policies (multi-policy) live in `policies` (array of
  the same policy object; may be empty). Enforcement selects the first policy
  whose `recipient_pub` equals the viewer device pubkey hex OR
  (`recipient_pub == "*"` and label matches or `"*"`). **Caveats:** `"*"` with
  a concrete label is label-only (labels are user-renamable and not
  authenticated); additional recipient policies are reachable in core/vault
  tests but the two-phone product flow binds the primary policy to the pinned
  peer key, so the receiver selects the primary. Standard signed-metadata +
  AAD composition, not a novel primitive.

`policySet = {"policy": policy, "policies": policies}`.
`policyDigest32 = SHA256(ASCII("LETHE:v2:policy") || UTF8(PythonJson(policySet)))`
(compact sorted JSON). This exact digest is bound into every frame AAD.

Envelope unsigned map (all keys required; `PCCP` canonical JSON is compact
sorted with Python null handling):

```json
{
  "version": 2,
  "filename": "report.pdf.enc",
  "sender_pub": "<64 hex>",
  "session_id": "<32 hex>",
  "policy_digest": "<64 hex>",
  "integrity_hash": "sha256:<ciphertextDigest32 hex>",
  "manifest_mac": "<64 hex>",
  "ciphertext_size": 12345,
  "chunk_count": 3,
  "policy": { ... },
  "policies": [ ... ]
}
```

Signed bytes:

```
signed = ASCII("LETHE:PCCP:v2") || 0x00 || UTF8(PythonJson(unsignedMap))
signature = "ed25519:" || HEX(Ed25519(sender_device_sk, signed))
```

Transport JSON adds `"signature"`. `fromJson` must reject missing fields,
wrong `version`, malformed hex, list types. `verifySignature()`:
- `sender_pub` is 32 bytes,
- signature prefix `ed25519:` + 128 hex -> 64 bytes,
- Ed25519 verifies over `signed`.

`checkIntegrity(ciphertext)` = `integrity_hash == "sha256:" + hex(SHA256(ciphertext))`.
`checkManifestMac(manifestKeyHex, ciphertextSize, chunkCount, ciphertextDigest)` recomputes
the HMAC and compares constant-time.

Enforcement (`enforcePolicyV2(env, viewerLabel, viewerPub, now, sessionId?)`):
1. verify signature first;
2. if `sessionId` supplied, require `env.session_id == sessionId`;
3. select policy for viewer (pub/label); if none -> PolicyError;
4. `max_views >= 1`;
5. time lock: `now < not_before` -> "policy not yet valid (time-locked)";
6. expiry: `now > expires_at` -> expired;
7. destruction must be `"cryptographic_erasure"`;
8. recipient binding error if no matching policy.
Every access re-verifies. Policy edits break the signature.

## 6. TERA — device-signed ring-counter record (local rollback evidence)

Second NDEF MIME record on the same NTAG215 ring tag:
type `application/vnd.lethe.tera`, payload exactly 105 bytes:

```
version(1)=0x02 || owner_id(16) || ring_hash16(16) || counter(8 BE) || signature(64)
ring_hash16 = SHA256(ring.pack())[0:16]
```

Signature preimage:

```
ASCII("LETHE:TERA:v2") || 0x00 || version(1) || owner_id(16) ||
ring_hash16(16) || counter(8 BE)
```

Signed by the **device** Ed25519 key bound in the ring (`ring.devicePub`).

Operations:
- Provisioning writes ring record + TERA record counter=0 signed by device key.
- Owner self-attest (`Device -> Attest ring`): read both records, verify issuer
  seal, ring/owner/ring_hash binding, signature, and `counter == localCounter`;
  then increment counter, sign new record, write both records back, verify by
  read-back, update local counter. A mismatch (`counter != localCounter`)
  reports rollback/tamper and fails closed.
- Peer pin read (transfer setup): read both records, verify issuer seal + TERA
  signature; require `counter >= lastSeenCounter(ring)` for this device; first
  contact (TOFU) accepts any counter and records it. A lower counter is
  rejected as rollback; **equal counters are accepted** (strict `<` check), so
  a copied tag at the current counter passes.
- Reader rejects a tag with a missing/invalid TERA record in the hardware
  UI flow (the NFC read throws/aborts; it does not construct
  `attestation=false`). **v2 baseline:** the core audit trusts the signed
  `attestation` boolean and does not consult TERA; TERA is not bound into a v2
  tap transcript. **Current v3 product flow (addendum):** every v3 tap
  carries a signed `meta.tera = {counter, ring_hash16, record}`; the audit
  verifies the 105-B record under the carrying ring and requires counter/hash
  equality; a v3 session tap must have `counter > lastSeen` and
  `counter >= pinned`; missing/mismatch/replay fails closed; the accepted
  counter is committed only after all gates. Pin reads still use the `>=`
  check. This is specified in PROTOCOL_V3.md §3 and supersedes the v2
  "not bound" text for the current product.
- Local counter stored in app-private plain SharedPreferences keyed by
  ring_hash16. Identity reset clears the counter store (including peer
  last-seen counters unless code remediation narrows this).

**Honest limits (audit):** TERA is **device-self-signed, not issuer-signed**;
the tag is ordinary rewritable NDEF (no lock bits); first contact is TOFU;
equal counters and simultaneous clones at the current counter are accepted;
stale copies are rejected only after a higher counter has been recorded.
Counters are not protected against rollback/editing on a compromised device.
Physical NTAG215 behaviour is untested. It is local rollback evidence, **not
clone prevention**. The v3 per-tap strict-`>` rule narrows stale reuse and the
app requires a fresh own-ring attestation before a transfer; it does not
eliminate TOFU or the simultaneous-clone window, and the pin read still accepts
equal counters. The v3 product also checks the revocation list at pin/session
time. See PROTOCOL_V3.md §3.

## 7. CoRDe — procedural duress PIN + single designated decoy

App-private PIN vault (JSON):
- real and duress PIN each stored as PBKDF2-HMAC-SHA256: salt16 + iterations
  (default 120000) + hash32; compare constant-time.
- `classify(pin) -> NONE | REAL | DURESS`.
- REAL: open real vault normally.
- DURESS: (a) destroy every real package KeySlot via `destroyAllExceptDecoy`
  (delete wrapping key + zero/unlink slot) confirming each, plus an orphan
  `.slot` sweep; (b) **auto-open** the single pre-designated **decoy** package
  into LETHE's in-app viewer only after confirmed destruction (the reserved
  package is validated at setup without consuming a view; auto-open uses the
  ordinary policy/KeySlot/GCM view path and consumes a view); (c) never reveal
  the real keys. CoRDe requires explicit user setup of PIN, duress PIN and
  decoy id; disabled by default. The earlier "filters to the decoy but does not
  auto-open" text is historical.
  **Honest limits (current):** procedural, not undetectable; a coerced user
  who enters the real PIN yields the real vault; static app copy/claim ledger
  mention CoRDe/duress/decoy and logs/Dev/Settings surfaces have exposed
  metadata (the current tree neutrals UI/log copy and hides package lists while
  locked, but the feature is still visible in Settings/static copy and to
  someone inspecting storage); no coercion usability study; PINs now require
  minimum 6 characters and reject empty/all-same-character values, but there
  is no unlock throttle and PBKDF2 is offline-guessable for short PINs.
  Corrupt state fails closed; duress deletion is non-atomic; decoy exemption is
  keyed off unsigned `meta.id` (local tamper outside model). Auto-open failure
  after confirmed destruction leaves real keys destroyed.

## 8. Two-phone session link v2 (untrusted TCP / Wi-Fi Direct)

Framed TCP (`type(4)|len(4)|payload`, max frame 2 MiB) carries only:
- HELLO/READY hints (unauthenticated, never identity),
- TAP (v2 canonical JSON),
- EXTRA (v3 signed AOTBC extra-round request/response; frame type 9),
- ENVELOPE v2 JSON,
- FLIGHT_META (unsigned hints + manifest_mac/ciphertext digest check),
- FLIGHT_CHUNK (v2 0x02 frames or v3 0x03 frames under the signed schedule),
- ACK (typed JSON with receipt MAC for `received`; sender validates HMAC),
- ERROR.

Each phone first pins the OTHER phone's ring over physical NFC (read ring +
TERA, verify issuer, revocation status and AOTBC hard gates). Sender emits
Tap1, receiver audits + pins sender ring, emits Tap2; sender audits Tap2 +
receiver ring pin. v3 taps carry signed `meta.tera` and a valid weak score
triggers the signed extra round (no keys until complete); otherwise master/
manifest/receipt keys derive immediately. Sender seals file (v2 per-chunk HKDF
or v3 `fske_ratchet_v3` ratchet; the signed envelope `schedule` must match
the package), builds the PCCP envelope (session-bound, policy digest, manifest
MAC, optional signed schedule), sends envelope + meta + frames. Receiver
stages ciphertext, checks size, digest, manifest MAC, envelope signature,
sender pin, recipient pub key, session id, schedule, policy; pre-verifies
every GCM tag with a discard sink; sends authenticated receipt. Receiver
accepts into vault under its own Keystore-wrapped KeySlot; view enforces
policy (time lock/expiry/recipient/views), verifies tags with the same
AAD+schedule, writes plaintext atomically, then eagerly destroys the slot on
final view. No plaintext key in app-private files; ciphertext remains after
destruction.

**App-layer and plaintext caveat (current tree).** The product consumes one
ring pin per transfer before the session, requires an own-ring TERA
attestation after the pin, and claims the session object and connection once
(`CeremonyGrant`, `RealSessionV2.used`, `SingleUseChannels`); these are
app-layer, not wire. The decrypted copy is shown only in LETHE's in-app viewer
(no FileProvider/external viewer); closing the viewer deletes
`cache/opened/<packageId>/`, and the full cache (`opened/`, `stage/`,
`lethe-verify/`, `transfer-verify/`) is cleared at app start, lock/duress,
delete, vault clear, CoRDe setup/disable and Settings. `FLAG_SECURE` is set
and regression-tested. It is **not** cleared on backgrounding while the
viewer is open, and already-viewed plaintext can be photographed; there is no
NIST SP 800-88 / physical-sanitisation claim. The historical "cache remains
until process start/manual clear" and "external viewer copy" statements are
superseded by PROTOCOL_V3.md §6.

## 9. Required API surface (for integration)

Package `com.projectlethe.app.core.v2`:

- `object V2` — constants, `round3`, `aotbcScore(tapMs, motionVar, retries, attestation)`, `lp`, `be32/64`.
- `data class AotbcInput(tapMs: Double, motionVar: Double, retries: Int, attestation: Boolean)` with `score()`.
- `data class TapMessageV2(...)` with `canonV2()`, `verify()`, transport JSON `toJson()`/`fromJson()`.
- `object TapCodecV2` — `signMessage(...)`, `fromJson(...)`, `canonicalResponse(tap1Hash, challenge, receiverId, receiverRing, sessionHex)`, `verifyResponse(...)`.
- `data class SessionKeysV2(masterKey, manifestKey, receiptKey, sessionId)` + `object KeysV2` — `derive(...)`, `chunkKey(masterKey, sessionId, index, total)`, `wiped()`.
- `class LetheDeviceV2(...)` - `bootstrapTap(field, receiverId, aotbc: AotbcInput, sessionId)`, `receiveTap(field, aotbc: AotbcInput)`, `completeHandshake(field, eph, original)` with same result shapes as v1 (`BootstrapResult`, `ReceiveResult`, `CompleteResult`) but v2 keys. AOTBC is mandatory in every v2 tap.
- `data class PolicyV2(...)`, `data class EnvelopeV2(...)`, `object PccpV2` (`policyDigest`, `seal`, `fromJson`, `verifySignature`, `checkIntegrity`, `checkManifestMac`, `selectPolicy`, `enforcePolicy`). `enforcePolicy` re-verifies `policyDigest == SHA256(POLICY || canonical(policySet))` in every overload. Time-lock (`not_before`) is enforced at view time; receipt validates signature/digest/session/recipient/expiry/destruction/max_views and accepts a future `not_before` for later view-time denial.
- `data class FlightV2Result(stats...)`, `object TransferV2` — `sealFile`, `openFile` (atomic temp), `sealBytes`, `openBytes`, `verifyStaged` (discard-sink tag verification), `manifestMac`, `receiptMac`, `verifyReceiptMac`.
- `object TeraV2` — `recordSize=105`, `createRecord(ring, deviceIdentity, counter)`, `parseAndVerify(recordPayload, ring)`, `sign`, `verify`, `increment(counter)`, `checkSelfAttest`, `checkSelfAttestForUpdate`, `checkPeerPin`; v3 `TapTeraProof` for `meta.tera`.
- `data class PinVaultState`, `object CoRDe` — PBKDF2 verifier create/classify (pure logic; app layer wires destruction).
- `object IssuerV2` or data-layer `FactoryIssuer` — pinned pub + debug factory seed; `provisionRing` (debug only; release has no factory seed and a separate anchor).

**v3 additions (normative in PROTOCOL_V3.md; not part of the v2 bytes).**
`FskeRatchetV3.kt` — `V3`, `SessionKeysV3`, `KeysV3`, `FskeRatchetV3`,
`TransferV3`; `V3Extra.kt` — `TapExtraV3`, `TapCodecV3Extra`,
`ExtraChallengeV3`, extra outcomes; `TeraV2.kt` — `TapTeraProof` and
`meta.tera` rules; `Revocation.kt` — `RevocationV3`, `RevocationList`,
`RevocationEntry`; `HandshakeV2.kt` — `receiveTapV3`/`completeHandshakeV3`/
`receiveExtra`/`createExtra`/`completeExtraHandshake`/`abortHandshake`;
`PolicyV2.kt` — `EnvelopeV2.schedule` and v3 `checkManifestMac`;
`VaultStoreV2` — schedule binding and v2/v3 slot keys. `TeraV2` record
format remains v2 (`0x02`, 105 B); the per-tap `meta.tera` binding is new in
v3. App-layer additions (`CeremonyGrant`, `InAppViewer`, `SingleUseChannels`,
`HardwarePolicy`, `BiometricGate`, `RevocationStore`) are specified in
PROTOCOL_V3.md §5–§6.

Tests must cover ≥20 invariants and ≥20 attacks for v2 including: tamper
AAD/chunk index/reorder/truncate, policy edit, time-lock, multi-policy,
wrong recipient pub, wrong session binding, TERA rollback/replay, FSKE key
separation, manifest MAC forgery, receipt MAC forgery, AOTBC formula cases,
CoRDe classification, transcript domain separation, response transcript
binding, all-zero X25519, malformed frames.

v2 evidence in the current tree: Python v2 33/33; v2 vector SHA-256
`4e109aa6…c053ea`; v2 tests are part of the 164/164 JVM (17 suites) and
68/68 instrumentation (14 classes) run. v3 additions have their own evidence
(Python v3 10/10, v3 vectors `97436a83…f44e06`, v3 JVM/instrumentation
suites) specified in PROTOCOL_V3.md §7. These are deterministic tests, not a
proof.
