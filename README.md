# ASTRYX

**ASTRYX Client for Minecraft Bedrock Android**  
by Afterdarkz1

ASTRYX is being moved from an external launcher/overlay design to an Android host that can run Minecraft Bedrock and its native HUD modules in the same process.

## Runtime architecture

The current integration uses the open-source Android host architecture from [LeviLauncher-Android](https://github.com/LiteLDev/LeviLauncher-Android), pinned to commit `b2be0e4bf9c44631a24d595f4c900ffed12e637c`. The app package is branded as `com.afterdarkz.astryx`.

ASTRYX's native HUD package is built from [BedrockTools](https://github.com/QYCottage/BedrockTools), pinned to commit `3de9a7d641c8222a9bf536d828449a27b58cd20a`, with an additional FPS HUD module. The build is restricted to Minecraft Bedrock **1.26.60.4**.

At launch, the host:
1. Selects the Minecraft instance and prepares its native libraries.
2. Installs the bundled ASTRYX `.levipack` into that instance's `mods` directory.
3. Loads the enabled native module through Preloader before Minecraft's native activity starts.
4. Enables the loaded modules before the Mojang activity is created.

This is an in-process runtime, not an external overlay that attempts to attach to another app.

## Current status

- ARM64 native module package: compiled and ZIP/manifest validated in GitHub Actions.
- Launcher integration: implemented in the branch workflow.
- Android APK build: being validated in GitHub Actions.
- Device/gameplay test: still required on a Galaxy S23 Plus with Minecraft Bedrock 1.26.60.4. A successful CI build alone does not prove runtime stability or that every module behaves correctly.

## Build artifact

Open the [ASTRYX integrated Android workflow](https://github.com/xkksvz-oss/Astryx/actions/workflows/integrated-apk.yml) on the `work/native-mod-runtime` branch. A successful run publishes an `ASTRYX-0.1.0-Android-arm64` artifact containing the debug APK and native package.

## Compatibility and requirements

- Android ARM64 device.
- Minecraft Bedrock **1.26.60.4**.
- A legitimate Google Play copy of Minecraft, imported/selected through the launcher.
- The bundled native module deliberately refuses versions other than 1.26.60.4.

The current integration reuses the host launcher UI while the ASTRYX-specific screens and styling are migrated. No anti-cheat bypass, ban evasion, network manipulation, or automated combat modules are part of this build.

## Third-party components

- LeviLauncher-Android by LiteLDev / LeviMC — Apache-2.0.
- BedrockTools by RadiantByte — MIT.

Third-party attribution and license copies are included in the generated APK assets and native package.
