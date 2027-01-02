# Final Re-Audit Addendum — LETHE Android v2/v3

**Date:** 2027-01-02 (final tree, ~16:50–17:00 IST)
**Auditor:** independent subagent (read-only on application code)
**Target:** `C:\Users\noahb\Downloads\Lethe_latest` — Project_LETHE `6e623fe` + final post-audit remediation working tree
**Previous report:** [AUDIT_LEAD_2027-01-02.md](AUDIT_LEAD_2027-01-02.md) — retained unchanged as the historical snapshot.

## Verdict

**PASS for the scoped final app. No remaining Blocker or High findings were found.**

The two user-reported defects are fixed and covered; the `FLAG_SECURE` release blocker found in the previous audit is restored in source and regression-tested; the non-Developer "Security & limits" card and corrected Home/Transfer/Vault wording are present; the new ViewModel-level one-ceremony test exists and passes; and the final counts, APK hashes, and release seed scan match the artifacts. The residual limits below remain honestly documented and must not be upgraded to "solved."

## Closure verification

| Item | Result | Evidence checked |
|---|---|---|
| **P0 B-1 — `FLAG_SECURE`** | **Closed** | `MainActivity.kt:25` has `window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)`; no `TEMP QA` / "restore before delivery" markers remain in `app/src/main`. `SecureWindowInstrumentationTest` asserts the window flag and passes. |
| **P1 C-1 — honest-limits surface** | **Closed** | `SettingsScreen.kt` non-Developer **Security & limits** card has 8 bullets (`SECURITY_LIMITS`, lines 62–71): research build/not formally verified; AOTBC device-reported heuristic; TERA not clone prevention; v3 chain root retained for multi-view; not-before app-enforced/key already held; CoRDe procedural; hardware untested + debug issuer public + debug-signed release; key destruction not NAND + screen can be photographed. Home footer points to "Security & limits in Settings" (`HomeScreen.kt:260`). |
| **P1 C-2 — UI label overclaims** | **Closed** | Home: "Tap telemetry", "Per-chunk key ratchet + GCM", "Signed policy + not-before gate" (`HomeScreen.kt:51-57`). Transfer: AOTBC described as device-reported heuristic, not relay/distance proof; "Not-before gate" + "app-enforced gate: the receiver's key slot already holds the key" (`TransferScreen.kt:226, 419-428`). Vault: "Not-before gate", app-enforced/key-held caveat, per-chunk ratchet/chain-root caveat (`VaultScreen.kt:538, 648`). |
| **P1 tests — one ceremony per transfer** | **Closed at the stated scope** | `OneCeremonyPerTransferInstrumentationTest` (2 tests, real `LetheViewModel`): own-attestation gate does not spend the pin; start consumes pin synchronously; cancel burns it; reuse refused; re-pin resets; failed handshake burns it. It runs order-independently via `ensureUsableDebugDevice()`. |
| **Counts** | **Verified from the final source** | Forced `:app:testDebugUnitTest --rerun-tasks`: **164/164**, 17 suites, 0 failed/error/skipped. Re-ran `:app:connectedDebugAndroidTest`: **68/68**, 14 classes, 0 failed/skipped, on `lethe_api34(AVD) - 14`. `:app:lintDebug`: **0 errors, 14 warnings**. |
| **APK hashes** | **Match** | Debug: 23,996,082 B `942FB9D20983FC304B8EC508993F3C68FF4872CC4B5B165B5FE73420E13C371B`. Release: 16,404,608 B `EFB129FD326ABCEB34EBB28B7225DCEC5728C312238F012BA6713DA748202E28`. AndroidTest APK: 1,229,938 B `873FCBC34A6901989E04B22ED30452CA2516CA6C96FE8F427D967F56220995AB`. |
| **Release seed scan** | **Matches** | Independent decompressed DEX/asset scan of the final release APK: **0** factory-seed hex/raw hits, **0** debug-test-issuer-pub hex/raw hits, **1** expected release-anchor (`8fe343fc…9f44`) hit. |
| **Docs current counts/hashes** | **Match** | `STATUS.md`, `TESTING.md`, `README.md` (root + android), `AUDIT_SUMMARY_V2.md`, `REMEDIATION_2027-01-02.md` carry 164/164, 68/68, lint 0/14, and the final hashes. |
| **No `TEMP QA` / disabled flags** | **Verified** | No `TEMP QA`, `FLAG_SECURE disabled`, or `restore before delivery` markers in `app/src/main`. |

## Remaining issues (all Low / documentation or test-gap; none Blocker/High)

1. **Some historical v1 docs still contain pre-fix statements without an in-file banner.** `docs/ARCHITECTURE.md`, `docs/SECURITY.md`, `docs/PROTOCOL.md`, `docs/SPEC_CONFORMANCE.md`, and the old `CONFORMANCE_REVIEW*`/`PLATFORM_REVIEW*` files still mention FileProvider/external viewing, no ratchet, old counts, etc. `android/README.md`'s docs map labels the v1 docs historical, but the files themselves are not marked at the top. **Fix:** add a one-line "v1/historical — superseded by v2/v3" banner to each, or remove them from the current docs map. This is the only residual "unqualified stale claim" class I found; the current claim docs (`README`, `STATUS`, `TESTING`, `SECURITY_V2`, `THREAT_MODEL_V2`, `ARCHITECTURE_V2`, `PROTOCOL_V2/V3`, guides) are qualified or updated.
2. **`CHANGELOG_V2.md` retains the 2.0.0 historical "does not auto-open" / "no FLAG_SECURE" entries** (e.g. lines 97, 112, 164) under the labelled 2.0.0 section and top remediation banner. They are history, not current claims. **Fix (optional):** add "pre-v3 history" to that section heading.
3. **`AUDIT_SUMMARY_V2.md` line 19 has stale build times** (debug 16:07 / release 15:57) while line 3 and STATUS/TESTING say 16:15. The hashes and counts are correct. **Fix:** correct the two times.
4. **No complete Home→Transfer→DONE→second-attempt Compose/ViewModel test.** The new test covers start/cancel/failure/re-pin at the real ViewModel layer, not a completed transfer then Home navigation. `android/README.md` honestly discloses this. **Fix (optional):** add a full DONE/Home/Compose lifecycle test.
5. **No Compose/instrumentation test that drives the in-app viewer overlay.** `VaultInAppOnlyTest` is manifest-level; the viewer is source- and manifest-verified. `android/README.md` discloses this. **Fix (optional):** add a viewer overlay test.
6. **Historical audit reports (`AUDIT_CRYPTO_PROTOCOL`, `AUDIT_ANDROID_HARDWARE`, `AUDIT_CLAIMS_EVIDENCE`, `AUDIT_REDTEAM`, `AUDIT_PATENT_NOVELTY`, `AUDIT_SRS_SDD_REPORT_GAPS`) intentionally retain the pre-fix findings as evidence.** They are not current-state claims; keep them clearly labelled as audit evidence.

## Residual limits that remain true (do not mark solved)

- Physical NFC/NTAG215 ring+TERA, Wi-Fi Direct, TEE/StrongBox and BiometricPrompt have **not** been hardware-validated. Emulator loopback is one device.
- No formal verification; the Tamarin model is a draft, not run/proved.
- AOTBC is a device-reported heuristic; hard gates and the signed extra round are real checks on signed inputs but not a relay/distance proof.
- TERA is rollback evidence, not clone prevention (TOFU, equal counters accepted, simultaneous clone window, plain prefs).
- CoRDe is procedural, not undetectable; primary-PIN coercion defeats it; no coercion study.
- Revocation is offline/opt-in; un-updated verifiers accept old rings. Recovery needs the offline authority.
- v2 is not forward-secret; v3 adds a one-way ratchet but retains `chainRoot` in the KeySlot for multi-view. Not unrestricted forward secrecy.
- No NIST SP 800-88/physical NAND sanitisation; plaintext on screen can be photographed.
- Debug builds embed the public test issuer seed; the release default anchor has no live private key; release APKs are debug-signed.
- No post-quantum cryptography, no user study, no independent human/third-party review.

**Final scoped verdict: PASS.** The app is a research prototype with real v2/v3 cryptography and tests, not a production security product; the above limits remain part of the honest claim set.

*No application source, build file, or existing document was modified by this re-audit; only this new addendum was written.*


---

**Lead note (post-audit artifact sync).** After this re-audit, the duplicate comment at MainActivity.kt lines 24–25 was removed. That comment-only edit shifted Kotlin debug line numbers and changed the debug APK hash from 0FB12647…BDF0DEE to 942FB9D2…E13C371B; the release APK (EFB129FD…48202E28) is unchanged. The final instrumentation was re-run against the current debug APK: **68/68, 0 failures**. No behavior changed; the PASS verdict is unchanged.
