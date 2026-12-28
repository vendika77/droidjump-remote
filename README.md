# DroidJump Remote

Open-source Android tablet remote desktop client. **Status: Stage 1 foundation; no RDP session implementation yet.**

## Scope

- Native Android app, offline-first connection profile management.
- Future RDP compatibility through a reviewed FreeRDP Android integration.
- Import `.rdp` configuration (planned, not yet enabled).
- Android tablet layouts and optional future E-Ink UX.
- No telemetry, ads, or proprietary Jump Desktop code.

## Build

This initial project targets Android 10+ (API 29). Open with Android Studio and sync Gradle. To build from command line with a locally installed Gradle 9.6 distribution:

```sh
gradle :app:assembleDebug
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
