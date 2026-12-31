# LETHE — Android Proof-of-Concept

> **The ring has never seen the file.**
> A wearable-rooted, offline file exchange whose key is derived twice, transmitted never, and destroyed after the last permitted view.

This repository is the Android proof-of-concept for **Project_LETHE**, the research prototype described in the [paper build-state dossier](https://blogs.benedictchacko.tech/blog/lethe-cryptographic-erasure) and the [upstream reference core](https://github.com/The-Peacemaker/Project_LETHE). It turns the nine-phase protocol into an installable Android app with a real Keystore-backed identity, real AES-256-GCM file flight, a signed access policy, a self-erasing key slot, NFC ring read/write code, and a Developer test bench. **v0.2.0 adds the real two-phone flow**: each phone pins the other's physical NTAG215 ring over NFC and the signed Tap1/Tap2 and encrypted flight cross a real Wi-Fi Direct or manual-IP TCP link. The original single-phone ceremony remains available as a clearly labelled demo.

<p align="center">
  <img src="docs/screenshots/01-home.png" width="31%" alt="LETHE home screen" />
  <img src="docs/screenshots/14-two-phone-sent.png" width="31%" alt="Two-phone transfer completed" />
  <img src="docs/screenshots/15-received-one-view-destroyed.png" width="31%" alt="Receiver view granted and key destroyed" />
</p>

**Status:** proof-of-concept, built and checked on Android 14 (API 34) emulators, including a real two-emulator TCP transfer on the pre-review build. Physical NFC ring reads and Wi-Fi Direct group formation are implemented but have **not** been tested on two physical phones. A late-pass security review fix set compiled and passed JVM/instrumentation tests, but the two-emulator E2E was **not** repeated after those fixes and the fixes were not independently re-reviewed. Not mass-market software, not formally verified, and not safe for real secrets. See [Claim ledger and honest limits](#claim-ledger-and-honest-limits).

**Download:** [LETHE Android v0.2.0-poc APK](https://github.com/NoahxCS/Lethe-Android-App/releases/download/v0.2.0-poc/Lethe-Android-0.2.0-poc.apk) · Android 8.0+ (API 26).

---

## What is in the app

The app implements the nine phases in one guided, auditable flow:

| Phase | What the app does | Where |
|---|---|---|
| **P1 · Device identity** | 16-byte device UUID + Ed25519 identity. On API 33+ it probes AndroidKeyStore Ed25519 and signs through Keystore; otherwise it falls back to a software seed wrapped under a non-exportable Keystore AES-256-GCM key. | [IdentityStore.kt](app/src/main/java/com/noahx/lethe/data/IdentityStore.kt) |
| **P2 · Ring initialisation** | Issuer signs `owner_id(16) ‖ device_pub(32) ‖ SHA256(recovery_code)[:16]`; the 128-byte image is stored and bound to the device key. An NDEF MIME-record read/write path for real NTAG215 tags is included. | [Ring.kt](app/src/main/java/com/noahx/lethe/core/Ring.kt), [RingStore.kt](app/src/main/java/com/noahx/lethe/data/RingStore.kt), [NfcRing.kt](app/src/main/java/com/noahx/lethe/data/NfcRing.kt) |
| **P3 · Secure handshake / Tap1** | Fresh X25519 ephemeral key, 16-byte nonce, 32-byte challenge, session id and AOTBC score are signed in a canonical Tap1 transcript. Only trust information crosses the logical NFC field. | [Handshake.kt](app/src/main/java/com/noahx/lethe/core/Handshake.kt), [Tap.kt](app/src/main/java/com/noahx/lethe/core/Tap.kt) |
| **P4 · Mutual authentication** | Receiver verifies issuer seal, transcript signature, ±60 s freshness, replay memory and AOTBC ≥ 0.70, then signs the challenge in Tap2. Sender verifies the answer and the ring-bound challenge response. | [Handshake.kt](app/src/main/java/com/noahx/lethe/core/Handshake.kt) |
| **P5 · Session key** | X25519 ECDH → HKDF-SHA256 (`salt = 16-byte session id`, `info = LETHE:AES256-GCM:v1`) → identical 32-byte AES-256 key on both sides. The key is never put on either channel. | [Keys.kt](app/src/main/java/com/noahx/lethe/core/Keys.kt) |
| **P6 · Flight** | 64 KiB AES-256-GCM frames: `nonce(12) ‖ BE32(len) ‖ ciphertext+tag(16)`, fresh random nonce per frame, SHA-256 manifest over ciphertext. | [Transfer.kt](app/src/main/java/com/noahx/lethe/core/Transfer.kt) |
| **P7 · Verification** | Manifest checked, every GCM tag verified, plaintext recovered into a temp file and atomically renamed only on success. | [Transfer.kt](app/src/main/java/com/noahx/lethe/core/Transfer.kt) |
| **P8 · Policy (PCCP)** | Canonical sorted JSON envelope over filename, policy, sender public key and ciphertext hash; Ed25519-signed. Policy carries view budget, recipient, expiry, destruction mode and note. The Android integration pins `sender_pub` to the handshake peer and verifies the signed hash against the manifest. | [Policy.kt](app/src/main/java/com/noahx/lethe/core/Policy.kt), [VaultStore.kt](app/src/main/java/com/noahx/lethe/data/VaultStore.kt) |
| **P9 · Cryptographic destruction** | A per-package wrapped KeySlot enforces views. On the final permitted view the app delivers the plaintext once, deletes the Keystore AES wrapping key, zeroes and unlinks the slot file, and wipes the in-memory key. The next access returns the line from the paper. | [KeySlot.kt](app/src/main/java/com/noahx/lethe/core/KeySlot.kt), [SealedKeySlotStore.kt](app/src/main/java/com/noahx/lethe/data/SealedKeySlotStore.kt) |

Round-trip in one sentence: **the ring authenticates who you are; the file travels separately; the key exists in two memories; after the allowed views only ciphertext remains.**

### Screens

| Home | Ceremony | Vault / package detail | Device & ring |
|---|---|---|---|
| ![](docs/screenshots/01-home.png) | ![](docs/screenshots/03-ceremony-result.png) | ![](docs/screenshots/12-package-detail.png) | ![](docs/screenshots/08-device-ring.png) |

| Phase 9 armed | View granted once | Second access denied | Developer bench |
|---|---|---|---|
| ![](docs/screenshots/04-phase9-armed.png) | ![](docs/screenshots/05-view-granted.png) | ![](docs/screenshots/06-access-denied.png) | ![](docs/screenshots/09-developer-selftest.png) |

More screenshots: [settings](docs/screenshots/11-settings.png), [vault after erasure](docs/screenshots/07-vault.png), [benchmark](docs/screenshots/10-developer-benchmark.png), [ceremony setup](docs/screenshots/02-ceremony-setup.png).

---

## Try it

### Install

Download the APK from the [v0.2.0-poc release](https://github.com/NoahxCS/Lethe-Android-App/releases/tag/v0.2.0-poc) and install it on an Android 8.0+ device or emulator:

```powershell
adb install Lethe-Android-0.2.0-poc.apk
```

The release APK is signed with a debug key because this is a research proof. Install it only on test devices.

### The real two-phone flow (primary)

You need two NFC-capable Android phones and one provisioned NTAG215 ring for each phone. Full instructions, permission notes and troubleshooting are in [docs/TWO_PHONE_GUIDE.md](docs/TWO_PHONE_GUIDE.md).

1. Install the APK on both phones. On the **Device** screen of each phone, tap **Write this ring to an NFC tag** and hold that phone's NTAG215 ring. This writes the phone's 128-byte issuer-attested ring and verifies it by read-back. Give ring A to phone A and ring B to phone B.
2. On phone A, open **Home → Send to the other phone**, choose **Send**, and tap **Read the other phone's ring (NFC)** while holding phone B's ring to phone A's NFC antenna. This pins ring B as the expected peer identity.
3. On phone B, choose **Receive** and read phone A's ring the same way. Each phone now pins the *other* ring; the two ring images are different because each is bound to that phone's device key.
4. Choose a link. **Wi-Fi Direct**: phone A taps **Host**, phone B taps **Find host phone** and then **Connect** to phone A's device; both must have Wi-Fi and Location services on. **Manual IP / hotspot**: put both phones on the same Wi-Fi/hotspot; phone A taps **Host: start listening** and shows its Wi-Fi IP; phone B enters that IP and port **8988**, then taps **Joiner: connect**.
5. The phones exchange HELLO/READY, phone A sends signed **Tap1**, phone B audits it against the pinned ring and answers **Tap2**, phone A audits Tap2 and derives the same AES-256 key. The sender signs the PCCP envelope and streams the AES-256-GCM flight. The receiver verifies the manifest and envelope against the pinned sender key.
6. On the receiver, tap **Accept into this phone's vault**. The ciphertext is stored as a normal package with a fresh receiver-local wrapped KeySlot. Nothing is decrypted yet.
7. Tap **Open received package in the vault → Take the permitted view**. The receiver verifies policy, view budget, expiry, envelope, peer binding, manifest and every GCM tag; on the last permitted view it deletes its own AndroidKeyStore wrapping key and unlinks the slot. A further access returns **“Access denied. Cryptographic key has been destroyed.”**

The ring is the out-of-band identity pin; the TCP link is untrusted. The file bytes never travel over NFC, and the session key is never sent over the link. The HELLO/READY names are labels only.

**Emulator / no-NFC test path:** the Android emulator has no NFC hardware, so the two-phone screen also accepts a pasted 128-byte ring image (hex or base64) as a documented test-only fallback. On the physical phones use the NFC read button. Wi-Fi Direct is generally unavailable between emulators; use **Manual IP / hotspot** with `adb -s <host-emulator> forward tcp:18988 tcp:8988` and enter `10.0.2.2` port `18988` on the joiner. This exact path was exercised end to end on 31 Dec 2026 (see [docs/TESTING.md](docs/TESTING.md#two-emulator-end-to-end-run)).

### Run the single-phone demo in about a minute

1. On **Home**, tap **Single-phone demo (simulated field and flight)**. The sample brief is selected by default; you can pick your own file instead.
2. Keep **1 view**, **No expiry**, and run phases 1–8. The app signs a real Tap1, verifies it, answers with a signed Tap2, derives both session keys, seals and verifies the file, signs the PCCP envelope and creates the wrapped KeySlot.
3. Scroll to **09 · Cryptographic destruction** and tap **Take the permitted view and destroy the key**.
4. The plaintext appears once, the slot is marked destroyed, and the button changes to **Simulate a second access**.
5. Tap **Simulate a second access** (or open the package from **Vault** and use **Attempt access again**). The result is:

   > **Access denied. Cryptographic key has been destroyed.**

6. The ciphertext is still in the package directory and visible as a hex preview; it is noise without the deleted key. **Open in Vault** shows the package state and the signed envelope.

### Use a real file

On the ceremony setup screen choose **Choose a file** and pick any document. The plaintext is copied to app-private staging only for sealing and phase-7 verification, then the staging copy is deleted. The vault stores only ciphertext, its signed envelope and the wrapped key slot. A decrypted copy is placed in app cache when a view is granted so you can preview or open it; that viewer copy is outside the erasure guarantee and is cleared at the next process start, from Settings, or when the package is deleted.

### Turn on Developer mode

Open **Settings → Developer mode** and enable the switch. A **Developer** tab appears in the bottom bar. See [docs/DEV_MODE.md](docs/DEV_MODE.md) for the full test bench and failure-condition recipes.

---

## What is real, what is simulated, what is roadmap

### Implemented and checked

- **Real cryptography:** Ed25519, X25519, HKDF-SHA256, AES-256-GCM, SHA-256, using BouncyCastle and the platform JCE. No custom curves, ciphers or hashes.
- **Byte-for-byte interoperability with the Python reference:** deterministic [reference vectors](tools/vectors/lethe_vectors.json) cover Ed25519, an RFC 8032 known-answer test, both rings, Tap1/Tap2 canonical bytes and signatures, X25519/HKDF, GCM frames/manifest, PCCP canonical JSON/signature, the 68-byte KeySlot blob and Python float rendering. All 8 vector groups pass on the JVM and in the app.
- **AndroidKeyStore identity:** API 33+ probe generates an Ed25519 key, signs a probe message through Keystore, verifies the raw 32-byte public key with BouncyCastle, then discards the probe key. On the API 34 emulator this succeeded, with `KeyInfo` reporting `security level = software` (a Keystore software key, **not** TEE-backed). The app displays the reported level and never upgrades "unknown" to hardware-backed.
- **Wrapped-software fallback:** API 26–32 or a failed probe uses a software Ed25519 seed wrapped under a non-exportable Keystore AES-256-GCM key. Signing unwraps the seed for one signature and wipes it. The AES wrap/unwrap and tamper rejection are covered by instrumentation tests; the full fallback identity path could not run on the API 34 emulator because the Keystore path passed. It is implemented and code-reviewed, not hardware-validated.
- **Ring format and issuer attestation:** 128-byte packed image, 504-byte NTAG215 bound, issuer Ed25519 seal.
- **Two-tap handshake, audit gate, freshness, replay memory and AOTBC threshold**, with deterministic 15-invariant and 15-attack suites.
- **Real two-phone transport:** a framed TCP channel (`type(4) | length(4) | payload`) over either a **Wi-Fi Direct** group (host `createGroup()`, joiner `discoverPeers()/connect(groupOwnerIntent = 0)`, socket role derived from `WifiP2pInfo.isGroupOwner`) or any shared **Wi-Fi/hotspot** using a manual host IP. No TLS: authenticity and confidentiality come from the signed taps and PCCP/AES-GCM.
- **Physical ring as the out-of-band pin:** each phone reads the other phone's NTAG215 ring through the existing reader-mode path, verifies the issuer seal, and pins that exact ring image. Signed Tap1/Tap2 must carry the pinned ring; a wrong ring is rejected on both sides. The receiver additionally pins `envelope.sender_pub` to the ring's device key.
- **Receiver-side enforcement:** the receiver stages and verifies the flight, then accepts it into its own vault under its own AndroidKeyStore-wrapped KeySlot. Policy recipient, expiry, view budget, envelope signature, peer binding, manifest and tags are enforced locally; the receiver's key is destroyed after its allowed views, not just the sender's.
- **File flight and policy enforcement**, including peer binding, signed-hash/manifest binding, atomic output and fail-closed errors.
- **Key erasure and lifecycle:** per-package Keystore wrapping key, wrapped 68-byte KeySlot blob, final-view deletion, expiry cleanup, launch/listing reconciliation, and a second access that returns the access-denied line. Verified by code, JVM tests, instrumentation tests and manual emulator runs.
- **NFC ring path:** NDEF read/write as one MIME record (`application/vnd.lethe.ring`) with strict 128-byte payload and issuer verification; no NFC permission prompt.
- **Failure-path hardening from independent review:** an existing identity is never silently rotated on a Keystore/load error (Retry, explicit ring repair, or explicit identity reset only); transient Keystore/IO errors leave KeySlots intact and report a retryable error; wrapping-key deletion is verified by strict alias-absence checks before erasure is claimed; all plaintext scratch/cache directories (`opened`, `stage`, `lethe-verify`) are cleared at process start, Settings, and ring/identity reset; slot/meta/envelope writes use Android `AtomicFile`; vault list status verifies peer binding and the actual ciphertext hash; NFC checks the enabled state and verifies writes with a read-back.
- **Developer mode:** suites, phone benchmark, audit log and AOTBC/clock knobs, all working on device.

### Simulated, caller-supplied or untested on hardware

- **Physical NFC and Wi-Fi Direct are hardware-untested.** The two-phone flow, ring pin validation, two-tap handshake, envelope and encrypted flight are implemented. A real two-emulator test over TCP (manual IP via `adb forward`) completed the full send → receive → accept → one view → key destruction path. **Physical NTAG215 reads/writes and Wi-Fi Direct group formation/discovery were not exercised on two phones in this session**; the emulator has no NFC and emulator Wi-Fi Direct is unreliable. The two-phone screen's pasted-ring field is a documented test-only fallback and must not be used as a real OOB pin. Test the hardware paths with your two rings/phones before relying on them.
- **Emulator test explicitly used the paste fallback.** For the two-emulator run, each phone's ring image was read from its app sandbox and pasted into the other emulator. The ring issuer seal and peer-ring binding were still genuinely checked; what was not tested was the NFC radio read.
- **Single-phone demo channels:** the Home **Single-phone demo** still uses logical in-process NFC and flight channels with a fresh virtual peer (Bravo). That path is retained for the Developer bench and the earlier nine-phase tests; it is not the primary flow.
- **AOTBC:** the admission score is caller-supplied (default 1.0), not measured from RSSI, motion, tap duration or retries. It gates admission only and is excluded from HKDF. Setting it below 0.70 produces a genuine fail-closed rejection at phase 4.
- **Issuer custody:** this single-APK POC embeds one fixed **demo issuer keypair** so the app can provision rings on its own. The issuer private key is therefore not secret. The production trust split — issuer private key at an offline factory, verifier devices carrying only the public key — is described in the paper but is not this build's custody model. Ring signatures and verification are real; the POC authority is not trustworthy for real use.
- **NFC UI:** the NDEF read/write screen is implemented and compiles/launches; it checks the adapter's enabled state, guides the user to system NFC settings when off, and verifies a write by reading the ring back. It was not exercised with a physical NTAG215 because the emulator has no NFC hardware; the controls are disabled when no NFC adapter exists.
- **Android release key:** APK is debug-signed for installation convenience. Not a production signing story.

### Not implemented (paper roadmap)

TERA counter attestation, CoRDe duress PIN/decoy, per-chunk FSKE ratchet, measured AOTBC, Tamarin formal model/proofs, post-quantum migration, recovery flow, QR taps, external factory/HSM issuer, and a validated physical-sanitisation claim. The reference protocol's v1 caveats are preserved, not papered over: empty GCM AAD, unkeyed ciphertext manifest, random 96-bit nonces, and no full-transcript domain separation — see [docs/PROTOCOL.md](docs/PROTOCOL.md#what-was-not-changed-from-v1).

---

## Verification snapshot — 31 Dec 2026

All results below were produced from this repository on the stated date. Detailed commands and logs are in [docs/TESTING.md](docs/TESTING.md).

| Check | Result | Evidence |
|---|---|---|
| JVM suite (`:app:testDebugUnitTest`) | **7/7 test methods pass**: the four prior core methods (15/15 invariants, 15/15 attacks, 8/8 Python vectors, failed-destruction retry) plus **3 real-session methods** — concurrent sender/receiver through the framed channel with key/envelope/flight checks, sender rejects wrong Tap2 ring, receiver rejects wrong Tap1 ring | [CoreProtocolTest.kt](app/src/test/java/com/noahx/lethe/CoreProtocolTest.kt), [RealSessionTest.kt](app/src/test/java/com/noahx/lethe/RealSessionTest.kt) |
| Android instrumentation (`:app:connectedDebugAndroidTest`, API 34 emulator) | **16/16 test methods pass** (Keystore/identity: 4, vault/failure paths: 11, plus real TCP loopback + receiver vault one-view key destruction) | [KeystoreIntegrationTest.kt](app/src/androidTest/java/com/noahx/lethe/KeystoreIntegrationTest.kt), [VaultIntegrationTest.kt](app/src/androidTest/java/com/noahx/lethe/VaultIntegrationTest.kt), [TwoPhoneLoopbackTest.kt](app/src/androidTest/java/com/noahx/lethe/TwoPhoneLoopbackTest.kt) |
| Python reference harness (`python tools/check_reference.py`) | **10/10 cross-checks pass**; vector regeneration byte-identical; upstream suites 15/15 self-tests with a fresh issuer and 15/15 attacks blocked | [tools/check_reference.py](tools/check_reference.py), [docs/TEST_VECTORS.md](docs/TEST_VECTORS.md) |
| Manual API 34 emulator run (release APK) | Identity + ring provisioned; ceremony sealed; one view granted; key destroyed; second access denied; Developer self-test 15/15 | [docs/TESTING.md](docs/TESTING.md#manual-emulator-run) |
| Manual **two-emulator** run (debug APK, manual IP, real TCP) | Host listened on 8988 via `adb forward`; receiver connected to `10.0.2.2:18988`; both pinned the other's ring; signed taps + flight completed; receiver accepted the package into its vault; one view returned the plaintext and destroyed its wrapping key; slot directory empty. **NFC read and Wi-Fi Direct were not used in this run; this was the pre-review build, not re-run after the late review fixes** | [docs/TESTING.md](docs/TESTING.md#two-emulator-end-to-end-run) |
| Independent two-phone review (`docs/TWO_PHONE_REVIEW.md`) | No Critical authentication bypass; 2 High + 5 Medium findings. Late pass addressed H1/H2/M1/M3/M4/M5 and most Low items; M2 by wording. **Not re-reviewed; two-emulator E2E not re-run; no dedicated tests for the late fixes.** | [docs/TWO_PHONE_REVIEW.md](docs/TWO_PHONE_REVIEW.md) |
| Manual debug-build checks | AOTBC 0.41 → fail-closed at phase 4, no package; a 2-view package grants exactly two views and destroys on the second; 15/15 attacks, 8/8 vectors and the four-size benchmark all pass on device | [docs/TESTING.md](docs/TESTING.md#manual-emulator-run) |
| On-device file-flight benchmark (emulator, local files, no radio) | 0.1 MiB: 3 ms seal / 4 ms open · 1 MiB: 21/13 ms · 5 MiB: 46/67 ms · 20 MiB: 208/280 ms | [docs/TESTING.md](docs/TESTING.md#benchmark) |

The upstream archive has a known fixture issue: it ships `issuer.pub` without the matching `issuer.key`, so an in-place first self-test run silently generates a new issuer and gives 10/15 until the new pair is persisted. The Android port avoids this by shipping a consistent demo issuer pair; our Python harness runs upstream tests only in temp copies and reports the caveat. See [docs/TEST_VECTORS.md](docs/TEST_VECTORS.md) and [docs/SPEC_CONFORMANCE.md](docs/SPEC_CONFORMANCE.md).

**A 15/15 attack result is not "unhackable."** These are deterministic scripted protocol-logic scenarios, run once per invocation. They are not statistical trials, radio tests, memory-safety proofs or formal verification.

---

## Build from source

Requirements: JDK 17 or 21, Android SDK platform 34 and build-tools 34.0.0, Python 3.11+ for the vector harness. The Gradle wrapper is committed (Gradle 8.7).

```powershell
# From the repo root
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:connectedDebugAndroidTest   # requires a running emulator/device
.\gradlew.bat :app:assembleRelease

python tools/generate_vectors.py
python tools/check_reference.py
```

Key versions: AGP 8.5.2, Kotlin 2.0.21, Compose BOM 2024.10.01, Material 3, BouncyCastle 1.78.1, coroutines 1.8.1, compile/target SDK 34, minSdk 26, Python `cryptography` 50.0.2 in the harness (the vectors are also pinned against the upstream 46.0.7 output).

APK signing note: the release build uses the debug signing config only so the POC artifact is installable; this is not a production signing setup.

---

## Claim ledger and honest limits

- **What the protocol proves in this POC:** given the stated assumptions and a cooperating viewer runtime, two parties can authenticate via issuer-attested rings and a signed two-tap challenge-response, derive the same fresh AES-256 key without transmitting it, exchange an integrity-protected file, enforce a signed access policy, and make the file key unrecoverable after the allowed views by destroying the key material.
- **What is not proven:** there is no Tamarin or computational proof yet, no formal verification, no side-channel analysis, no relay/distance measurement, no post-quantum claim. Device compromise, malware inside the app process, physical coercion, a malicious endpoint that skips the gate or copies plaintext after a view, and physical flash sanitisation are out of scope. The key wrapping and zeroisation are best-effort at the JVM/Android level; deleting a Keystore wrapping key is crypto-erase-style, not a validated NIST SP 800-88 process.
- **Erasure wording:** on the final permitted view, the app deletes the per-package AndroidKeyStore AES wrapping key, zeroes and unlinks the wrapped KeySlot file, and wipes the in-memory key. The ciphertext remains; without the wrapping key it is computationally unrecoverable under the threat model. The **file is not physically erased**, and plaintext already shown to the user or exported is outside the guarantee. The core KeySlot `tryView()` is intentionally lazy like the reference; the app layer calls `destroyIfConsumed()` after delivery and reconciles spent/expired slots on vault listing. If the app dies between those operations, the next access destroys the slot.
- **Trust in the POC issuer:** the embedded issuer private key means anyone with the APK can mint rings that this POC build would accept. This is a demo convenience and the single largest trust deviation from the paper's factory model. It is disclosed in-app on the Device and Settings screens.
- **No internet service, no analytics, no cloud.** The app does have `INTERNET` because Android requires it for the local TCP sockets used by the two-phone link, plus Wi-Fi state, `NEARBY_WIFI_DEVICES` (API 33+, `neverForLocation`) and `ACCESS_FINE_LOCATION` (API 26–32, for Wi-Fi Direct discovery). It has no server URL and sends no data off the local link. Android may still require **Location services** to be enabled for Wi-Fi Direct peer discovery. NFC remains a normal permission with optional hardware. A user-initiated **Open decrypted copy** hands the selected cache file to the chosen external viewer through the app's FileProvider; that is the only way a decrypted copy leaves app-private storage, and it is outside the erasure guarantee.
- **Two-phone transport limits:** the link is plain TCP protected by the protocol's own signed taps and AEAD, not TLS and not mutually authenticated at the IP layer. Wi-Fi Direct link encryption and group ownership are not identity. An attacker who can act as a man-in-the-middle cannot forge taps or the envelope without the pinned rings' device keys, but can drop, delay, replay (rejected by nonce memory) or observe ciphertext. The rings are public data; possession of a ring's image is not possession of the device key. Physical-hardware risks and the POC issuer apply as above.

Full analysis, threat model, the 15 attacks and the paper's claim-ledger wording: [docs/SECURITY.md](docs/SECURITY.md), [docs/SPEC_CONFORMANCE.md](docs/SPEC_CONFORMANCE.md), and the independent reviews in [docs/CONFORMANCE_REVIEW.md](docs/CONFORMANCE_REVIEW.md) and [docs/PLATFORM_REVIEW.md](docs/PLATFORM_REVIEW.md), with follow-ups in [docs/CONFORMANCE_REVIEW_FOLLOWUP.md](docs/CONFORMANCE_REVIEW_FOLLOWUP.md) and [docs/PLATFORM_REVIEW_FOLLOWUP.md](docs/PLATFORM_REVIEW_FOLLOWUP.md).

---

## Repository map

```
app/src/main/java/com/noahx/lethe/
  core/        pure-Kotlin LETHE protocol: crypto, ring, tap, handshake, keys, transfer, policy, KeySlot
  link/        real peer transport: framed TCP channel, Wi-Fi Direct manager, manual-IP helper, RealSession engine
  data/        AndroidKeyStore identity/wrapping, ring store, sealed KeySlots, vault, audit log, NFC, settings
  domain/      CeremonyRunner — phases 1–8 on the real core with a virtual peer
  ui/          Compose theme, components, Home, Transfer, Ceremony, Vault/Package, Device, NFC, Settings, Developer
  selftest/    15 invariants, 15 attacks, Python-vector checks (shared by JVM tests and Developer mode)
  JVM tests    app/src/test/java/com/noahx/lethe/{CoreProtocolTest,RealSessionTest}.kt
  Android tests app/src/androidTest/java/com/noahx/lethe/
tools/         deterministic vector generator, vectors, Python interop/reference harness
docs/          architecture, protocol, security, dev mode, testing, roadmap, agent log, reviews, screenshots
```

| Document | What it covers |
|---|---|
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Module map, ceremony/vault data flow, KeyStore and storage design, UI navigation, threading and dependencies |
| [docs/PROTOCOL.md](docs/PROTOCOL.md) | Byte formats, constants, version-1 fidelity, Android hardening, deliberate v1 caveats |
| [docs/SECURITY.md](docs/SECURITY.md) | Threat model, trust boundaries, 15 attacks, claim ledger, erasure/custody wording, disclosures |
| [docs/DEV_MODE.md](docs/DEV_MODE.md) | Developer mode, suites, knobs, failure recipes, benchmark, audit log |
| [docs/TESTING.md](docs/TESTING.md) | Commands, results, instrumentation, manual emulator run, benchmark, coverage gaps |
| [docs/STATUS.md](docs/STATUS.md) | What is done, what is simulated, what remains, known deviations and next steps |
| [docs/AGENT_LOG.md](docs/AGENT_LOG.md) | Subagent roles (tokenharbor DeepSeek V4.1 Flash 1214), task history and validation contributions |
| [docs/SPEC_CONFORMANCE.md](docs/SPEC_CONFORMANCE.md) | Independent full 9-phase requirement matrix, 15 invariants/attacks, checklist |
| [docs/TEST_VECTORS.md](docs/TEST_VECTORS.md) | Every frozen vector, regeneration, determinism and reference harness results |
| [docs/ANDROID_PLATFORM_NOTES.md](docs/ANDROID_PLATFORM_NOTES.md) | Keystore/NFC/transport/storage feasibility research with sources |
| [docs/CONFORMANCE_REVIEW.md](docs/CONFORMANCE_REVIEW.md) · [docs/PLATFORM_REVIEW.md](docs/PLATFORM_REVIEW.md) | Independent reviews of the implementation at commit `7c9bf0f` |
| [docs/CONFORMANCE_REVIEW_FOLLOWUP.md](docs/CONFORMANCE_REVIEW_FOLLOWUP.md) · [docs/PLATFORM_REVIEW_FOLLOWUP.md](docs/PLATFORM_REVIEW_FOLLOWUP.md) | Re-review of the hardening commit `bfb188b` and per-finding closure status |
| [docs/CONFORMANCE_REVIEW_FINAL.md](docs/CONFORMANCE_REVIEW_FINAL.md) · [docs/PLATFORM_REVIEW_FINAL.md](docs/PLATFORM_REVIEW_FINAL.md) | Final re-review of commit `d0d1e75`: no Blocker/High/Medium remaining on the single-phone POC |
| [docs/RELEASE_NOTES_v0.1.0-poc.md](docs/RELEASE_NOTES_v0.1.0-poc.md) | Release notes, APK hash, install and demo steps, limits |
| [docs/TWO_PHONE_GUIDE.md](docs/TWO_PHONE_GUIDE.md) | Step-by-step two-phone setup, permissions, Wi-Fi Direct/manual IP, NFC ring pin, emulator testing, troubleshooting |
| [docs/TWO_PHONE_REVIEW.md](docs/TWO_PHONE_REVIEW.md) | Independent review of the v0.2.0 two-phone link and receiver vault path |
| [docs/RELEASE_NOTES_v0.2.0-poc.md](docs/RELEASE_NOTES_v0.2.0-poc.md) | v0.2.0 release notes, APK hash, verification and honest limits |

---

## Credits and scope

**Project_LETHE** and the paper/dossier are by Benedict Chacko and the Project_LETHE team; the protocol design, threat model and reference implementation are theirs. This repository is an independent Android proof-of-concept port built for the paper's evaluation and demonstration. The PoC app, its Android hardening and its documentation are not endorsed as production security by the original authors.

No license file was added by this port; the upstream repository does not declare one. Treat this as a research prototype and do not deploy it against real data.
