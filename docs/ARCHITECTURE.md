# Architecture (Stage 1)

## Initial shape

- Single Android application module using the Android Gradle Plugin.
- Plain Android UI for the buildable foundation. Kotlin + Jetpack Compose migration is planned and **not yet implemented**.
- No network permissions or RDP native libraries at this stage.
- No mock remote-desktop success screens.

## Planned modules

- Connection profiles + validated RDP parser (do not store secrets in plain text).
- JNI boundary for a pinned and license-reviewed FreeRDP Android implementation.
- Rendering/input adapter for touch, keyboard, mouse and accessibility.
- RD Gateway capability detection and certificate verification.
- Tablet layout and optional low-refresh E-Ink presentation.

The primary security boundary is between untrusted imported RDP profiles and the connection engine. Imported fields must be allowlisted, validated and never interpreted as executable commands.

## Stage 1 decisions

A minimal Java Android activity deliberately reduces bootstrap dependencies. Kotlin and Compose remain the intended UI architecture for subsequent stages. No FreeRDP implementation, authentication, TLS or live remote access is claimed here.

## Stage 2 native boundary

NativeRdp.probe -> custom JNI -> pinned FreeRDP / WinPR. Native build occurs before Android packaging. Only an offline version, real context allocation/free and certificate-policy diagnostic cross the Java/JNI boundary. No network permission, host input or credentials. The external certificate callback deliberately rejects all certificates until a full chain and endpoint identity verifier is implemented and tested. See FREERDP-AUDIT.md.
