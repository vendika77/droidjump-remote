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
