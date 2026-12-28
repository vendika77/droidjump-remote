# Testing evidence policy

## Stage 1

CI should run `gradle :app:assembleDebug :app:testDebugUnitTest` with pinned Gradle and JDK 17. A green CI run, not the presence of this document, is the evidence of an Android build.

The build artifact is an unsigned-for-distribution debug APK. It is not an RDP client yet.

## Not performed

- Physical Android tablet tests
- Connection to Windows/RDS servers
- FreeRDP native integration testing
- RD Gateway, clipboard and E-Ink performance testing

Do not mark these as passed without logged evidence. Before release, add real unit tests around RDP parsing and certificate validation; the bootstrap unit test only checks test harness execution.

## Stage 2
CI builds pinned upstream native libraries and custom JNI for ARM64, builds debug APK and instrumented test APK, runs JVM tests and verifies APK ELF architecture, JNI export, dependency closure, packaged license files and no INTERNET permission. A green build is **not** proof the native diagnostic ran.

On an authorized ARM64 Android 29+ device, install app-debug.apk plus app-debug-androidTest.apk, then run:
```sh
adb shell am instrument -w io.github.vendika77.droidjump.test/androidx.test.runner.AndroidJUnitRunner
```
The instrumentation test repeats real FreeRDP context allocation, policy readback and fail-closed callback checks. No remote connection is attempted. Device execution, PKI positive/negative tests, real RDS negotiation and rendering remain pending until actual evidence. Debug APK is not a stable release.

## Offline TLS verification
JVM tests use real synthetic X.509 root/intermediate/leaf PEMs, a fixture-only Java trust store, and real chain checks, not a trust-all mock. They cover valid DNS/IP, duplicated leaf, wrong DNS/IP, untrusted/self-signed, missing intermediate, expired/not-yet-valid, client-only EKU, CN-only/wildcard, malformed oversized data and trust failure. CI asserts XML counts and no skipped/failing TLS tests; verifies APK debug signature and publishes SHA-256. Android instrumentation additionally exercises the offline JNI callback and Android platform trust with an isolated test CA (positive), and default system trust rejection (negative). Instrumentation is compiled by CI; do not claim it ran unless device logs are available. No fixture trust root in the production APK. Valid fixture dates are documented in test resources. Actual TLS negotiation, revocation, cache/session lifecycle and authorized RDP connection remain pending.

## Android runtime gate
The CI matrix builds separate ARM64 and x86_64 APKs. The x86_64 job boots an Android API 35 Google APIs emulator on Linux/KVM and installs the real matching app and test APK, runs AndroidJUnitRunner through adb, saves ABI/API and APK SHA-256, and verifies four named test start/pass records plus final successful instrumentation code. Missing, skipped, failed or truncated instrumentation fails the job. Synthetic tests of the result parser are not runtime evidence. Debug app retains no INTERNET permission.
The callback diagnostic now distinguishes harness error (-1), endpoint/argument rejection (0), Java rejection (1), Java acceptance (2). Tests assert actual return from Java; a missing library/lookup failure cannot masquerade as rejection. Positive chain checks use Android's trust manager with a test-only CA; JNI path tests default trust rejection only. Neither is an RDP handshake.
Run the ARM64 APK and test APK on a dedicated authorized physical Android 29+ tablet (or ARM64 emulator), no real RDP server required:
```sh
adb devices
bash scripts/test-android-runtime.sh SERIAL arm64-v8a path/to/app-debug.apk path/to/app-debug-androidTest.apk build/arm64-device-evidence
```
Use matching APKs from the same CI run; enabling USB debugging is optional and must be deliberately authorized by the device owner. Do not install over an existing personal app without consent. Script deliberately selects the serial and does not uninstall or wipe data. Do not submit device identifiers or private logcat to public CI. Linux CI emulator does not demonstrate ARM64 runtime. See [authorized RDP lab plan](RDP-LAB-PLAN.md).

### Runtime path initialization
FreeRDP's upstream Android client establishes HOME from app-private files before its context creation; libfreerdp settings require a non-null home path. DroidJump initializes private no-backup HOME and XDG directories at Application startup, mode 0700, and refuses native probe if setup fails. No storage permission, trust override or connect API. Runtime validation is required to confirm this resolves observed freerdp_context_new failure.
