# ASTRYX

**ASTRYX — Minecraft Bedrock Android**
by Afterdarkz1

## Product direction

The target is an **embedded Minecraft client**, not a separate launcher. ASTRYX should start from Minecraft's own Android application lifecycle and display its GUI/HUD inside the game process, following the broad integration pattern documented in the supplied Apollon static-analysis report.

The final build must not depend on LeviLauncher. The earlier `work/native-mod-runtime` branch is preserved as a prototype/reference; it uses a LeviLauncher-derived host and Preloader and is **not** the target architecture.

## Embedded runtime design

1. Use a legally obtained, user-supplied ARM64 Minecraft base package for one explicitly pinned game version.
2. Add ASTRYX's own Java bootstrap and JNI library to that local build. The bootstrap must be connected to the real Minecraft activity/application lifecycle.
3. Host the in-game interface in the Minecraft process. The first renderer target is a touch-aware Android/OpenGL view whose lifecycle is paired with the actual game window; do not assume an internal Bedrock render callback until it is verified on-device.
4. Replace the old Preloader/LeviPack dependency with an ASTRYX-owned native module API. HUD modules must receive lifecycle, frame, input, and shutdown callbacks through that API.
5. Validate startup, rendering, touch input, orientation/resize, pause/resume, and shutdown on the exact target Minecraft build before calling the APK functional.

The Apollon report documents a `GLSurfaceView`, a touch-event queue, and JNI lifecycle methods (`init`, `resize`, `step`, touch forwarding, and shutdown). This is an architectural reference only. ASTRYX must implement its own code and must not copy Apollon's private library, proprietary Minecraft binaries, or undocumented offsets.

## What currently exists

- ASTRYX's earlier native build can compile an ARM64 BedrockTools/Preloader package. That package is a prototype and is not yet a standalone embedded ASTRYX runtime.
- The earlier ClickGUI and ExternalModBridge are tied to the LeviLauncher host; they need to be ported to the new bootstrap and native module API.
- No final Minecraft-embedded APK has been built or tested in this branch yet.
- The supplied Apollon material is a static-analysis report, not the complete source project. It cannot prove that ASTRYX's implementation will work without its own build and device tests.

## Minecraft base package

The build pipeline must take the base APK from the user's own legitimate Minecraft installation and process it locally. Do not commit, publish, or redistribute Minecraft APKs, game libraries, signing material, or account data in this repository. The third-party sites previously examined are version archives/mirrors, not integration SDKs or Mojang source repositories.

The current reference target is Minecraft Bedrock **1.26.60.4**, because that is the version identified by the supplied Apollon analysis. The target must be reconfirmed against the actual base package before native signatures or compatibility claims are made.

## Scope

ASTRYX's supported feature direction is HUD, visual presentation, and user-controlled interface settings. No anti-cheat bypass, ban evasion, network manipulation, or automated combat features are part of the project.

## Build status

The old LeviLauncher build workflow has been changed to manual-only so new commits on this branch do not create more launcher-based APKs. The embedded build pipeline is the next implementation stage; no installable embedded APK is published yet.
