# FreeRDP integration review — 2026-12-28

Development-only scope: native build, linkage and offline context diagnostic. **No RDP authentication or network sessions are exposed.** Issue #1 remains open until live authorized-server and TLS tests pass.

## Provenance
- Upstream [3.35.0 release](https://github.com/FreeRDP/FreeRDP/releases/tag/3.35.0), 2026-12-18; annotated tag object and commit pinned in native/freerdp.lock. GitHub's tag API reported verification valid (GPG fingerprint ending A49454A3FC909FD5). Build verifies exact tag object and peeled commit, not an independent GPG trust verification.
- Upstream [Android superbuild](https://github.com/FreeRDP/FreeRDP/blob/61927fa6a2a2176434cf9135bb70a0081da05e48/docs/README.android); stable NDK r29 (29.0.14206865; upstream preview revision failed runner install) and CMake 4.1.2. Only FreeRDP library target is built, not the upstream GUI. Android 29+, arm64-v8a primary; x86_64 build script available for future emulator tests.
- Upstream DepVersions pins OpenSSL 4.0.1 SHA256 and uriparser 1.0.2 SHA256; upstream external projects enforce archive hash. Optional FFmpeg, OpenH264, Opus, WebP, JPEG, PNG and cJSON downloads disabled. No third-party binary downloads except SDK/NDK tools.
- FreeRDP/WinPR and OpenSSL Apache-2.0; uriparser BSD-3-Clause; NDK runtime license and any bundled-code notices must be fully reviewed before distribution. CI bundles upstream licenses and provenance in debug assets; complete SBOM and notices remain release gates.

## Advisory review (not a clean bill of health)
- [GHSA-p3pg-j6gw-g889](https://github.com/FreeRDP/FreeRDP/security/advisories/GHSA-p3pg-j6gw-g889): high, affected <=3.33.1, patched 3.34.0. Azure AD disabled/not exposed.
- [GHSA-8844-jx5x-hc9w](https://github.com/FreeRDP/FreeRDP/security/advisories/GHSA-8844-jx5x-hc9w): affected <=3.33.1, patched 3.34.0; X11 clipboard not in scope.
- [GHSA-f46f-pxh9-w2rh](https://github.com/FreeRDP/FreeRDP/security/advisories/GHSA-f46f-pxh9-w2rh): fixed 3.32.0; RD Gateway not exposed.
- [GHSA-jq25-3374-4262](https://github.com/FreeRDP/FreeRDP/security/advisories/GHSA-jq25-3374-4262): certificate hostname matching issue, individual advisory inaccessible in review; do not rely on version alone. Complete native dependency advisory review and SBOM remain open. No unrestricted scans, CVE-free claim or release approval.

## Certificate boundary
Reviewed libfreerdp/crypto/tls.c at pinned commit: accepted-fingerprint and auth-level bypass paths exist; do not configure them. JNI explicitly sets strict authentication, disables IgnoreCertificate and AutoAcceptCertificate, clears accepted fingerprints, disables classic RDP security, enables TLS/NLA, and installs external certificate manager that rejects every certificate. This experimental fail-closed policy is NOT an operational PKI verifier. It cannot connect even to a valid certificate. No INTERNET permission or connect method in APK. Before enabling network: implement full chain validation against Android trust anchors, identity/SAN and IP checks, validity and intended usage, no interactive bypass, explicit endpoint/gateway separation, private CA enrollment policy, and actual positive/negative authorized RDS fixtures. No credentials supplied or stored.
