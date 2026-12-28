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
