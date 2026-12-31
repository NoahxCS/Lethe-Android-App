# Status, deviations and remaining work

Snapshot: **31 Dec 2026**, hardened code commit `d0d1e75` plus final documentation/release work in this session. This page is the working log of what is done, what is deliberately simulated, and what remains. See the end for the independent reviews and their follow-ups.

## 1. Shipped in this proof-of-concept

| Capability | Status | Evidence |
|---|---|---|
| Nine-phase LETHE v1 protocol core in Kotlin | **Done, checked** | 15 invariants + 15 attacks + 8 vector groups (JVM and on-device) |
| Byte-identical Tap1/Tap2, ring, flight, PCCP and KeySlot formats | **Done, checked** | `tools/vectors/lethe_vectors.json`, [TEST_VECTORS.md](TEST_VECTORS.md) |
| AndroidKeyStore Ed25519 on API 33+ (runtime probe) | **Done, checked on API 34 emulator** | Keystore probe + raw-key verify + identity persistence instrumentation tests; security level reported `software` |
| Wrapped-software Ed25519 fallback for API 26–32 / failed probe | **Implemented; not runtime-tested on this emulator** | Code in [IdentityStore.kt](../app/src/main/java/com/noahx/lethe/data/IdentityStore.kt); AES wrap/unwrap/tamper tested |
| 128-byte issuer-attested rings | **Done, checked**; POC issuer embedded | Ring invariant, vectors, emulator |
| NDEF NTAG215 ring read/write | **Implemented; not hardware-validated** | [NfcRing.kt](../app/src/main/java/com/noahx/lethe/data/NfcRing.kt), [NfcScreen.kt](../app/src/main/java/com/noahx/lethe/ui/NfcScreen.kt); emulator has no NFC |
| Two-tap handshake, AOTBC gate, replay memory, freshness | **Done, checked** | Invariants/attacks; persisted sender-side replay snapshot |
| AEAD file flight and atomic open | **Done, checked** | Invariants/attacks, vectors, instrumentation tamper test, emulator |
| Signed PCCP envelope + recipient/expiry/view enforcement | **Done, checked** | Invariants/attacks, instrumentation, emulator |
| Handshake-peer pinning + signed-hash/manifest binding at the vault | **Done (Android integration hardening, no wire change)** | [VaultStore.kt](../app/src/main/java/com/noahx/lethe/data/VaultStore.kt); package detail chips in emulator |
| Per-package wrapped KeySlot; verified final-view key deletion; expiry cleanup; second-access denial | **Done, checked** | Core + 15 instrumentation tests (one/two views, expiry, tamper, delete, strict alias checks, unconfirmed-destruction retry) + release/debug emulator runs |
| Failure-path hardening from review | **Done, checked** | No silent identity rotation; transient/missing-file slot errors preserve keys; verified key deletion; plaintext scratch caches cleared at startup/Settings/reset; atomic file writes; vault list verifies peer/payload; NFC enabled-state + write read-back |
| Guided Compose UI (Home, Ceremony, Vault/Package, Device/Ring, NFC, Settings, Developer) | **Done; emulator-verified at 1080×2400** | Screenshots in [docs/screenshots](screenshots/) |
| Developer mode | **Done, checked on device** | 15/15 invariants, 15/15 attacks, 8/8 vectors, benchmark, audit log, AOTBC/skew knobs, failure recipe |
| Handoff documentation | **Done in this session** | README + this docs set + independent dossiers/reviews |

Build artefacts: debug APK 21,035,078 B; release APK 14,236,949 B (signed with the debug key for POC installation; SHA-256 `5C705918CACF4197BDEB0E3515B6A920E6068DC9931F30A9F0AB3001E84985E4`). The hardened release APK was installed on the API 34 emulator and the full one-view ceremony → key-destruction → second-access-denied flow was exercised manually; the debug build was used for the 15-method instrumentation run.

## 2. Accepted POC deviations from the paper/factory model

These are intentionally disclosed in-app and in the docs; they are not claims of production equivalence.

1. **Embedded demo issuer keypair** — the single APK must provision its own rings, so the issuer private key is in the APK. Anyone can mint rings this POC accepts. Production needs an offline factory/HSM and verifier-only public-key builds. This is the largest trust deviation.
2. **Logical NFC field and flight** — the ceremony runs in-process on one phone with a real device identity (Alpha) and a fresh virtual peer (Bravo). No Wi-Fi Direct/QR/TCP two-phone transport is shipped. This matches the paper's PC simulation approach but is not a radio implementation.
3. **Caller-supplied AOTBC** — a developer/user input, not measured from RSSI/motion/tap duration. Excluded from HKDF; only a threshold gate. Not a relay defence.
4. **Fresh virtual Bravo** — the counterpart's identity/ring are generated per ceremony; this demonstrates the protocol but is not a persistent second device.
5. **Keystore mode depends on the device** — API 33+ probe may pass with a software-level Keystore key (as on the emulator) or fail and fall back to wrapped software. No unconditional TEE/hardware claim.
6. **Debug-signed release APK** — installable for the proof, not a production signing chain.
7. **NFC path untested on physical tags** — code path and strict parser exist; no NTAG215 was available.
8. **No two-device identity pinning beyond labels** — as in the reference, the responder's human label is bound to signed data but there is no pre-shared expected responder key. The envelope is pinned to the handshake peer at the vault.
9. **Replay persistence on the sender role** — `ReplayStore` retains the last 128 received Tap2 nonces for the real device; the virtual peer is fresh each run. The reference keeps replay state in memory only.
10. **Plaintext viewer copy** — a permitted view decrypts to an app-cache file for preview/open; it is outside the key-erasure guarantee and is cleaned up as described in [SECURITY.md](SECURITY.md).
11. **Handshake-peer record is app-private metadata** — `meta.json` records the peer key authenticated during the ceremony, and the vault pins the envelope's `sender_pub` to that record. It is an app-private consistency binding, not an independently signed handshake transcript; an attacker who can write app-private storage is already outside the threat model (device compromise).
12. **AES wrapping-key hardware level is not exposed** — AndroidKeyStore AES-256-GCM keys wrap each KeySlot, but the public API used here does not report their security level. The app says "wrapping key deletion confirmed" only after strict alias-absence checks; it makes no TEE/StrongBox wrapping claim.

## 3. Paper punch-list reconciliation

From the paper's "P0/P1/P2 punch list" and the conformance dossier:

| Item | Reference state | Android port state |
|---|---|---|
| P0 erasure timing (lazy vs eager) | Lazy on next attempt | Core lazy (byte/semantic fidelity); app eager `destroyIfConsumed()` after delivery + expiry/listing reconciliation; documented and tested |
| P0 policy ↔ handshake binding / signed hash use | Missing in reference demo | Fixed at Android integration: envelope.sender_pub pinned to handshake peer, envelope hash checked against manifest before decrypt; no wire change |
| P0 tap addressing / receiver pinning | Receive path did not check receiver label | Receiver label checked before answering; Tap2 sender label and intended receiver checked; no pre-shared expected responder key pin (same caveat as paper) |
| P0 transcript signature / canonicalization | Python JSON defaults; raw challenge response | Byte-identical cross-language canonicalization implemented and vector-tested; domain tags / transcript versioning remain roadmap (would break v1 compatibility) |
| P0 manifest & frame context | Empty AAD, unkeyed manifest | v1 wire kept (empty AAD, unkeyed manifest); manifest bound in signed envelope at app layer; deterministic AAD/index binding is roadmap |
| P0 atomic open / cleanup | Partial plaintext possible, mixed exceptions | Temp→verify→atomic rename, temp cleanup, normalized `TransferError`s, fuzz testing still limited |
| P0 claims hygiene | Overclaiming in older notes | In-app claim ledger split into implemented-in-code vs validated-in-session; README/SECURITY wording; first independent review completed and High findings fixed in `bfb188b`; follow-up review in progress |
| P1 AOTBC measurement | Caller-supplied | Caller-supplied; disclosed; not implemented |
| P1 Tamarin | None | None; not claimed |
| P1 TERA / CoRDe / FSKE | Design-only | Not implemented; listed as roadmap |
| P1 Android + hardware | PC prototype | Android app implemented; Keystore Ed25519 probed; NFC code not hardware-tested; Wi-Fi Direct/two-phone transport not implemented; benchmarks are emulator-local only |
| P1 key storage & zeroisation | Raw keyslot file | Per-package Keystore AES-GCM wrapping key; delete key on destruction; best-effort memory wipe; no native zeroisation/memory-safety proof; no flash-sanitisation claim |
| P1 post-quantum & side channels | Classical only | Unchanged; no PQ/side-channel claims |
| P2 reproducible artefacts | Local logs; no CI | Deterministic vectors + generator + harness, JVM/instrumentation tests, docs; no CI workflow added |
| P2 docs | Contradictory older docs | This docs set plus independent conformance/platform notes and reviews; upstream docs remain upstream |

## 4. Known gaps and next steps (paper / Phase 2)

Priority order for the paper's next phase:

1. **External factory issuer** — generate issuer keypair offline, provision rings outside the verifier app, ship public key only; rotate the embedded demo key.
2. **Physical NTAG215 validation** — write/read, read-only tags, tag loss, tear/torn-write, NDEF size checks; decide whether raw NfcA page access is needed for serialisation.
3. **Two-device transport** — QR or NFC OOB for Tap1/Tap2 plus Wi-Fi Direct or local-hotspot TCP for the flight; test on two physical phones, measure latency/energy, and keep channel separation explicit.
4. **Measured AOTBC** — define/calibrate observable proxies (RSSI where available, motion, tap timing, retries), model admission separately, design H2 relay experiments.
5. **Tamarin model** — encode symbolic protocol; agreement/secrecy/injective agreement, replay, policy authorization, erasure-state lemmas; publish model and outputs.
6. **Protocol hardening** — versioned/domain-separated transcript, length-prefixed fields, per-chunk AAD/session binding, authenticated manifest/MAC, deterministic or counter nonces, FSKE ratchet; keep v1 vectors for backward compatibility.
7. **Key wrapping & sanitisation study** — TEE/StrongBox-backed AES where available, native memory zeroisation, flash/journal analysis, honest NIST level assessment.
8. **Recovery flow** — decide how the 16-byte recovery hash is actually used, with threat model and UX.
9. **CoRDe / TERA** — only if specified, prototyped and evaluated; never list as implemented until then.
10. **CI** — add a workflow that runs JVM tests, vector regeneration, and (optionally) emulator instrumentation.
11. **API 26–32 runtime validation** — run the wrapped-software identity path on an older emulator/device and record results.
12. **Production signing and distribution** — release key, update channel, privacy/security review; not needed for the paper proof.

## 5. Review status

Three independent review rounds were run with the same two teammates (`tokenharbor/deepseek-v4.1-flash-1214`):

**Round 1 — commit `7c9bf0f`:**
- [CONFORMANCE_REVIEW.md](CONFORMANCE_REVIEW.md): PASS for the scoped single-phone POC; no Blocker; four High findings (H1 silent identity rotation, H2 slot destruction on transient errors, H3 unverified key-deletion claims, H4 plaintext cache persistence).
- [PLATFORM_REVIEW.md](PLATFORM_REVIEW.md): PASS for the scoped happy path; same four High findings plus Medium/Low issues (NFC, claims, wrapping level, backup, atomicity, list status, ring replacement, tests).

**Round 2 — hardening commit `bfb188b`:**
- [CONFORMANCE_REVIEW_FOLLOWUP.md](CONFORMANCE_REVIEW_FOLLOWUP.md): H1/H3/H4 closed; H2 substantially improved; one High H5 found at that commit (`ensureAesKey` still treated a lookup failure as absence) and Medium residuals M-A (expiry cleanup before peer pin), M-B (`destroyIfConsumed` false success after failed destroy), M-C (no fault-injection tests), M-D (stale docs).
- [PLATFORM_REVIEW_FOLLOWUP.md](PLATFORM_REVIEW_FOLLOWUP.md): **PASS, no High/Blocking**; H1–H4 closed; Medium R1 (same `ensureAesKey` issue) and Low R2–R8/partial items.

**Round 3 — residual-fix commit `d0d1e75`:**
- [CONFORMANCE_REVIEW_FINAL.md](CONFORMANCE_REVIEW_FINAL.md): **PASS for the single-phone POC. No Blocker, High or Medium remains.** H5/R1, M-A, M-B, L-A, L-B, L-C and wording were verified closed; new tests for non-peer expired envelope and failed-destruction retry were inspected; JVM suite re-run 4/4.
- [PLATFORM_REVIEW_FINAL.md](PLATFORM_REVIEW_FINAL.md): **PASS for the scoped single-phone POC. No High or Blocking finding remains.** R1–R4 and R6 closed; only Low/accepted residuals remain (safe but broad cache clearing on delete, reader-mode lifecycle on physical hardware, DevSettings `apply()`, orphan cleanup logging only, no daemon-level fault injection).

**Files changed after the reviewed `d0d1e75` commit:** a Home-screen chip label shortened to fit ("Final view erases") and documentation/screenshot/release files. The reviewed code paths are otherwise unchanged.

**Accepted residual limits (repeated for clarity):** single-phone simulation and virtual peer; no two-device/radio/NFC-tap transport validation; app-private unsigned `meta.json` consistency record for the handshake-peer pin; no public-API security-level report for AES wrapping keys; NDEF hardware path untested; wrapped-software fallback not runtime-tested on API 34; embedded demo issuer; debug-signed release; no formal verification, NIST SP 800-88 physical-sanitisation claim, measured AOTBC, TERA, CoRDe, FSKE or Tamarin. Do not use the app for real secrets, and do not claim two devices, Wi-Fi Direct/QR, a physical NFC tap, TEE/hardware-backed signing, a production issuer, or "unhackable."

See [AGENT_LOG.md](AGENT_LOG.md) for the full task/agent history.
