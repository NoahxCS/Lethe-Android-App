> **v3/current-tree update (2027-01-02).** This guide tests the current
> v2/v3 product build: `fske_ratchet_v3` by default, per-tap `meta.tera`
> (session taps require a counter strictly greater than last seen and at least
> the pinned baseline), AOTBC hard gates + signed extra round for a valid weak
> score, signed issuer revocation import, one-ring-pin-per-transfer with an
> own-ring attestation after the pin, one session per connection, and the
> in-app-only viewer. The decrypted copy opens **only in LETHE's in-app
> viewer**; it is deleted when the viewer closes. `FLAG_SECURE` blocks
> screenshots/recording (not a camera). Current evidence: **164/164 JVM (17
> suites), 68/68 instrumentation (14 classes) on API 34 emulator, lint 0
> errors/14 warnings, Python v2 33/33, v3 10/10, revocation 130/130**; build
> hashes are in `STATUS.md`/`TESTING.md`/`docs/test-results/` (the guide's
> old 21 MB/228C… hash and 146/63 counts are historical and must not be used).
> **No physical hardware run has been done yet.** Residual limits are in §14
> and `SECURITY_V2.md` §7; see `PROTOCOL_V3.md` for the wire/schedule rules.

# LETHE v2 — Hardware Test Guide (two phones + two NTAG215 rings)

**Date:** 2027-01-02 · **Audience:** hardware test operator (first physical hardware run) · **Build:** LETHE Android v2.0.0 (v2/v3 flow), debug factory APK (`app-debug.apk`)

This is the step-by-step script for testing LETHE v2 on **two real Android phones with two real NTAG215 rings**. Button labels below are taken from the v2 UI source (`ui/*.kt`). Do it in order; tick the acceptance checklist in §13 and send back the evidence listed in §12.

> **What is real vs untested.** The v2/v3 protocol, data layer, link engine, UI
> and self-tests are implemented and the JVM/Python/emulator evidence is
> current (§14). **Nothing in this guide has yet been run on physical NFC
> hardware, a real Wi-Fi Direct group, a release-device TEE/StrongBox, or a
> real BiometricPrompt** — that is exactly what the run establishes. If
> something fails, that is a useful result, not a mistake on your part: capture
> the error text and log.

---

## 1. What you need (prerequisites)

| Item | Requirement | Check |
|---|---|---|
| Phones | **2 Android phones**, Android 8.0+ (API 26+), both with **NFC** and **Wi-Fi** | Settings → About phone → Android version |
| Rings/tags | **2 NTAG215** rings/tags, **≥ 504 bytes** user memory, **writable** (not locked/read-only), NDEF-formattable | Fresh NTAG215 rings are fine |
| Optional | A 3rd NTAG215 (or a saved tag image) if you want to test the TERA rollback case; a PC with `adb` to install APKs and pull logs | Not required for the main flow |
| Network | A shared Wi-Fi network or one phone's hotspot for the manual-IP fallback. Wi-Fi Direct needs no router. | |
| Time | Turn **automatic date & time** ON on both phones (taps are rejected outside ±60 s) | Settings → Date & time |
| Battery | Both phones > 30%; disable battery saver for LETHE if it kills background sockets | |

**Build/install (do this before you start):**

Use the **debug** APK on both phones tonight. Debug builds are **factory-enabled** (`LETHE_FACTORY_MODE=true`) so each phone can auto-provision its own ring using the documented test issuer key. The release APK is **verifier-only** (no issuer private key) and cannot mint rings; it needs a ring image provisioned with `tools/issuer_cli.py` and imported. See §3B if you want to test release.

```powershell
# From the repo's android/ directory (Windows; use ./gradlew on macOS/Linux)
.\gradlew.bat :app:assembleDebug
# APK: app\build\outputs\apk\debug\app-debug.apk
# Record the current size/SHA-256 from docs/STATUS.md, docs/TESTING.md and
# docs/test-results/final-apk-sha256.txt; the build may be rebuilt after the
# last UI commit. Do not use the old 228C… hash from the 2027-01-01 audit.

# Install on each connected phone (repeat per serial, or use adb -s <serial>)
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

No PC? Copy `app-debug.apk` to each phone (USB/Drive/local) and open it to sideload (allow “Install unknown apps” for the file manager). Both phones must run the **same build**.

**Record first:** phone A model + Android version, phone B model + Android version, app `versionName` from the installed package (`2.0.0-debug`; the current Settings UI has no version label — use `adb shell dumpsys package com.projectlethe.app` or the APK metadata), ring labels (A/B), date/time (UTC or local).

---

## 2. Prepare the rings (label them!)

Label the two rings physically: **Ring A** belongs to **Phone A**, **Ring B** belongs to **Phone B**. Each ring image is bound to that phone's device key; swapping rings between phones will fail issuer/device-key checks. Do not lock the tags (keep them writable for TERA increments and retests).

---

## 3. First launch on each phone

### A. Debug factory build (recommended for tonight)

1. Open **LETHE** on Phone A. On first launch the app creates the device identity (AndroidKeyStore Ed25519 on Android 13+ if the probe passes, otherwise a Keystore-wrapped software Ed25519 key) and **auto-provisions a 128-byte ring** using the debug factory issuer.
2. You land on **Home**. The **This device** card shows the device name, key mode, **Ring attested**, **TERA #0** and **128 / 504 B**.
3. Open **Settings** (gear icon, top right) → **Device name** → rename Phone A to **`alpha`** → **Save name**. Rename Phone B to **`bravo`** the same way. Names are labels only; the ring's device key is the identity.
4. Repeat on Phone B.

> If the app shows **“The vault could not open”** on launch, do **not** panic-reset. Note the exact error and go to §11 troubleshooting.

### B. Release verifier build (optional / issuer-custody check)

1. Install `app-release.apk` (verifier-only; still debug-signed for installation; uninstall any debug install first to test fresh import). Current release is the separate release anchor default `8fe343fc…4cb09f44`; record its current size/SHA-256 from `STATUS.md`/`TESTING.md`/`docs/test-results/final-apk-sha256.txt` (the old 14,864,387 B / `A56C31BF…` baseline is historical and predates the current fixes). Release contains **no factory seed** hex/bytes and no debug test issuer public key, but assets still contain committed **public v1/v2/v3 vector-fixture seeds** (separate, unpinned).
2. **Release hardware policy:** release requires Android 13+ (API 33+) and an AndroidKeyStore Ed25519 key whose KeyInfo security level is TEE or StrongBox; API 26–32 and non-TEE/StrongBox phones fail closed by design. Record the phone model/API and whether the identity screen reports a hardware level. If it fails closed, that is the expected release behaviour, not a bug. A real release-device TEE/StrongBox run has **not** been validated yet; treat a successful identity as the first hardware evidence, not as a guarantee.
3. **Default release anchor has no live private key.** The stock release build cannot mint rings, and its default anchor does not accept rings provisioned with the shipped debug factory key. To test an accepting release, generate an operator issuer keypair offline and rebuild release with that public key, e.g. `.\gradlew.bat :app:assembleRelease -PletheReleaseIssuerPub=<64-hex-operator-pub>` (or `LETHE_RELEASE_ISSUER_PUB`). The build fails if the value is malformed or equals the debug test key. Use the matching operator key for provisioning; do not use `tools/factory_test_key.json` (that is debug-only public test material). Release is debug-signed; no HSM/custody/rotation is provided. This is a split, not a production trust chain.
4. On first launch, release creates the identity (if hardware policy passes) but **cannot provision a ring**; it shows the recovery screen with an **Import ring image** field and the **device public key** with a Copy button. If the key is not shown, use the Device screen.
5. Copy the phone's **Public key** (64 hex chars) from the recovery/Device screen.
6. On a PC, provision a ring for that device key with the **operator** issuer key:
   ```powershell
   cd android
   python tools/issuer_cli.py provision --key <operator-key.json> `
     --device-pub <64-hex-device-pub> --recovery-code test-recovery-1 --out ring.hex
   ```
7. Paste the printed `ring_image_hex` (256 hex chars) or `ring_image_base64` into the **Ring image (256 hex or base64)** field and tap **Import ring image**. The app checks the issuer seal under the release anchor, that the ring is bound to this phone's device key, and (if a revocation list is imported) that the ring is not revoked.
8. Repeat for Phone B. Release signing flows also require a real BiometricPrompt/device-credential authentication before transfer start and ring write/attest; debug bypasses the prompt. Do the main transfer test on the debug build first.

---

## 4. Device screen: write ring, read, attest

Open the **Device** tab on each phone. The top card **Issuer mode · factory split** should show **Factory provisioning enabled** + **Debug build** (or **Verifier-only** on release). The **Ring + TERA** card shows **TERA counter 0** initially.

Do this on **each phone**, using that phone's own ring (Phone A with Ring A, Phone B with Ring B).

### 4.1 Write ring + TERA to the NFC tag

1. **Device** tab → under **Ring & identity actions**, tap **Write ring + TERA to NFC tag**.
2. The screen **“Write the ring + TERA”** opens with the instruction: “Hold an NTAG215 ring to the back of the phone to write this device's ring + TERA record.”
3. Hold **Ring A** flat against the back of Phone A, over the NFC antenna (usually upper-middle back; move it slowly until the phone reacts).
4. Keep the ring still until the success box appears: **“Wrote 2 NDEF MIME records (ring 128 B + TERA 105 B, counter 0) and verified by read-back: owner …, issuer seal and TERA signature valid.”**
5. Tap **Close** to return to Device. The screen also shows **Local TERA counter**.
6. Repeat with Phone B and Ring B.
7. If NFC is off, the Device screen shows “NFC is turned off on this phone…” and an **Open NFC settings** button; the NFC screen shows the same with an **Open NFC settings** button. Turn NFC on and retry.

### 4.2 Attest ring (TERA counter increments)

1. **Device** tab → tap **Attest ring (TERA increment)**.
2. The screen **“Attest this ring”** opens: “Hold THIS phone's ring to the back of the phone to self-attest and increment its TERA counter.”
3. Hold the same ring to the phone again and keep it still.
4. Expected success: **“Self-attestation passed: TERA counter 0 matched local counter, incremented to 1; new TERA record signed, written and read-back verified.”** The Device screen's **TERA counter** becomes 1 and the Home chip shows **TERA #1**.
5. Run it once more: counter should go 1 → 2. This proves the monotonic counter and write path.
6. If it reports a counter mismatch / tamper (for example “TERA rollback/clone tamper: counter X != local counter Y”), see §8. Do not keep retrying blindly.

### 4.3 Read & verify

1. **Device** tab → tap **Read & verify ring (TERA)**.
2. The screen **“Read a ring”** opens: “Hold a LETHE ring to the back of the phone to read and verify its ring and TERA record.”
3. Hold Ring A to Phone A. Expected success: “Ring verified: issuer seal valid, 128-byte ring payload, TERA signature valid (counter 2), owner …” and info rows **Issuer seal** (“Ed25519 signature valid under pinned issuer”), **TERA counter**, **Identity** (“This is this device's ring”).
4. Tap **Close**. Optionally hold Ring B to Phone A: it verifies as “A different device's ring (verified, not adopted)”.

### 4.4 Ring import (always available)

On the Device screen, the **Import factory-provisioned ring** section has the field **Ring image (256 hex or base64)** and the button **Import ring image**. It is available in both debug and release builds (and on the recovery screen). Use it when you have a ring image provisioned offline.

### 4.5 Other Device actions (only if needed)

- **Provision a new ring for this key** (factory builds only) → dialog **“Provision a new ring?”** → **Provision**. Generates a fresh owner id/recovery hash/issuer signature for the same device key; the old tag must be rewritten with the new ring + TERA.
- **Rotate device identity & ring** → dialog **“Rotate identity & ring?”** → **Rotate**. Deletes the old identity key, creates a new identity (and in factory builds a new ring; in verifier builds the recovery/rotation screen now shows the new device public key and you must import a new ring for it). **Received packages bound to the old device public key will no longer open.** (Code fix during audit remediation.)
- Do **not** use either during the main test.

---

## 5. Transfer flow — happy path

Keep both phones awake. Phone A = sender, Phone B = receiver.

### 5.1 Roles, permissions and entry points

1. **Phone A:** Home → **Send to the other phone**.
2. **Phone B:** Home → **Receive from the other phone**.
3. Android 13+ asks for **Nearby Wi-Fi Devices** when you start Wi-Fi Direct; Android 8–12 asks for **Location**. Allow it. For Wi-Fi Direct discovery, **Location services must be ON** in system settings (even on Android 13+). NFC needs no runtime permission — just make sure NFC is ON.

### 5.2 Pin the other phone's ring over NFC (records sender-reported AOTBC telemetry and checks TERA)

Do this on **both** phones before choosing a link. The button is in section **“2 · Pin the other phone's ring + TERA”**: **Read the other phone's ring (NFC)**.

1. **Phone A:** tap **Read the other phone's ring (NFC)**. The screen **“Read & measure a ring”** opens with: “Hold the OTHER phone's ring to the back of this phone to read it, verify TERA and measure AOTBC.” Reader mode stays active; accelerometer sampling starts as soon as this screen opens, and the screen shows `retries: 0`.
2. Hold **Ring B** (Phone B's ring) steadily to Phone A's NFC antenna and keep both the ring and the phone still until the read completes. The app reads ring + TERA, verifies the issuer seal and TERA signature, checks the TERA counter against the last-seen counter for that ring (lower is rejected; the pin read itself accepts an equal counter — see §7), checks the ring against any imported revocation list, measures tap duration and accelerometer motion variance, and counts retries.
3. On success the NFC screen pins the peer and **closes automatically**, returning to the Transfer screen. Section 2 now shows chips **Peer ring pinned**, **TERA #<counter>**, **AOTBC <score>** and rows **Peer device key**, **Issuer seal**, **TERA counter**, **AOTBC score**, **tap_ms**, **motion_var**, **retries**, **attestation** (`true`). The pin-read TERA counter becomes the stored baseline.
4. Check the hard gates pass (`attestation=true`, `tap_ms` in 50–5000, `motion_var` ≤ 0.5, `retries` ≤ 3). **If the score is ≥ 0.700**, the transfer can proceed to attestation. **If the hard gates pass but the score is below 0.700**, the app marks **“second verification tap” required**: tap the **Second verification tap**/**Repeat second tap** button and read the SAME ring again with a fresh, steadier tap; the second measurement must also pass the hard gates and score ≥ 0.700. If the hard gates fail, the tap is rejected immediately and no extra round is possible; re-read the ring. **Honest caveat:** AOTBC inputs are device-reported and signed; the receiver only recomputes consistency. A malicious peer can fabricate passing values; the extra round is a signed liveness/freshness and transcript-binding control, not a relay/distance proof or an admission security control.
5. **Attest your own ring before starting.** Section 2 shows whether your ring has been attested since the peer was pinned. The other phone recorded the TERA counter it read when it pinned your ring; your session tap must carry a strictly greater counter. Tap **Attest your ring** on each phone, hold that phone's own ring (Ring A on Phone A; Ring B on Phone B) and complete the self-attestation. The section then shows **Attested since pin**. If you start without this, the app blocks with “Attest your ring (TERA) after pinning the other phone's ring…”.
6. **Phone B:** tap **Read the other phone's ring (NFC)** and hold **Ring A** steadily to Phone B. Same expected result (including any second verification tap and Phone B's own-ring attestation).
7. **One physical ring pin authorizes one transfer attempt only.** The pin is consumed when the transfer session starts; a successful, cancelled, failed or authentication-refused attempt all burn it. After **Done**, **Cancel**, or a failure, read the other phone's ring again (and attest your own ring again) before another transfer. Pressing the old **Start** again is refused with a message to re-read the ring.
8. Sanity check: the two pinned device keys must be **different**. If you tapped this phone's own ring, the NFC screen shows **Identity: This is this device's ring**, does not pin, and does not close — tap **Close** and read the OTHER phone's ring.
9. There is no paste-ring fallback and no single-phone simulation in this build. The physical NFC read is the out-of-band pin.

### 5.3 Sender: payload and v2 policy (section “3 · Payload and v2 policy” on Phone A)

1. **Payload:** keep **Sample brief** (default `lethe-brief.txt`) for the first run, or tap **Choose a file** and pick a small test document (text/PDF under a few MB).
2. **Allowed views:** chips **1**, **2**, **3**, **5** — default **1**.
3. **Expiry:** chips **Never**, **1 hour**, **24 hours**, **7 days** — default **Never**.
4. **Time-lock · Not before:** chips **None**, **+1 min**, **+5 min**, **+30 min** — default **None**. `not_before` is computed as now + the selected delay and signed into the policy; the app denies the **view** before it. This is an app-enforced view gate, not cryptographic time-lock: the receiver's KeySlot already holds the package key (the v3 `chainRoot`, or the v2 master for a legacy v2 package) before `not_before`.
5. **Policy note (signed in the envelope):** optional free text (default “One view, then the key is erased.”).
6. **Advanced: add additional recipient policies (carried/signed; not selectable on the peer phone)** (optional, for a second run): toggle the text button; fill **Recipient label (e.g. bravo)**, **Recipient device public key (64 hex)**, **Max views**, **Expiry sec (opt.)**, then tap **Add additional recipient policy**. Added policies appear as chips with a **Remove** button and are signed in the envelope. Note: the primary policy is bound to the pinned peer's device public key, and the receiver always matches that primary policy first; additional policies are carried, signed and shown in the Vault package detail (“Policies: N total”), and are selected only in core/vault tests, not reachable through the two-phone UI. (The UI label was updated during audit remediation to say "carried/signed; not selectable on the peer phone".)
7. The primary policy is bound to the pinned peer's device public key (`recipient_pub`) and its policy digest is mixed into every frame AAD.

### 5.4 Choose the peer link (section “4 · Peer link” on sender / “3 · Peer link” on receiver)

**Option A — Wi-Fi Direct (no router)**

1. Both phones: Wi-Fi ON, Location services ON, permission granted.
2. Both phones: tap the **Wi-Fi Direct** chip.
3. **Phone A (sender):** tap **Host**. It creates a Wi-Fi Direct group and waits.
4. **Phone B (receiver):** tap **Find host phone**, wait for **Nearby Wi-Fi Direct devices**, then tap **Connect to <Phone A device name>**.
5. The group forms; the app derives the socket role from `WifiP2pInfo.isGroupOwner` (group owner listens on TCP `8988`; joiner connects to the group owner address on `8988`). The group owner address and “This phone is GO” appear on screen. The transfer starts automatically once connected.

**Option B — Manual IP / hotspot (fallback; usually the most reliable)**

1. Put both phones on the **same Wi-Fi network or one phone's hotspot** (Phone A's hotspot or Phone B's is fine; a shared router is simplest).
2. Both phones: tap the **Manual IP / hotspot** chip.
3. **Phone A:** tap **Host: start listening**. It listens on port **8988** and shows **This phone's local IP(s)** with rows `IP <address> (port 8988)`.
4. **Phone B:** in **Host IP (joiner enters the host's IP)** replace the pre-filled `192.168.49.1` with Phone A's displayed IP address; leave **Port** at `8988`; tap **Joiner: connect**.
5. If Phone A shows several IPs, use the one on the shared Wi-Fi/hotspot interface (not `192.168.49.1`, which is Wi-Fi Direct's group-owner default).

### 5.5 Wait for handshake and transfer

- The **Transfer status** card appears with a stage chip: **Waiting** → **Connecting** → **Ring-pinned handshake** → **Transferring** → **Done** (or **Failed**).
- Phone A sends signed **Tap1**; Phone B audits issuer seal, tap signature, ±60 s freshness, replay cache, addressing, AOTBC hard gates/score, the signed per-tap TERA proof (peer counter must be strictly greater than its stored last-seen and ≥ the pinned baseline) and ring pin, then answers **Tap2** with the full-transcript challenge response and its own signed TERA proof.
- If either valid tap score is < 0.70, both sides run the **signed extra verification round**: the verifier sends a fresh challenge; the weak tap's owner returns a signed `TapExtraV3` with a fresh measurement/nonce; the exchange runs both directions if both taps are weak and at most two rounds per weak tap. **No session keys exist until it verifies**; a weak score at the final round fails closed. The accepted extras are bound into the v3 master key.
- Phone A audits Tap2 against Ring B's pin. With no extra round, both sides derive keys immediately; with an extra round, they derive after `completeExtraHandshake`. In the default v3 schedule the sender derives `chainRoot`, `manifestKey` and `receiptKey`, seals with the one-way per-chunk ratchet (`fske_ratchet_v3`, 0x03 frames, 168-byte AAD), and signs the PCCP envelope with `schedule = "fske_ratchet_v3"`. A legacy v2 package would use per-chunk HKDF (`LETHE:v2:FSKE`, 0x02 frames, 164-byte AAD; **not forward-secret**). The v3 chain root is retained in the KeySlot for multi-view, so the v3 ratchet is **not unrestricted forward secrecy**.
- Phone B stages the ciphertext, checks size, digest, manifest MAC, envelope signature, pinned sender key, recipient binding, session id, schedule and policy, then **verifies every chunk key/AAD/GCM tag with a discard sink** before sending the authenticated receipt.
- Keep both screens on and both phones awake. On a 1–5 MB file this should complete in seconds; larger files take longer.

### 5.6 Receiver: verify, accept, open once, second attempt denied

1. **Phone B** status chip shows **Awaiting receiver acceptance** and the card shows **Pre-accept verified** plus: “Pre-accept verified: envelope signature + sender pin + manifest MAC + ciphertext digest + every GCM tag (discard-sink pass). MIME type and original size are unverified transport hints; filename comes from the signed envelope.” The summary lists File, Sender signed id, Sender / peer key, Ciphertext, Manifest digest, Manifest MAC, Session id, Selected policy, Recipient pub, Not before, Expiry, Destruction, Note, Transfer.
2. Tap **Accept into this phone's vault**. The ciphertext is stored as a vault package with a fresh receiver-local AndroidKeyStore-wrapped KeySlot. Nothing is decrypted yet. When done, the button changes to **Open received package in the vault**.
3. Tap **Open received package in the vault**. The package detail shows the **Signed access contract · PCCP v2** card with chips **Envelope signature ✓**, **Peer-bound ✓**, **Signed digest = manifest ✓**, **Session-bound ✓**, **Manifest MAC ✓**, **Policy digest ✓**.
4. In the **Cryptographic destruction · KeySlot** card, tap **Take the permitted view (1 left)**.
5. Expected:
   - A **View granted** card appears with **1 of 1** and a **Key destroyed** chip, the granted plaintext preview (for the sample brief) or “Decrypted copy ready · N B”, and “Recovered N B in M frame(s); policy, manifest digest, manifest MAC and every per-chunk ratchet and GCM tag verified.”
   - The per-package wrapping key is destroyed on the final permitted view (alias absence confirmed), the wrapped slot file is 64-byte-overwritten and unlinked, and the in-memory key is wiped (best-effort). The section chip shows **Key destroyed**. **Key destruction only, not plaintext erasure:** the decrypted copy is in app-private `cache/opened/<packageId>/` and opens **only inside LETHE's in-app viewer**; closing the viewer deletes that copy. It is not cleared on backgrounding while the viewer is open; already-viewed plaintext can still be photographed.
   - The action button changes to **Attempt access (key destroyed)**.
   - Tap **View in Lethe** to open the in-app viewer. It renders text/images/PDF/audio/video (other types as a hex dump), with **no share, export, WebView or external-app action**. There is no "Open decrypted copy" or external-viewer button. Closing the viewer (X/back/leaving the package) deletes the cache copy. `FLAG_SECURE` is set on the activity window, so screenshots/screen recording of LETHE are blocked (a camera is not); `SecureWindowInstrumentationTest` asserts the flag.
6. Tap **Attempt access (key destroyed)**. Expected card: **Access denied** with the exact message:
   > **Access denied. Cryptographic key has been destroyed.**
   The button then shows **Attempt access again** (tapping repeats the denial).
7. **Verify ciphertext still on disk, no plaintext left behind:**
   - In the app: the **Ciphertext remains** card shows `payload.enc · first 96 bytes` of hex; the vault list status is **Key destroyed**; **Signed PCCP v2 envelope** → **Show JSON** still shows the envelope.
   - From a PC with the debug APK (optional but good evidence):
     ```powershell
     # list app-private vault and slot dirs (debug build is debuggable)
     adb shell run-as com.projectlethe.app ls -l no_backup/packages
     adb shell run-as com.projectlethe.app ls -l no_backup/slots
     # find the received package id (rx-...) and inspect
     adb shell run-as com.projectlethe.app ls -l no_backup/packages/<pkg-id>
     ```
     Expected: the package dir still contains `payload.enc` (ciphertext), `envelope.json` and `meta.json`; the slot dir has **no** matching `.slot` file (destroyed). The decrypted viewer copy was in `cache/opened/<pkg-id>`; after closing the viewer it should be gone (the viewer close path calls `clearOpenedPackage`). If you need to verify the full cache, tap **Settings → Clear decrypted cache** (or confirm the folder is empty after viewer close); `Settings → Clear decrypted cache` removes `opened/`, `stage/`, `lethe-verify/` and `transfer-verify/`. The already-shown plaintext is outside the erasure guarantee; the ciphertext is not physically erased.

### 5.7 Second run: policy variations (if time)

Repeat §5 with small changes:
- **Second transfer needs a fresh pin and own attestation.** After the first transfer reaches **Done** (or is cancelled/fails), press **Start** again without re-reading the ring: it must be refused because the pin was consumed. Tap **Read the other phone's ring (NFC)** again, then **Attest your ring** again before the second start. A second transfer over the same connection is also refused; use a new session/host or joiner connection.
- **Two views:** set **Allowed views** = 2 on Phone A. Phone B should get two views: first view shows **1 left** (not Key destroyed), second view shows **Key destroyed**, third attempt returns the access-denied line.
- **Time-lock:** set **Time-lock · Not before** = **+1 min** (or **+5 min**) on Phone A. Phone B receives the package normally (**Pre-accept verified**) and accepts it into its vault. The package card/detail shows a **Time-locked** chip and the action button reads **Attempt access (time-locked)**. Tapping it before `not_before` shows a **Could not open package** error card with **“policy not yet valid (time-locked)”**; the view is **not** consumed and the slot stays **Wrapped key slot armed**. After the time passes, re-open the package detail and tap **Take the permitted view (1 left)** — it works normally. (The receiver accepts and stages a valid future-`not_before` package at receipt; the lock is enforced only at view time.)
- **Expired:** **Expiry** = **1 hour**; view before it expires (do not wait an hour unless you want to test expiry cleanup).
- **Multi-policy (display only in this flow):** add an additional recipient policy with another device's public key (or any 64-hex key). The Vault package detail should show **Policies: 2 total (1 primary + 1 additional)** and the additional policy block. As noted in §5.3, the primary policy still matches this receiver.
- **Wrong recipient / wrong key:** not directly settable for the primary policy in the UI (it is pinned to the peer ring's key). The JVM tests cover wrong `recipient_pub` rejection.
- **Wrong ring:** tap **Read the other phone's ring (NFC)** and hold your OWN ring: the screen says **This is this device's ring** and does not pin. Or hold a different valid ring than the one expected by the other phone — Tap1/Tap2 fails with a ring-pin mismatch.
- **Screenshot protection:** while LETHE is foregrounded, try a screenshot/screen recording. `FLAG_SECURE` should block/black it; the instrumentation regression test asserts the window flag. A separate camera can still photograph the screen.
- **Revocation (optional):** generate a signed list with `tools/issuer_cli.py revoke` (or `recover`) for a test ring; import it in **Settings → Revocation list** (paste the signed JSON). Then attempt to pin that ring or start a session with it; it should be rejected. Re-importing a lower epoch or a same-epoch different list should be rejected as rollback/fork. An un-updated phone with no list still accepts the ring — this is the documented offline/opt-in limit.

---

## 6. Vault lock (CoRDe) — duress PIN and reserved package

CoRDe (the internal name for the optional two-PIN vault lock) is **disabled by default** and must be set up explicitly. Do this on **Phone B** (receiver). You need **two packages** in Phone B's vault: one **real** package and one package to reserve as the **decoy** (run the transfer twice, e.g. two different files or the sample brief twice).

> **Privacy note (current tree):** the Settings card is labelled **Vault lock · two PINs + reserved package**, the PINs are **Primary PIN** / **Secondary PIN**, and the reserved package is **Reserved package** (no "duress/decoy" wording in current UI strings). The reserved package is chosen only in the setup card while the lock is off. **Home/top bar hide package metadata while locked**; the Developer route is blocked while locked. On a secondary-PIN unlock, after confirmed destruction the reserved package is **auto-opened into LETHE's in-app viewer** (consuming one view of that package); the cache is cleared before that auto-open so its plaintext is not deleted. **Not undetectable:** the optional lock is procedural, revealing the primary PIN yields the real vault, logs still show a neutral `"Vault maintenance completed (N slot(s) cleared)"`/`"Vault unlocked"`, and app-private storage inspection or device compromise is outside the threat model. The reserved package is validated at setup; if it cannot be opened at duress time (expired/exhausted/corrupt), the real keys stay destroyed and a generic error is shown. On lock/duress the app clears decrypted cache copies, pending receiver keys and staged ciphertext.

1. **Reserve the package and set PINs:** **Settings** (gear) → **Vault lock · two PINs + reserved package** card (shown only while the lock is off).
   - Under **Reserved package**, tap the chip of the package you want as the reserved package. Enabling marks it as the single designated decoy and clears any previous decoy flag.
   - Enter **Primary PIN (min 6 characters)** and confirm in **Confirm primary PIN**; enter **Secondary PIN (must differ)** and confirm in **Confirm secondary PIN** (e.g. `246810` / `135791`). PINs must be at least 6 characters and not all the same character. The reserved package must currently be openable (valid envelope/peer/session/MAC/schedule/payload/policy and a live KeySlot with a view left); setup refuses otherwise without consuming a view.
   - Tap **Enable vault lock** (code-fix label; earlier builds said **Enable CoRDe**). Expected snackbar: **“Vault lock enabled - vault locked; enter a PIN to unlock”**. The vault locks immediately and the Settings card switches to the neutral **Vault lock** card (**Vault lock active** chip, **Lock vault**, **Disable lock**).
   - PINs are stored only as PBKDF2-HMAC-SHA256 verifiers (salted, 120,000 iterations by default); plaintext PINs are never stored or logged. PIN fields use composition-only state (`remember`, not `rememberSaveable`). There is no real unlock throttle/lockout (only a short delay on wrong PIN); short human PINs remain offline-guessable.
2. **Locked vault gate:** go to the **Vault** tab. It shows **Vault locked** with the text “This vault is locked. Enter your PIN to unlock…”, a field labelled **Enter PIN to unlock vault**, and an **Unlock** button. No package list is rendered in Vault/Home/top bar while locked (code fix during audit remediation; verify in your build).
3. **Test the primary PIN:** enter the primary PIN → **Unlock**. Expected snackbar **“Vault unlocked”**; all packages are listed; the vault header shows a **Lock vault** text button; Settings shows the **Vault lock active** chip. Open the real package: it works normally (if already viewed/destroyed, it shows Key destroyed).
4. **Test the secondary (duress) PIN:** tap **Lock vault** (Vault header or Settings), then enter the **secondary PIN** → **Unlock**. Expected:
   - The snackbar is the same neutral **“Vault unlocked”**; the audit log records only the neutral event **“Vault unlocked”**.
   - Every other package's KeySlot was destroyed and confirmed via `destroyAllExceptDecoy(decoyId)` (including a sweep of orphan `.slot` files); the audit log records a neutral **“Vault maintenance completed (N slot(s) cleared)”** (code changed during audit remediation; earlier builds logged "Vault cleanup: N key(s) destroyed").
   - Only the **single reserved package** remains; it was **auto-opened into LETHE's in-app viewer** after confirmed destruction, consuming one view (its ordinary policy still applies). If it had only one view, it is now **Key destroyed**; use a reserved package with two views if you want to open it again. No real package's plaintext is shown.
   - Other packages are hidden; opening one by stale navigation shows **Package not found** (“It may have been deleted or cleared from the vault.”). No real plaintext is shown. Decrypted cache copies, pending keys and staged ciphertext were cleared on lock/duress.
5. **Verify the other keys were destroyed:** tap **Lock vault**, then unlock with the **primary PIN** (normal vault). The other packages now show **Key destroyed**; opening one shows **Attempt access (key destroyed)** → **Access denied. Cryptographic key has been destroyed.** The reserved package's state depends on its view budget (auto-open consumed one view; a 1-view reserved package is destroyed, a 2-view one still opens once). From a PC: `adb shell run-as com.projectlethe.app ls -l no_backup/slots` should show the other packages' slots gone and the reserved package's slot present only if it still has views.
6. **Test a wrong PIN:** lock the vault and enter a wrong PIN → snackbar **“Incorrect PIN”**; stays locked, no destruction, no package list. (Corrupt CoRDe state also fails closed: the vault stays locked and no PIN can unlock it.)
7. **Disable the lock (optional cleanup, R1):** Settings → **Vault lock** card → **Disable lock** → dialog **“Disable vault lock?”** with a **Current PIN** field (composition-only state) → enter the **current primary/real PIN** → **Disable**. Only the real PIN removes the lock; entering the secondary PIN or a wrong PIN is rejected with **“Incorrect PIN”** and the lock stays active (nothing is disabled or unlocked). **Audit note:** this rejection distinguishes the duress PIN from the real one to an observer (the lock cannot be disabled with duress but the same PIN just unlocked the vault). A successful disable clears the PIN verifiers and reserved flag and unlocks the vault normally; existing packages/keys are unchanged.

> **Honest limits:** CoRDe/vault lock is procedural and **not undetectable**. A coercer who demands and receives the primary/real PIN gets the real vault. The reserved package must look plausible; auto-open consumes a view and is subject to its policy. Setup is explicit and off by default. No coercion/usability study has been done. A coercer inspecting app storage sees destroyed keys; the disable flow distinguishes duress; no unlock throttle. App-private storage inspection or device compromise is outside the threat model. The reserved/real keys use the same Keystore-wrapped slots and release hardware policy (TEE/StrongBox required on release).

---

## 7. TERA negative tests (rollback / missing record)

Do these only if you have a spare NTAG215 or are comfortable re-writing a ring (you can always re-write the ring from the Device screen, but the TERA local counter must stay consistent with the tag).

### 7.1 Missing TERA record

1. Create a tag that carries **only** the `application/vnd.lethe.ring` record (no `application/vnd.lethe.tera`), for example by writing a ring with an older v1 tool. If you have no way to make one, skip this and note “not tested”.
2. On the other phone, tap **Read the other phone's ring (NFC)** and present that tag. Expected: the read fails with **“Tag is missing the required TERA attestation record”**; the NFC screen shows “That tap did not complete. Hold the ring steady and try again.”, increments `retries`, and **does not pin** the ring. (The UI rejects the read; there is no `attestation=false → score 0.6` path. In the current v3 product every tap also carries `meta.tera` and the core audit requires it; the historical v2 "core does not consult TERA" text is superseded.)

### 7.2 Rollback / stale copy (requires a copied tag)

1. Copy Ring B's tag at counter c to a spare NTAG215 (or keep an image you can restore). You now have an “old copy” at counter c.
2. On Phone B, **Attest ring (TERA increment)** to move the real Ring B to counter c+1 (and write it back).
3. On Phone A, **Read the other phone's ring (NFC)** and read the **real Ring B** (counter c+1). This pins it and records `lastSeen = c+1` for Ring B's `ring_hash`.
4. Still on Phone A's NFC screen (tap **Read the other phone's ring (NFC)** again to reopen), present the **old copy** (counter c). Expected error: **“TERA rollback detected: counter c < last seen c+1”**; the read fails and the old copy is **not** pinned. **Note (audit UX finding):** the current code performs the last-seen check in `pinPeerRingV2` after the NFC screen reports success and closes, so the error may appear only as a transient snackbar on the Transfer screen rather than inline — watch for it; if your build shows it inline, use that. (The last-seen counter only rises when this phone successfully reads that ring, so you must read the newer ring before the old copy for the rollback check to trigger.)
5. Read the real Ring B again (counter c+1): accepted. **The pin read accepts equal counters** (strict `<` check); first contact is TOFU (accepts any/stale counter). TERA is device-self-signed, not issuer-signed, and the tag is rewritable — it is rollback evidence, not clone prevention.

### 7.2a Per-tap TERA and own attestation (v3)

1. Pin the peer ring at counter c on Phone A. The app records c as the baseline. Before starting, Phone A must **Attest your ring** so its own counter advances; the transfer screen shows **Attested since pin**. If you try to start without it, the app refuses with the own-attestation message.
2. On Phone B, **Attest ring** once (or more) so its counter is c+1; do the same on Phone A for its own ring. Start the transfer. The peer audit requires the tap's `meta.tera` counter to be strictly greater than the last-seen counter and at least the pinned baseline; a tap carrying the old counter c (or a replayed signed tap) is rejected fail-closed. A valid session tap carries a counter above the baseline; if you re-use the same pin/counter without a new attestation, the start is blocked before any session.
3. A copied tag that only has counter c cannot satisfy the session's strict `>` rule; it can still be accepted by a **new** peer's first pin read (TOFU) — that is the documented clone/TOFU window, not a clone prevention guarantee.

### 7.3 Clone window (honest limit — expected to be accepted)

1. Copy Ring B's tag at counter c to a second tag; present either copy to a **new** peer phone that has never seen Ring B before Phone B's next attestation. The pin read is expected to accept it (TOFU); the session tap still requires a counter above the baseline and a valid tap signature, which a bare tag copy does not provide. TERA does not prevent a simultaneous clone made before the next increment.
2. After Phone B attests to c+1 and the peer reads the new tag, presenting the old copy should be rejected as in 7.2. A per-tap session with the old counter is rejected by the strict `>` rule.

Record the counters and exact error messages for §12.

---

## 8. Troubleshooting — TERA and NFC

| Symptom | Likely cause | Fix |
|---|---|---|
| “No NFC reader is available on this device…” | Phone has no NFC adapter | Use NFC-capable phones. |
| “NFC is turned off…” / **Open NFC settings** | NFC disabled | Enable NFC in system settings, come back; reader mode restarts on resume. |
| “Tag is not NDEF-formatted” / “Tag is neither NDEF-formatted nor NDEF-formattable” | Fresh tag not formatted, or locked | Use a fresh NTAG215; the app can format NDEF-formatable tags. Locked tags cannot be written. |
| “Ring tag is read-only” | Tag lock bits set | Use a writable NTAG215; a locked tag can still be read but not re-written/attested. |
| “Ring tag is too small: need … B, tag has … B” | Not an NTAG215 (e.g. NTAG213 has less memory) | Use NTAG215 (504 B user memory); two records need well under 504 B. |
| “Expected one or two NDEF records on the ring” / “Unexpected ring MIME type” | Tag has other NDEF data, or an old v1 ring only | Re-write the tag from the Device screen; or use a blank tag. |
| “Tag is missing the required TERA attestation record” | Tag holds only the 128-byte ring record (v1 format) | Re-write the ring from the Device screen (**Write ring + TERA to NFC tag**), then attest. |
| “TERA rollback detected: counter X < last seen Y” | You presented an old copy of the ring, or re-wrote the tag with a lower counter after a peer saw a higher one | Present the current tag after attesting; if you re-provisioned the ring (new owner id), the ring hash changed so the peer must read the new ring. |
| “TERA rollback/clone tamper: counter X != local counter Y” | Owner self-attest saw a counter that does not match this phone's local counter (tag swapped/restored/written elsewhere). If the tag was validly written at local+1 (interrupted prior attestation after write/read-back failure), code now repairs the local counter; other mismatches still fail closed. | Use the phone that owns the ring and the tag it last wrote; re-provision a fresh ring for this phone if the tag state is lost, then rewrite and attest. |
| “This tag is not this phone's ring — refusing to attest another device's tag” | You presented the other phone's ring to **Attest ring** | Attest only your own ring on your own phone. |
| “that is this phone's ring - read the OTHER phone's ring” / screen says **This is this device's ring** | You tapped your own ring during peer pin | Tap **Close** and read the other phone's ring. |
| Read does nothing / phone doesn't react | NFC off, wrong spot, thick case, ring too small antenna | Enable NFC; remove case; move the ring slowly over the upper back; hold still for 1–2 s. |
| Write fails or read-back mismatch | Ring moved during write, tag marginal | Hold still; retry; try another NTAG215. |
| NFC works on one phone but not the other | OEM antenna position / case | Try different ring positions; note phone model. |

---

## 9. Troubleshooting — Wi-Fi Direct and manual IP

| Symptom | Check / fix |
|---|---|
| Permission prompt denied | System Settings → Apps → LETHE → Permissions → allow **Nearby Wi-Fi Devices** (Android 13+) or **Location** (Android 8–12). The app reports “Wi-Fi Direct permission denied — use Manual IP / hotspot instead”. |
| “Location services must be on for Wi-Fi Direct peer discovery…” | Turn on system **Location** (not just the app permission). |
| “Wi-Fi Direct is not supported on this phone…” | Use **Manual IP / hotspot**; some OEMs disable Wi-Fi Direct. |
| **Find host phone** is disabled | You must pin the other phone's ring first (section 2). |
| Peer list empty | Host must tap **Host** first; both Wi-Fi on; Location on; retry **Find host phone**; move phones close; remove any stale group by toggling Wi-Fi. |
| Wi-Fi Direct connects but socket hangs | OEM group-owner quirks; cancel, retry; fall back to Manual IP/hotspot. |
| Manual IP: joiner cannot connect | Both phones on the **same** Wi-Fi/hotspot; host tapped **Host: start listening**; you replaced the default `192.168.49.1` with the host's shown **This phone's local IP(s)** address; port **8988**; disable VPN; disable AP/client isolation on the router/hotspot; turn off mobile data on the joiner if it tries to route over cellular. |
| Hotspot client isolation blocks phones | Some hotspots isolate clients; use a shared router or Phone A's hotspot where the host is the hotspot. |
| Host shows several IPs | Pick the IPv4 address on the shared Wi-Fi/hotspot interface (often `192.168.x.x` or `172.20.10.x`); ignore `127.0.0.1`/cellular. |
| Transfer fails with “peer link read/write failed” | Link dropped; keep both screens awake and near the router; cancel and retry. |
| Sender says Done but receiver has nothing | Look at the receiver's screen; the package is only staged until **Accept into this phone's vault**. |

---

## 10. Clock sync and AOTBC expectations

### 10.1 Clock sync

- Tap freshness is **±60 seconds** between the two phones (`TP_WINDOW = 60`). Both phones must have automatic date & time enabled (network time). If one phone's clock is off by more than 60 s, the receiver rejects Tap1 as **stale** (or the sender rejects Tap2). Sync both clocks before testing and note any skew.
- Policy time-lock (`not_before`) and expiry (`expires_at`) also use the device wall clock. Do not test time-lock with a badly skewed clock.

### 10.2 AOTBC formula and what to expect

The admission score is:

```
s_dur = 1.0 if 80 <= tap_ms <= 1500, else max(0, 1 - dist(tap_ms, [80,1500]) / 3000)
s_mot = 1 / (1 + 4 * motion_var)          # population variance of |accelerometer|
s_ret = max(0, 1 - 0.15 * retries)        # failed taps on the NFC peer-read screen
s_att = 1.0 if attestation valid else 0.0 # true only when issuer + TERA verified
score = round3(0.20*s_dur + 0.20*s_mot + 0.20*s_ret + 0.40*s_att)
```

Threshold: **0.70**, with **hard range gates**: `attestation == true`, `tap_ms` in [50, 5000], `motion_var` ≤ 0.5, `retries` ≤ 3. The hard gates fail closed immediately (no extra round). **A valid-gate score below 0.70 is not an immediate hard failure:** the app requires a **second verification tap** (fresh NFC read, fresh measurement ≥ 0.70) before starting; the session then runs the signed AOTBC extra round, which uses that fresh measurement for the weak tap direction and requires it to score ≥ 0.70. The score is never an HKDF input by itself; when an extra round runs, the transcript hash of the signed extras is bound into the v3 master. **`meta.aotbc` is mandatory on every tap** (the legacy `trust_score`-only path is removed): strict decode rejects missing/malformed `aotbc`; audit requires `trust_score` in [0, 1], recomputes the score from the four components and requires `abs(score - trust_score) < 0.0005`. Missing/malformed/out-of-range metadata fails closed; a valid weak score triggers the extra round (the legacy v2 wrapper without extra support fails closed). The UI records `tap_ms` from the NFC tag callback start to read completion, `motion_var` from the Android accelerometer collector while the **Read & measure a ring** screen is open, `retries` from failed taps on that screen, and sets `attestation=true` only after the issuer seal and TERA signature verified (the read requires TERA). **These values are sender-reported/self-signed and the receiver only recomputes consistency; AOTBC is heuristic telemetry, the extra round is liveness/freshness/transcript binding, neither is a physical-tap/relay/distance security control, and weights are not independently calibrated.**

| Case | Expected score | Outcome |
|---|---|---|
| Steady tap, 80–1500 ms, still phone (motion_var ≈ 0.02), 0 retries, valid TERA | ≈ 0.985–1.0 | **Pass** |
| Steady tap, valid TERA, slight hand motion | typically > 0.90 | **Pass** |
| Tap too fast (< 50 ms) or too slow (> 5000 ms), valid TERA | hard range gate rejects | **Fail-closed** (hard gate added during remediation) |
| Valid gates but score < 0.70 (e.g. 0.677) | below threshold | **Second verification tap required**; then the session's signed extra round uses the fresh measurement; no keys until it verifies |
| Missing/invalid TERA record | NFC read is rejected before pinning (“Tag is missing the required TERA attestation record”) and `retries` increments; there is no core `attestation=false` score-cap path | **Fail-closed** — no pin / no session |
| Many failed reads while moving (> 3 retries or motion_var > 0.5) | hard gates reject | **Fail-closed** at the local gate/audit |
| Wrong/missing AOTBC fields or inconsistent `trust_score` | validation error | Rejected at decode/audit |
| Malicious peer with its own key | can sign fabricated passing values | **Accepted** — the heuristic does not authenticate the physical tap; the extra round does not fix that; see AUDIT_SUMMARY_V2.md |

So: **if AOTBC fails on a normal steady tap with a freshly written ring, check that the ring carries a valid TERA record and that the read succeeded without retries.** For a valid-but-weak score, use the **Second verification tap** flow rather than re-pinning from scratch; for hard-gate failures, close and reopen the NFC screen to reset the retry count, keep the phone still from the moment the screen opens, and record the displayed `tap_ms`, `motion_var`, `retries`, `attestation` and score. Remember that the extra round needs a fresh signed measurement on the phone whose tap is weak; if the other phone's pin score was strong, it may still be the verifier and will send fresh challenges.

---

## 11. What to do if something fails

1. **Do not repeatedly reset identity or clear app data** until you have captured the error; the log may be lost.
2. **Screenshots of the app are blocked by `FLAG_SECURE`**; use the on-screen error text, the in-app audit log, and `adb logcat` instead. (This block is expected; if a screenshot succeeds, record that as a `FLAG_SECURE` failure.) A photo of the screen with another camera is possible but should only be used for test evidence, not as a security control.
3. Copy the audit log (see §12).
4. Note the step number in this guide, the phone (A/B), and the time.
5. If the app crashed, capture logcat (`adb logcat -d > crash.log`).
6. Retry once after checking the obvious cause in §8/§9. If it still fails, stop and report — a reproducible failure is valuable evidence.

---

## 12. Capturing logs and evidence

**In-app audit log (both phones):**

1. **Settings** → **Developer mode** switch ON. The **Developer** tab appears in the bottom bar.
2. **Developer** tab → **Audit log** card → tap **Copy**. Paste it into a note/file. The log contains protocol events and non-secret metadata only — never private keys, session keys, plaintext or PINs.

**Developer suites (optional on-device evidence):** on the **Developer** tab, run **v2 invariants (22)**, **v2 attack battery (30)** and **v2 Python vectors (14)** with the **Run** buttons; expected chips are 22/22, 30/30 and 14/14. The Developer route is blocked while the vault is locked. The v3 suite is verified by the JVM/instrumentation tests and the Python v3 harness; the current Developer screen does not have a separate v3 vector button. On the debug factory build the v1 reference suites are shown below for comparison; they are hidden in verifier/release builds because v1 selftests require factory ring provisioning. **Run 4 sizes** runs the v2 file-flight benchmark (0.1, 1, 5, 20 MiB, local files only).

**From a PC with the debug APK (`adb`):**

```powershell
# Audit log file directly (debug build only; run-as works on debuggable builds)
adb shell run-as com.projectlethe.app cat no_backup/audit.log > phoneA-audit.log

# Crash / system logcat
adb logcat -d > phoneA-logcat.log

# Vault + slot directory state after the one-view erasure
adb shell run-as com.projectlethe.app ls -l no_backup/packages
adb shell run-as com.projectlethe.app ls -l no_backup/slots
adb shell run-as com.projectlethe.app ls -l cache/opened
```

(Repeat with `adb -s <serial>` for the second phone.)

**Evidence to send back:**

- Phone A / Phone B: model, Android version, app version (`2.0.0-debug`), build hash if available.
- Which build: debug factory or release verifier; for release, the operator anchor rebuild status, phone API/SoC, whether the identity reports TEE/StrongBox, and the BiometricPrompt result.
- Ring labels (A/B) and tag type (NTAG215), plus any spare tag used for rollback.
- Link used: Wi-Fi Direct or Manual IP / hotspot.
- **Screenshots are blocked by `FLAG_SECURE`** (expected). Capture equivalent evidence from audit logs, `adb` directory listings and written notes of the on-screen text: Home device card (TERA #), Device before/after **Attest ring (TERA increment)**, Transfer pinned peer chips + AOTBC rows + **Attested since pin**, second-verification-tap state (if used), receiver **Pre-accept verified**, Vault package detail, **View granted** + **Key destroyed** + **View in Lethe** (in-app viewer), **Access denied** line, **Vault locked** gate, primary-PIN vault, secondary-PIN auto-open viewer (neutral wording), time-lock denial, TERA rollback rejection. A camera photo of the screen is acceptable test evidence but does not test `FLAG_SECURE`.
- Both audit logs (`phoneA-audit.log`, `phoneB-audit.log`).
- The completed acceptance checklist below with pass/fail and notes.
- Any logcat crash file, exact error text, timestamp (with timezone), and whether it reproduced.

Do **not** send real secrets or personal files; use test files only.

---

## 13. Acceptance checklist

Tick each item; add notes/evidence (app screenshots are blocked by `FLAG_SECURE`; use audit logs, `adb` listings and written text; a camera photo does not test `FLAG_SECURE`). “Pass” means observed on the physical hardware in tonight's run.

| # | Step | Expected result | Pass/Fail | Notes / evidence |
|---|---|---|---|---|
| 1 | Install debug APK on both phones | App launches; the **Security & limits** card is present; installed `versionName` is `2.0.0-debug` (verify via package manager; no in-app version label) | | |
| 2 | First launch identity + ring (debug factory) | Home shows Ring attested, TERA #0, 128 / 504 B; Device shows **Factory provisioning enabled** | | |
| 3 | **Write ring + TERA to NFC tag** on Phone A (Ring A) | “Wrote 2 NDEF MIME records (ring 128 B + TERA 105 B, counter 0) and verified by read-back…” | | |
| 4 | **Write ring + TERA to NFC tag** on Phone B (Ring B) | Same success for Ring B | | |
| 5 | **Attest ring (TERA increment)** on both phones | “Self-attestation passed: TERA counter 0 … incremented to 1”; repeat → 2 | | |
| 6 | **Read & verify ring (TERA)** | Issuer seal valid, TERA valid, counter shown, Identity says this device's ring | | |
| 7 | Permissions granted | Nearby Wi-Fi Devices / Location allowed; Location services on | | |
| 8 | Phone A Send: payload + policy | File selected, Allowed views / Expiry / Time-lock shown; defaults 1 view, Never, None | | |
| 9 | Phone A **Read the other phone's ring (NFC)** with Ring B | Screen closes; **Peer ring pinned**, TERA #, hard gates pass; AOTBC ≥ 0.700, or a **second verification tap** (fresh read, ≥ 0.700) is required and recorded | | |
| 10 | Phone B **Read the other phone's ring (NFC)** with Ring A | Same result on Phone B | | |
| 10a | Own-ring attestation on both phones | **Attest your ring** advances the counter; Transfer shows **Attested since pin**; trying to start before it is refused with the own-attestation message | | |
| 10b | One pin per transfer | After Done/cancel/failure, pressing Start without a new ring read is refused; a fresh **Read the other phone's ring** + **Attest your ring** is required for the next transfer | | |
| 11 | Link established (Wi-Fi Direct **Host**/**Find host phone**/**Connect to …**, or Manual IP **Host: start listening** / **Joiner: connect** on port 8988) | Status moves through handshake to transfer | | |
| 12 | Tap1/Tap2 handshake + transfer | Sender **Done**; receiver **Awaiting receiver acceptance** with **Pre-accept verified**; if a valid tap scored < 0.700, the signed extra round runs and no keys are used until it verifies | | |
| 13 | **Accept into this phone's vault** | Button changes to **Open received package in the vault**; package in Vault with status **Sealed** | | |
| 14 | **Take the permitted view (1 left)** | **View granted** 1 of 1, **Key destroyed** chip; slot row says deletion confirmed; **View in Lethe** is offered (no external viewer) | | |
| 14a | In-app viewer and cache | **View in Lethe** opens the in-app viewer; text/image/PDF/audio/video renders in-app; no share/export/external app; closing the viewer removes `cache/opened/<pkg-id>` | | |
| 14b | `FLAG_SECURE` | Screenshot/screen recording of LETHE is blocked or black; no screenshot evidence is available (use logs). A camera photo is not blocked | | |
| 15 | Second access: **Attempt access (key destroyed)** | **Access denied** card with exact text “Access denied. Cryptographic key has been destroyed.”; button becomes **Attempt access again** | | |
| 16 | Ciphertext remains / no plaintext after viewer close or clear | **Ciphertext remains** shows payload.enc; `no_backup/slots` has no `.slot`; `cache/opened` empty after viewer close (and after Settings → Clear decrypted cache) | | |
| 17 | Time-lock (optional): send with **Time-lock · Not before** = +1 min, accept on Phone B | Card/detail shows **Time-locked**; **Attempt access (time-locked)** shows "policy not yet valid (time-locked)" without consuming/destroying the slot; after the time passes the view works | | |
| 18 | Vault lock: Settings → select **Reserved package** chip, enter Primary PIN (min 6) + Confirm, Secondary PIN + Confirm, **Enable vault lock** | Snackbar "Vault lock enabled - vault locked; enter a PIN to unlock"; Settings switches to neutral **Vault lock** card; Vault tab shows **Vault locked** gate; Home/top bar show no package list | | |
| 19 | Primary PIN + **Unlock** | "Vault unlocked"; all packages visible; **Lock vault** button; real package opens normally | | |
| 20 | **Lock vault** + Secondary PIN + **Unlock** | Same neutral "Vault unlocked"; other keys destroyed ("Vault maintenance completed (N slot(s) cleared)"); the reserved package is auto-opened in the in-app viewer (one view consumed); no real plaintext | | |
| 21 | Lock + primary PIN again | Other packages show **Key destroyed**; opening gives access-denied line; reserved package opens only if its view budget remains (1 view consumed by auto-open) | | |
| 22 | Wrong PIN | "Incorrect PIN"; stays locked; no destruction; no package list | | |
| 22a | Disable lock (optional): Settings → **Disable lock** → **Current PIN** = secondary PIN or wrong PIN | "Incorrect PIN"; lock remains active, nothing disabled/unlocked (note: this distinguishes duress from real PIN to an observer) | | |
| 22b | Disable lock: Settings → **Disable lock** → **Current PIN** = primary/real PIN → **Disable** | Lock cleared, vault unlocks normally, existing packages/keys unchanged | | |
| 23 | TERA missing record (optional) | NFC read rejected with "Tag is missing the required TERA attestation record"; not pinned | | |
| 24 | TERA rollback (optional, spare tag; read new ring first) | "TERA rollback detected: counter c < last seen c+1"; old copy not pinned; pin read still accepts equal counters | | |
| 24a | Per-tap TERA (optional) | A session tap must carry a `meta.tera` counter strictly greater than last seen and ≥ pinned baseline; without a fresh own attestation the start is blocked; a stale/replayed TERA tap fails closed | | |
| 25 | Clock sync / stale tap (optional) | ±60 s enforced; stale tap rejected | | |
| 26 | Developer suites (optional) | v2 invariants 22/22, attack battery 30/30, Python vectors 14/14; v1 suites only on debug factory builds; Developer blocked while locked; no separate v3 vector button on-device | | |
| 27 | Audit logs + evidence captured | Screenshots are blocked by design; send audit logs, `adb` listings and written/photo evidence with this checklist | | |
| 28 | Revocation (optional) | Import a signed list that revokes a test ring; that ring is rejected at pin/session; rollback/fork lists rejected; an un-updated phone still accepts the ring | | |
| 29 | Release hardware/biometric (optional) | Release on API 33+ TEE/StrongBox: identity succeeds; API 26–32/non-hardware: fail-closed message. Release transfer/ring write/attest shows a real BiometricPrompt; cancel denies; debug bypasses the prompt. Stock release will not accept debug-factory rings (separate anchor). Record the observed result, not an assumption | | |

---

## 14. What is real vs what remains untested

**Current verified evidence (2027-01-02):** **164/164 JVM tests (17 suites)**;
**68/68 instrumentation tests (14 classes)** on API 34 emulator
(`lethe_api34(AVD) - 14`; 0 failures/errors/skipped); Python **v2 33/33** and
**v3 10/10**; archived offline revocation/recovery CLI **130/130**;
`lintDebug` **0 errors / 14 warnings**; v2 vectors 816,305 B SHA-256
`4e109aa6156e6f3133a962836d48890d87c43d651331a6c86c1a743079c053ea` (unchanged);
v3 vectors 839,547 B SHA-256
`97436a83ea42f1cc0b5156b0eb16a77aa2e7975ecf53d74b4c4a9a6243f44e06`; debug and
release APKs built (current hashes in `STATUS.md`/`TESTING.md` and
`docs/test-results/final-apk-sha256.txt`; the debug APK may be rebuilt after
the last UI commit). Release contains **no factory seed** hex/bytes and no
debug test issuer public key (release scan: 0/0/1 expected anchor hit), but
assets still contain public v1/v2/v3 vector-fixture seeds. The debug APK
contains the documented debug factory seed in DEX (expected). Release is
debug-signed. Current v3 coverage: `V3ProtocolTest` 9, `V3ExtraTeraTest` 6,
`RealSessionV3ExtraTeraTest` 11, `TeraTapBindingTest` 6, `RevocationV3Test` 7,
`V3SelfTestTest` 2, `RealSessionHardeningTest` 4, `ReplayHardeningTest` 4,
`CeremonyGrantTest` 11; instrumentation includes `VaultV3IntegrationTest` 5,
`OneCeremonyPerTransferInstrumentationTest` 2,
`SecureWindowInstrumentationTest` 1, `VaultInAppOnlyTest` 2,
`VaultCoRDeIntegrationTest` 6, `RevocationStoreInstrumentationTest` 4.
Historical baseline numbers (85/85, 39/39, 146/63, the old APK hashes and the
"no FLAG_SECURE / cache persists until manual clear / no ratchet / CoRDe does
not auto-open / FileProvider" statements) are **superseded** and must not be
quoted as current. Evidence: `android/docs/test-results/`,
`app/build/test-results/testDebugUnitTest`,
`app/build/outputs/androidTest-results/connected/debug/`, and
[TESTING.md](TESTING.md)/[STATUS.md](STATUS.md).

**Implemented and evidence-backed, but not hardware-validated:** two-record
NDEF ring+TERA write/read-back on NTAG215; TERA counter increments, rollback
rejection, interrupted-attestation repair and per-tap `meta.tera` on real
tags; accelerometer AOTBC on a real hand-held tap; the second-verification-tap
flow; Wi-Fi Direct group formation/discovery and a two-phone transfer; the
full two-phone UI flow; real AndroidKeyStore TEE/StrongBox Ed25519 on a
release build (API 33+); a real BiometricPrompt/device-credential prompt;
physical release on API 26–32 failing closed; the in-app viewer's
text/image/PDF/audio/video rendering and malformed-file handling; a real
`FLAG_SECURE` screenshot/recording block; and revocation import/session
rejection on two phones. The emulator has no NFC, reported `software`
identity, and covered only loopback TCP (not Wi-Fi Direct). **No physical
hardware run exists yet.**

**Explicit non-claims (current):** no Tamarin/formal verification (the draft
model is not machine-checked; no games/proofs); no post-quantum security; no
physical flash sanitisation / NIST SP 800-88 claim (logical key destruction in
a cooperating runtime; 64-byte slot prefix + unlink; cache copy deleted on
viewer close but not on backgrounding while the viewer is open; already-shown
plaintext can be photographed); no unconditional TEE/StrongBox claim (release
*requires* TEE/StrongBox on API 33+, but no real-device run exists and the
emulator reported `software`); no Keystore-enforced biometric claim (the
prompt is app-level, no `CryptoObject`/user-auth-bound key); AOTBC is a
sender-reported heuristic, spoofable by a key-owning peer, with arbitrary
uncalibrated weights and hard gates; the signed extra round is liveness/
freshness/transcript binding only and is not a relay/distance proof; TERA is a
device-signed counter with TOFU first contact and equal counters accepted at
pin reads (strict `>` only at v3 session taps), **not clone prevention**;
CoRDe/vault lock is procedural and not undetectable (revealing the primary/real
PIN yields the real vault; auto-open consumes a view; static copy/logs/Dev/
Settings have limits; no coercion study); "time-lock" is an app-enforced view
gate with the key already held, not cryptographic timed-release; the v3
ratchet retains `chainRoot` in the KeySlot for multi-view, so it is **not
unrestricted forward secrecy** (the v2 schedule is not forward-secret at all);
the release issuer-anchor split is real, but the default release anchor has no
live private key, release is debug-signed, and the debug factory key is public
test material — not a production trust anchor; CoRDe has no unlock throttle;
identity reset clears TERA counters including peer last-seen; and device
compromise/malware/memory dumps are out of scope. "One pin per transfer",
"one session per connection", "in-app-only viewer", cache clearing and
`FLAG_SECURE` are app-layer controls a modified app can bypass.
