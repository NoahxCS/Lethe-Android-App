# Source and upstream

This repository contains the Android app from
[**The-Peacemaker/Project_LETHE**](https://github.com/The-Peacemaker/Project_LETHE)
at commit `6e623fe63c963222b09b6cc93ce7a9b104f3d9d8` (2 Jan 2027), plus the
2027-01-02 post-audit remediation described in
[`docs/REMEDIATION_2027-01-02.md`](docs/REMEDIATION_2027-01-02.md).

The upstream repository also carries the Python reference core, the paper
dossiers and the broader research artefacts. This repository is the Android app
mirror: `com.projectlethe.app`, versionName `2.0.0`, versionCode 3, v2/v3 product
flow.

The independent audit snapshot is
[`docs/AUDIT_LEAD_2027-01-02.md`](docs/AUDIT_LEAD_2027-01-02.md); the final
re-audit addendum is
[`docs/AUDIT_LEAD_2027-01-02_FINAL.md`](docs/AUDIT_LEAD_2027-01-02_FINAL.md)
(PASS for the scoped final app, no remaining Blocker/High).

**This is a research prototype, not production security software.** Read the
"Security & limits" card in the app and the residual limits in
[`docs/STATUS.md`](docs/STATUS.md) before using it. Physical NFC/NTAG215,
Wi-Fi Direct, TEE/StrongBox and BiometricPrompt validation is still pending;
there is no formal verification; the app is not safe for real secrets.
