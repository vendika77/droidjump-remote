# RDP connection engine — experimental, debug-only

Baseline: CI Run #23 (offline APK builds for arm64-v8a and x86_64, four real
instrumentation tests on x86_64 API 35; ARM64 runtime not exercised). This
change is not a successful RDP connection claim.

## Isolation and policy

- Separate debug-only `lab` application ID `io.github.vendika77.droidjump.lab`.
  No exported UI or service; main APK remains without INTERNET or session JNI
  symbols. No release variant in lab. Never publish the lab APK as a release.
- FreeRDP 3.35.0 source lock remains the same. A lab-only exact-anchor patch
  checks every replacement and packages the patch beside native provenance.
  In upstream tls_verify_certificate, AcceptedCert (including gateway and
  redirection variants) and accepted-fingerprint shortcuts precede external
  verification. A positive callback also populates AcceptedCert. The lab
  bypasses those shortcuts for external certificate management and returns
  directly without accept_cert or known_hosts/config policy. No TOFU, no
  manual override, no persisted trust; fresh context per attempt.
- Direct NLA (HYBRID/HYBRID_EX) only; explicit guard ahead of the security
  transport, no TLS-only/RDP security fallback, gateway, environment proxy,
  redirection or implicit reconnect. TLS 1.2 only for now, ECDHE with AES-GCM
  and RSA/ECDSA authentication, OpenSSL security level 2. TLS 1.3 is intentionally
  not enabled pending additional validation. Platform trust and exact SAN,
  explicit serverAuth EKU and digitalSignature KU; no CN or wildcard fallback,
  no user CA. TLS callback verifies exact original host and port with no flags.
- Credentials are introduced into FreeRDP settings only after successful
  verification; X.224 request contains no username cookie. No Java password
  String or credential JNI pointer handles. Caller arrays remain caller-owned;
  lab copies are wiped. FreeRDP/SSPI/VM internal copies and memory erasure have
  not been independently proven. Dedicated disposable non-admin lab accounts
  only; don't use production credentials. No claim of OCSP/CRL coverage.
- One generation at a time. Worker owns context allocation/connect/disconnect/
  free, mutex guards publication and lifetime for cancellation. Only the abort
  event is signaled from another thread, with sticky cancellation checked
  after FreeRDP resets the event. Cooperative deadline includes scheduling,
  TCP negotiation and handshake; DNS/native stalls may exceed deadline. No
  completion before teardown and no forced thread kill. Caller close requests
  cancellation and is idempotent; no persistent desktop rendering, input,
  session pumping, or reconnect. Successful return requires actual
  freerdp_connect, TLS callback acceptance and freerdp_disconnect.
- Main APK uses existing offline probe. Lab does not expose a Connect button.
  The experimental session should not be integrated into UI before gates pass.

## Build and automated evidence

`bash scripts/build-native.sh arm64-v8a lab`
`gradle -PrdpAbi=arm64-v8a :lab:assembleDebug :lab:assembleDebugAndroidTest`

CI builds both modules on both ABIs, validates ELF/JNI/manifest/signature,
runs x86_64 instrumentation, and retains separate evidence. Local loopback
fixture negotiates X.224 then presents a synthetic untrusted TLS certificate.
It is only in the instrumentation APK (test key is public, never trust it).
No Windows/RDS server or actual authentication is simulated as successful.
Tests cover untrusted certificate/no CredSSP payload, TLS-only downgrade,
cancellation/single attempt/reuse, negotiation stall timeout, and explicit
authorization gate. Positive chain/hostname fixture tests remain offline in
the app. Run on an authorized ARM64 device using:
```sh
bash scripts/test-android-runtime.sh SERIAL arm64-v8a \
  lab/build/outputs/apk/debug/lab-debug.apk \
  lab/build/outputs/apk/androidTest/debug/lab-debug-androidTest.apk build/lab-arm64-evidence lab
```

## Authorized manual server test (not CI)

Use isolated LAN/VPN, an authorized server you administer, NLA required,
valid system-trusted certificate with exact SAN (no wildcard), TLS 1.2 and
a dedicated temporary non-admin user. Do not expose RDP to the public internet.
Install the debug lab and instrumentation APK; verify ABI and signature first.
On a trusted local workstation, create the one-time credentials file by prompting
without echo; do not commit it, upload it, invoke it via workflow secrets, or
place its contents in command arguments. The file contains ASCII username,
LF, domain (may be empty), LF, password (no final LF).

```sh
# Use your own device serial, authorized host and port; no secret in arguments.
adb -s SERIAL shell -T run-as io.github.vendika77.droidjump.lab \
  sh -c "'umask 077; mkdir -p no_backup; cat > no_backup/rdp-lab-credentials'" < PRIVATE_FILE
adb -s SERIAL shell am instrument -w -r \
  -e class io.github.vendika77.droidjump.AuthorizedRdpTest \
  -e authorization confirmed -e host AUTHORIZED_FQDN -e port 3389 \
  -e expected CONNECTED_AND_DISCONNECTED \
  io.github.vendika77.droidjump.lab.test/androidx.test.runner.AndroidJUnitRunner
```

The instrumentation test reads then unlinks the private file before attempting
the connection. Unlink is not secure erase. Remove the workstation file and
any residue on the device, revoke the test account afterward. Never post raw
FreeRDP logs to a public issue without checking for hostnames/identity/PII.
If the command or test fails, remove the private file before repeating.
A manual pass counts only with a named passing test, matching APK digest,
device ABI/API, and server-side corroboration of a real successful NLA logon
and disconnect. Negative manual cases: wrong SAN/untrusted/expired cert
(expected TLS_REJECTED when the verification callback was reached);
NLA disabled (CONNECT_FAILED); wrong dedicated password (CONNECT_FAILED,
avoid account lockout). No secrets in evidence. Keep CI and real-server
evidence distinct. A TLS handshake alone is not RDP authentication.

## Open gates

Actual build/CI evidence for this commit, ARM64 instrumented runtime, trusted
real-server success, negative real-server cases, independent review of
cache patch, deadline behavior on DNS/stalled TLS/NLA, and credential copies.
No release, no main merge until separately reviewed.
