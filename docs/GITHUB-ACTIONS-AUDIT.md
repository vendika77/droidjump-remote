# GitHub Actions audit — 2026-12-28
Run #16 warned that four v4 actions targeted Node 20. Verified latest release metadata, resolved commit SHA and action.yml runtime for each:
- [actions/checkout v7.0.1](https://github.com/actions/checkout/releases/tag/v7.0.1): `3d3c42e5aac5ba805825da76410c181273ba90b1`, node24.
- [actions/setup-java v6.3.0](https://github.com/actions/setup-java/releases/tag/v6.3.0): `d1374f8ac74474200d16ef8ecee22c7ae7a51880`, node24.
- [actions/upload-artifact v7.0.2](https://github.com/actions/upload-artifact/releases/tag/v7.0.2): `cf430e030ddbb5b0abf93d22962f4752f3646cd9`, node24.
- [gradle/actions v6.5.0](https://github.com/gradle/actions/releases/tag/v6.5.0): `e8fca55a592a1b6a1217db26eec54c8faaf5aceb`, node24.
Pin commit SHAs in workflow; read-only token scope, no persisted checkout credentials, Gradle action cache and scan publishing disabled, no dependency graph submission, no third-party emulator action. Dependabot already monitors github-actions weekly. Java/Gradle/NDK versions unchanged. Emulator SDK image API/tag/ABI selected explicitly but SDK manager image revision can change; record emulator version and actual device API/ABI and APK hashes. Pinning is not an independent code-security audit and does not guarantee all transitive dependencies are vulnerability-free.
