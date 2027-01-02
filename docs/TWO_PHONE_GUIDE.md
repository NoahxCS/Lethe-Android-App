# Two-phone LETHE — operator guide

**Version:** 2027-01-02 · **App:** LETHE v2/v3, `com.projectlethe.app`, `versionName 2.0.0` (versionCode 3) · **Scope:** real two-phone transfer with physical NFC ring pinning, TERA attestation, Wi-Fi Direct or manual-IP TCP link, receiver-side vault enforcement, in-app-only viewing.

> **Hardware status, stated plainly.** The link, ring-pin validation, tap handshake, envelope, receiver vault, in-app viewer wiring, one-pin-per-transfer logic and `FLAG_SECURE` flag are covered by JVM and API 34 emulator instrumentation tests (164/164 JVM, 68/68 instrumentation, 14 classes, including `OneCeremonyPerTransferInstrumentationTest` against the real `LetheViewModel`; see [TESTING.md](TESTING.md)). The emulator has no NFC and did not test Wi-Fi Direct; the loopback tests are one emulator over `127.0.0.1`. **Physical NTAG215 reads/writes/attestation and Wi-Fi Direct group formation/discovery have not been tested on two physical phones in this build.** The steps below are what to run on them. Do not treat a successful emulator run as proof that a particular phone's NFC antenna or OEM Wi-Fi Direct stack works.

## 1. What you need

- Two Android 8.0+ (API 26+) phones with NFC, Wi-Fi and (for the Wi-Fi Direct join path) Location services.
- Two NTAG215 rings. One ring is written per phone; the two images are different because each ring is bound to that phone's device key.
- The **debug factory** APK (`app-debug.apk`, factory-enabled, documented test issuer seed) on both phones, or release-verifier builds with rings provisioned by the offline authority matching the release anchor. For the POC two-phone run, debug factory builds are the intended path.
- Optional: a shared Wi-Fi network or phone hotspot for the manual-IP fallback.

## 2. One-time setup on each phone

1. Open the app and accept the device identity and ring creation. The **Device** screen shows the current name, the device key, the ring's full 128-byte hex image and the TERA counter.
2. On **Device**, tap **Write ring + TERA to tag** and hold that phone's NTAG215 ring to the NFC antenna. The app writes the ring NDEF record (`application/vnd.lethe.ring`, 128 bytes) plus the signed TERA record (`application/vnd.lethe.tera`, 105 bytes) and reads both back to verify them. Move the ring away after success.
3. Label the rings physically (A for phone A, B for phone B). Do not use phone A's ring on phone B unless you deliberately re-provision it for phone B's device key.
4. Tap **Attest ring (TERA)** once to see the counter increment. To make the two phones distinguishable in the UI, rename one on **Device**; names are labels, the ring's device key is the security identity.

The debug factory issuer seed is embedded in the debug APK as **public test material**. These are demo rings accepted by debug builds only, not a production factory trust chain. Release builds pin a separate anchor and cannot mint rings.

## 3. One ring read = one transfer

**This is the core rule of the current app:** one NFC read of the other phone's ring authorises **exactly one file transfer**. The pin is not reusable.

- When a transfer starts, the phone consumes the complete pin — peer ring, TERA baseline, AOTBC measurement and any extra verification tap — and clears it from the visible transfer state.
- The pin stays spent on **every** terminal path: success, cancel, discard and failure. A second transfer cannot start with the old pin; the session object and connection also refuse to carry a second transfer.
- The transfer screen then shows **Ring pin used** and changes the read button to **Read the ring again**. A fresh NFC read of the other phone's ring is required before the next transfer.
- Starting a transfer also requires **your own ring's TERA attestation since the pin**. Tap **Attest your ring** after both rings are read; the other phone rejects a tap whose TERA counter has not advanced above the baseline it pinned.

## 4. Pin the other phone's ring and attest your own ring

Do this on **both** phones before starting the link.

1. Phone A: **Home → Send to the other phone** → role **Send**.
2. Phone B: **Home → Receive** → role **Receive**.
3. On phone A, under **Pin the other phone's ring**, tap **Read the other phone's ring** and hold **phone B's ring (B)** to phone A's NFC antenna. The app verifies the issuer seal and revocation status, rejects its own ring, checks the TERA counter does not go backwards, collects local AOTBC telemetry, and shows **Peer ring pinned** with the peer's device key.
4. On phone B, do the same with **phone A's ring (A)**.
5. **On both phones:** tap **Attest your ring** so each phone's TERA counter is above the baseline the other phone pinned. The chip should read **Attested since pin**. Without this, starting is refused with an "Attest your ring (TERA)" message.
6. Check that each phone shows the other's device key. The pinned ring image is the only expected peer identity for the session. A different ring — including an attacker's validly issued ring — makes Tap1 or Tap2 fail.

There is no peer ring-paste fallback in the current app; the NFC read is the out-of-band pin. (Own-ring image import remains available on **Device** for provisioning a verifier build.)

If the AOTBC score is below 0.70 after the hard gates pass, the screen asks for a **Second verification tap** on the same ring. The extra tap is a fresh liveness/freshness check and is bound into the session keys; it is **not** a distance proof.

## 5. Choose the peer link

The link is untrusted. Only signed taps, the signed PCCP envelope and AES-256-GCM ciphertext travel over it. HELLO/READY names are informational.

### Option A — Wi-Fi Direct (no router)

1. Both phones: turn **Wi-Fi on**. Turn **Location services on** (required for peer discovery even on Android 13+).
2. Phone A: tap **Host**. Android 13+ asks for **Nearby Wi-Fi Devices**; Android 8–12 asks for fine location. Allow it. Phone A creates a Wi-Fi Direct group.
3. Phone B: tap **Find host**, wait for the peer list, then tap **Connect to <phone A>**.
4. The group forms. The app derives the socket role from `WifiP2pInfo.isGroupOwner`: the group owner calls `ServerSocket` on port `8988`; the joiner connects to `groupOwnerAddress:8988`. The address is read from the API, not hardcoded.
5. The transfer starts automatically once connected. Keep both screens awake and on the transfer screen.

If the group or discovery fails, use Option B. Common causes: a stale group from a previous run, Wi-Fi or Location off, permission denied, or an OEM that restricts Wi-Fi Direct. The app removes a stale group and retries `createGroup` once.

### Option B — Manual IP / shared Wi-Fi or hotspot (fallback)

1. Put both phones on the same Wi-Fi or one phone's hotspot. A phone-to-phone hotspot is fine where the carrier/OEM allows it; a shared router is simplest.
2. Phone A (sender): tap **Start hosting**. The app listens on `0.0.0.0:8988` and lists its local IPv4 addresses.
3. Phone B (receiver): enter that IP and port in the **Host IP (the joiner enters it)** / **Port** fields, then tap **Join**.
4. The same framed TCP protocol runs. If the host shows several IPs, use the one on the shared Wi-Fi/hotspot interface. On Android 11+, if the two phones cannot reach each other, check that the hotspot client-isolation setting is off and that no VPN is intercepting local traffic.

### Two-emulator recipe

The Android emulator has no NFC and emulator Wi-Fi Direct is unreliable. Use manual IP and the two-phone loopback instrumentation tests for protocol evidence:

```powershell
adb devices
# Host emulator: Start hosting in the app; then forward a host port:
adb -s emulator-5554 forward tcp:18988 tcp:8988
# Joiner emulator: enter 10.0.2.2 port 18988 in the app, then Join
```

The archived 2026-12-31 emulator run (historical v0.2.0-poc, before the current one-pin/in-app-viewer flow) reached **Done** on the sender, **Awaiting receiver acceptance** on the receiver, accepted into the vault, decrypted the sample and destroyed the wrapping key. Current protocol evidence is the 68/68 API 34 emulator run in [TESTING.md](TESTING.md).

## 6. What happens on the wire

1. `HELLO` / `READY` — names, device public keys, nonces, timestamps. Hints only; not trusted for identity.
2. Sender (Alpha) sends signed **Tap1** (issuer-attested ring, X25519 ephemeral, nonce, challenge, session id, AOTBC score, receiver label, signed TERA record). Receiver (Bravo) verifies the ring against the **NFC-pinned sender ring**, audits issuer seal, tap signature, ±60 s freshness, replay memory, TERA monotonicity, revocation status and AOTBC gates, then answers with signed **Tap2**.
3. If the AOTBC score is below 0.70, a signed **extra verification round** (`TapExtraV3`) runs with a fresh challenge/nonce and a second tap; the extra transcript hash is bound into the v3 master key. Missing or stale extra AOTBC fails closed.
4. Sender verifies Tap2 against the **NFC-pinned receiver ring** and challenge response. Both derive the same key via X25519 + HKDF-SHA256; the key is never sent. New sessions default to the v3 `fske_ratchet_v3` per-chunk ratchet schedule (v2 remains selectable).
5. Sender seals the file to a temporary local ciphertext copy (64 KiB AES-256-GCM frames, SHA-256 manifest), signs a PCCP envelope, sends ENVELOPE + FLIGHT_META + raw FLIGHT_CHUNK frames. Receiver verifies the envelope signature, sender key = pinned sender ring key, recipient, signed hash = manifest, and the SHA-256 of the received ciphertext. It does not decrypt yet.
6. Receiver accepts into its vault: `VaultStore.ingestReceivedPackage` moves ciphertext to `payload.enc`, writes envelope and metadata, and creates a **fresh receiver-local** AndroidKeyStore-wrapped KeySlot. The receiver's view then enforces recipient, expiry, view budget, envelope/peer/hash checks and every GCM tag (pre-accept GCM verification runs every tag with a discard sink before acceptance). The final permitted view deletes the receiver's wrapping key and unlinks its slot.

## 7. Receiver acceptance, viewing and erasure

- After the flight, the receiver shows the envelope summary and **Accept into vault**. Accepting stores ciphertext only; it does not decrypt.
- Tap **Open received package**, then **Take the permitted view (N left)**. On a one-view package the result shows **Key destroyed**, the wrapping-key deletion confirmation, and the slot file removed.
- The plaintext opens **only in LETHE's in-app viewer** — tap **View in Lethe**. The viewer renders text, image, PDF, audio, video or hex/binary from LETHE's app-private cache. There is **no external viewer, no FileProvider and no share/export**; text is not selectable.
- **Closing the viewer deletes the decrypted cache copy.** The cache copy is also cleared when you leave the package, lock the vault, trigger duress, delete the package, start the app, or use **Settings → Clear decrypted cache**.
- `FLAG_SECURE` blocks screenshots and screen recording of the app; the instrumentation regression test asserts the window flag. A camera can still photograph plaintext already on screen.
- Returning to the vault shows **Key destroyed**. A second access is rejected with **“Access denied. Cryptographic key has been destroyed.”**
- The ciphertext file and its signed envelope remain on disk as unreadable noise. Key destruction is crypto-erase style, not plaintext erasure: there is no NIST SP 800-88 / physical NAND claim. The decrypted cache copy is cleared on viewer close, but is **not** cleared on backgrounding while the viewer is still open; plaintext already on screen can be photographed.

## 8. After each transfer — before the next one

Both phones must repeat the ceremony:

1. **Re-read the other phone's ring over NFC** on both phones (the old pin is spent; the UI shows **Ring pin used** and the button reads **Read the ring again**).
2. **Re-attest your own ring** on both phones (**Attest your ring**) so each TERA counter advances above the other phone's pinned baseline.
3. Then choose the link and start the next transfer. A failed, cancelled or discarded transfer also burns the pin; there is no retry with the old pin.

This is the "one ring read = one transfer" rule. It is enforced in the ViewModel/grant/session layers and covered by `OneCeremonyPerTransferInstrumentationTest` (real ViewModel), `CeremonyGrantTest`, `RealSessionHardeningTest`, `UiStateTest` and the legacy session reuse guard; a full Compose UI end-to-end test of the visible screens is still a known gap. Settings → **Security & limits** lists the residual limits.

## 9. Failure and security notes

- **Wrong ring** → sender rejects Tap2 or receiver rejects Tap1 before any envelope/flight. The message names the ring pin mismatch.
- **Tampered envelope/manifest/ciphertext** → receiver rejects before acceptance. Every GCM tag is verified with a discard sink before acceptance; it never calls `takeView` on a bad tag.
- **Wrong recipient or expired policy** → receiver vault rejects on accept or on view; expiry cleanup is bound to the authenticated peer.
- **Time-lock** → the receiver already holds the key before `not_before`; the "not before" gate is enforced at view time by the app, not cryptographically. A modified runtime/clock bypasses it.
- **Cancelled transfer** → sockets and server are closed; receiver staged ciphertext is deleted under `cache/transfer-verify`; pending receiver key bytes are wiped; any Wi-Fi Direct group is removed. Cleanup is best-effort: a killed process can leave ciphertext staging in cache until the next launch/cache clear. Accepting into the vault and discarding are serialized (Cancel/Discard is blocked while Accept runs).
- **Link encryption is not identity.** Wi-Fi Direct's link protection (WPA2/WPA3 depending on configuration) is transport-only. LETHE authenticity comes from the pinned ring's Ed25519 device key, the signed taps and the signed PCCP envelope.
- **NFC is OOB identity, not a file channel.** Only the public ring image and the TERA record are read/written; the file never goes over NFC. The signed Tap1/Tap2 exchange runs over the TCP link.
- **Still a POC:** debug issuer is public test material, release default anchor has no live key, release APK is debug-signed, no TLS, AOTBC is a sender-reported heuristic, no formal verification, no production factory custody. CoRDe is procedural, not undetectable. Do not use with real secrets.

## 10. If something fails

| Symptom | Check |
|---|---|
| NFC read does nothing | NFC enabled; ring is NTAG215; hold the ring flat on the phone's antenna; try moving it slowly; make sure the ring was written by the same app build/issuer. |
| "that is this phone's ring" | You tapped the wrong ring. Read the other phone's ring. |
| **Ring pin used** / button says **Read the ring again** | Expected after a transfer (or a failed/cancelled/discarded one). Read the other phone's ring again and re-attest your own ring before the next transfer. |
| Start refused: "Attest your ring (TERA) …" | After pinning the peer ring, tap **Attest your ring** so your TERA counter is above the peer's pinned baseline. Both phones must do this. |
| Wi-Fi Direct discovery empty | Wi-Fi and Location services on; permission granted; retry **Find host**; check the host tapped **Host**; try manual IP. |
| Permission denied | Android 13+ needs Nearby Wi-Fi Devices; Android 8–12 needs fine location. Grant it in system Settings → Apps → LETHE. |
| Joiner cannot connect | Both on the same Wi-Fi/hotspot; correct host IP and port; host is listening; client isolation/VPN off; host firewall on a phone hotspot may block it. |
| Sender says Done but receiver not accepting | Look at the receiver's screen; the package is only in memory until **Accept into vault**. If the receiver app died, restart the transfer. |
| Receiver rejects package | Rings must be the exact images pinned; envelope/manifest must match; recipient must be the receiver's label or `*`; package must not be expired. |
| "Access denied. Cryptographic key has been destroyed." | Expected after the final permitted view. The key is gone; ciphertext remains. |
| Viewer shows a file is too large / cannot preview | The copy stays inside LETHE; close the viewer and reopen the package if a view remains. Media rendering is not device-tested. |

For background on Wi-Fi Direct permissions and emulator networking, see [WIFI_DIRECT_NOTES.md](WIFI_DIRECT_NOTES.md). For test evidence, see [TESTING.md](TESTING.md). For the current audit, see [AUDIT_LEAD_2027-01-02.md](AUDIT_LEAD_2027-01-02.md); for remediation, [REMEDIATION_2027-01-02.md](REMEDIATION_2027-01-02.md). [TWO_PHONE_REVIEW.md](TWO_PHONE_REVIEW.md) is the **historical v1** review and not a review of the current app.
