# Authorized RDP lab test plan — NOT executed
Current debug APK is offline, with no INTERNET permission and no freerdp_connect call. Do not enable or ship a connect path based on green offline CI.
## Preconditions
- Owner/admin explicitly authorizes an isolated Windows/RDS or FreeRDP test server, endpoint, port and test window. Use private LAN/VPN or an isolated test network; no internet-exposed RDP, public scanning or third-party targets.
- Dedicated non-admin test account and disposable desktop; no personal or production data. Credentials stay local and out of Git, CI logs and screenshots. No server address or credentials have been supplied.
- Server TLS certificate with matching DNS/IP SAN, serverAuth EKU, digitalSignature and chain to an Android system trust anchor. Self-signed/private CA is negative under the current system-only policy; any private CA enrollment requires a separate reviewed design. Do not alter global trust stores to force a pass.
- Before enabling transport: independently review FreeRDP TLS cache/persistence and reconnect paths, negotiated TLS authType, revocation policy, endpoint binding, worker-thread JNI lifecycle/global refs, cancellation/timeouts, NLA/TLS and no downgrade or certificate bypass. Gateway and redirect remain denied. Review code and introduce an explicitly gated experimental build separate from current offline artifacts.
## Matrix (run only after approval and transport implementation)
| ID | Test | Expected |
|---|---|---|
| L1 | Valid chain + exact SAN + authorized test account | TLS verified before credential exchange; NLA succeeds; desktop received |
| L2 | Wrong DNS/IP SAN | Rejected, no NLA credentials or desktop |
| L3 | Expired/not-yet-valid and untrusted/self-signed chain | Rejected before credential exchange |
| L4 | Missing required intermediate / wrong EKU | Rejected unless the platform can build a valid chain from trusted material; wrong EKU always rejected |
| L5 | Server certificate replaced on reconnect | Revalidation; invalid replacement rejected |
| L6 | Redirect, gateway, legacy RDP security or TLS downgrade | Rejected under current scope |
| L7 | Wrong password on otherwise trusted server | Authentication fails; no desktop, no secret logging |
| L8 | Connection timeout, cancel and disconnect | Resources freed, no stale trust state or persistent credentials |
Record exact commit, APK hash, ABI/API, date, anonymized endpoint identifier, expected/observed result, protocol log with credentials and addresses redacted, and for success a disposable desktop frame with no personal data. Any missing proof is NOT RUN; no connection claim. No lab workflow with secrets or public network endpoint is created in this increment.
