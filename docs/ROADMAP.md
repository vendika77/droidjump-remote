# Roadmap

## Stage 1: Project Foundation
- [x] Public repository and default branch
- [x] Android skeleton and initial UI
- [x] Documentation, ignore rules and licensing
- [x] Basic CI configuration (success to be verified from Actions)
- [x] Verify green Android build and tests in GitHub Actions (Stage 1 runs #8/#9)
- [ ] Review branch protection and PR checks

## Stage 2: Connection engine
- [x] Initial FreeRDP revision, license, advisory and integrity review; complete SBOM pending
- [x] Native source-build and fail-closed JNI diagnostic implemented; verify CI and device execution
- [ ] Implement/test full PKI and endpoint identity verification before any network permission
- Add RDP profile parser and unit fixtures without secrets
- Authorized Windows/RDS connection tests

## Stage 3: Tablet ergonomics
- Kotlin + Compose screen architecture
- Fullscreen, gestures, mouse, hardware keyboard, adaptive resolution
- E-Ink optimizations and performance measurements

## Stage 4: Release hardening
- Automated tests, security audit, dependency review
- Signed APK release workflow and manual device verification
