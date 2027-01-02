# LETHE Android v2.0.0 — v2/v3 release (Light / Pure Black / Midnight)

**Tag:** `v2.0.0` · **Source:** `The-Peacemaker/Project_LETHE` @ `6e623fe` + the
2027-01-02 post-audit remediation · **App:** `com.projectlethe.app`,
`versionName 2.0.0`, `versionCode 3` · **Status:** research proof-of-concept,
full release (not a prerelease), **not safe for real secrets**.

## What changed in this build

- **Three themes: Light, Pure Black and Midnight.** Selectable in
  **Settings → Appearance → Theme**, persisted in app-private preferences.
  The app background is now a **solid theme colour** (no aurora/gradient);
  glass surfaces, pills, chips, the bottom navigation, text fields and
  system-bar icons adapt per theme. Midnight is the default.
- **One ring read = one file transfer.** The pinned peer ceremony (ring + TERA
  baseline + AOTBC + extra verification tap) is consumed at session start;
  success, cancel, discard and failure all burn it. A fresh NFC ring read is
  required for another transfer. Starting also requires the phone's own ring
  TERA attestation since the pin. `SingleUseChannels` and a session `used` guard
  prevent a second transfer on the same connection/session.
- **Files open only in LETHE's in-app viewer.** `openDecryptedWith`, the
  FileProvider, `file_paths.xml` and external file intents are removed. The new
  `InAppViewer` renders text/image/PDF/audio/video/hex from app-private cache;
  no share/export/clipboard; closing the viewer deletes the decrypted cache
  copy. CoRDe auto-open uses the viewer.
- **`FLAG_SECURE` restored** (screenshots/recording blocked) with an
  instrumentation regression test.
- **Session hardening:** early key/ephemeral wipe on failure paths, pre-accept
  GCM verification, `expectedPeerName` binding, TERA commit ordering, KeySlot
  transient-copy wiping.
- **Vector bundles pinned to LF** in `.gitattributes`; fixes the Windows-only
  `V3SelfTestTest` hash failure.
- **Apple Liquid Glass restyle** across the whole app; edge-to-edge; new launcher
  icon. Main-UI development-phase notes removed; Developer mode unchanged.
- **Settings "Security & limits" card** with 8 concise bullets; Home/Transfer/
  Vault labels corrected to tap telemetry/AOTBC heuristic, per-chunk key
  ratchet, and app-enforced not-before gate.
- **Docs/evidence:** `PROTOCOL_V3.md`, updated `SECURITY_V2`, `THREAT_MODEL_V2`,
  `ARCHITECTURE_V2`, `PROTOCOL_V2`, `HARDWARE_TEST_GUIDE`, `EVALUATION_PLAN_V2`,
  `PATENT_DISCLOSURE_V2`, `STATUS`, `TESTING`, `REMEDIATION_2027-01-02`,
  `AUDIT_LEAD_2027-01-02_FINAL` (PASS), archived JVM/instrumentation XML, lint,
  APK hashes and release seed scan.

## Verification (final tree)

| Check | Result |
|---|---|
| JVM unit tests | **164/164**, 17 suites |
| Android instrumentation (API 34 `lethe_api34`) | **68/68**, 14 classes |
| Android lint | **0 errors, 14 warnings** |
| Python reference | v2 **33/33**, v3 **10/10**, revocation **130/130** |
| Release seed scan | 0 factory-seed hits, 0 debug-test-issuer hits, 1 expected release-anchor hit |
| Independent final re-audit | **PASS** — no remaining Blocker/High |
| Theme visual QA | Light / Pure Black / Midnight checked on API 34 emulator |

**APKs in this release**

| File | Size | SHA-256 | Notes |
|---|---|---|---|
| `app-debug.apk` | 22,954,662 B | `5D4E7F57F024752718FFE50CA7FD6345FFD4914A26A5E843E771FF7BEA94D55F` | Factory-enabled; public test issuer seed compiled in (expected). Debug-signed. |
| `app-release.apk` | 16,420,992 B | `037EE7F8BF290C90C55AAA551D95FF03B8C2B77C416B4E05673B41BCC2A69C06` | Verifier-only; no factory seed; pins the separate release anchor `8fe343fc…4cb09f44`. Debug-signed. |

Both APKs are debug-signed (documented POC limitation). The debug APK is for
factory/testing use; the release APK is verifier-only and requires a
factory-provisioned ring image for real provisioning. The default release
anchor has no live private key; real release provisioning requires rebuilding
with an operator-generated key and the offline CLI.

## Not claimed / residual limits

This is a research prototype, not production security software. Not claimed:
physical NFC/NTAG215/TERA, Wi-Fi Direct, TEE/StrongBox or BiometricPrompt
hardware validation; formal verification (Tamarin model is a draft, not run);
independent/measured AOTBC (device-reported heuristic; extra round is not a
relay/distance proof); unrestricted forward secrecy (v3 retains the chain root
in the KeySlot for multi-view); clone-proof TERA (rollback evidence only);
undetectable coercion resistance (CoRDe is procedural); online revocation
(offline/opt-in); NIST SP 800-88/NAND sanitisation; post-quantum security;
third-party human review. Plaintext on screen can still be photographed. The
app is **not safe for real secrets**.

## Read next

- [README.md](../README.md) — build, architecture, verification snapshot, limits.
- [docs/STATUS.md](STATUS.md) — authoritative implemented-vs-limits status.
- [docs/REMEDIATION_2027-01-02.md](REMEDIATION_2027-01-02.md) — change log and evidence map.
- [docs/AUDIT_LEAD_2027-01-02_FINAL.md](AUDIT_LEAD_2027-01-02_FINAL.md) — final re-audit: PASS.
- [docs/PROTOCOL_V3.md](PROTOCOL_V3.md) — v3 protocol addendum.
- [SESSION_NOTES_2027-01-02.md](../SESSION_NOTES_2027-01-02.md) — session handover notes.
