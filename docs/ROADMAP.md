# Roadmap

## Stage 1: Project Foundation
- [x] Public repository and default branch
- [x] Android skeleton and initial UI
- [x] Documentation, ignore rules and licensing
- [x] Basic CI configuration (success to be verified from Actions)
- [ ] Verify green Android build and tests in GitHub Actions
- [ ] Review branch protection and PR checks

## Stage 2: Connection engine
- Audit FreeRDP revision, artifacts, license, CVEs and integrity
- Implement safe native integration; TLS verification mandatory
- Add RDP profile parser and unit fixtures without secrets
- Authorized Windows/RDS connection tests

## Stage 3: Tablet ergonomics
- Kotlin + Compose screen architecture
- Fullscreen, gestures, mouse, hardware keyboard, adaptive resolution
- E-Ink optimizations and performance measurements

## Stage 4: Release hardening
- Automated tests, security audit, dependency review
- Signed APK release workflow and manual device verification
