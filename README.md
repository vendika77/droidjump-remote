# DroidJump Remote

Open-source Android tablet remote desktop client. **Status: Stage 2 experimental native integration; network sessions are disabled.**

## Scope

- Native Android app, offline-first connection profile management.
- FreeRDP source-built JNI diagnostic (offline); operational RDP sessions pending.
- Import `.rdp` configuration (planned, not yet enabled).
- Android tablet layouts and optional future E-Ink UX.
- No telemetry, ads, or proprietary Jump Desktop code.

## Build

This initial project targets Android 10+ (API 29). Install SDK API 36, NDK 29.0.13113456, CMake 4.1.2 and JDK 17; run native build before Android Studio build. To build from command line with a locally installed Gradle 9.6 distribution:

```sh
bash scripts/build-native.sh arm64-v8a
gradle :app:assembleDebug :app:testDebugUnitTest
```

The repository does not yet contain an independently verified Gradle wrapper. CI installs a pinned distribution via the official Gradle action. Do not claim a working APK until GitHub Actions completes successfully.

## Release gates

1. Android compilation and JVM unit tests pass in CI.
2. FreeRDP licensing and pinned source integrity review (stage 2).
3. Real RDP / RD Gateway tests against authorized servers (stage 2+).
4. Android device and tablet input tests (stage 3+).
5. Security review and release APK signing strategy before publishing a stable release.

## Security

Never commit `.rdp` files with internal hosts, usernames, gateway details, tokens, or passwords. No credentials are currently stored. Future connection code must verify TLS and server identity; certificate verification must not be disabled to make connections work.

## Repository

- `main`: reviewed baseline
- `develop`: integration branch
- PRs: proposed changes before merge
- CI: Android build and unit-test checks

See [architecture](docs/ARCHITECTURE.md), [roadmap](docs/ROADMAP.md), and [testing](docs/TESTING.md).

## License

Apache-2.0. Third-party dependencies must retain their respective notices and licenses.

See [FreeRDP audit](docs/FREERDP-AUDIT.md) for current security and provenance limits.
