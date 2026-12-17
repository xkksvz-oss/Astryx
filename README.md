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
- Launcher integration: implemented through the in-process LeviLauncher host and Preloader startup pipeline.
- Android APK build: completed successfully in GitHub Actions (ARM64, package ID `com.afterdarkz.astryx`).
- Native package: embedded in the APK and pinned to Minecraft Bedrock 1.26.60.4.
- Device/gameplay test: still required on a physical Android device. CI proves compilation and packaging, not that every module has been exercised in-game.
- In-game ClickGUI: ASTRYX now generates its custom white/gold HUD, Visual, Movement, Apps, Info and Conf menu as a touchable `TYPE_APPLICATION_PANEL` window tokened to the real MinecraftActivity (the same host window mechanism used by its own menu). It reads the native registry and sends module toggles/config changes through the existing ExternalModBridge JNI API. Slot Manager uses the host's existing Hotbar Slot control.
- Render/input note: the ClickGUI is an in-process Android panel over the Minecraft activity, while native HUD modules use Preloader's existing draw-command layer. It is not a replacement GL renderer injected into Bedrock's OpenGL pipeline.
- Apollon report: used only to map init/resize/frame/touch/shutdown lifecycle. Its native library and unknown hooks were not copied; see [docs/APOLLON_REFERENCE.md](docs/APOLLON_REFERENCE.md).

## Build artifact

Open the [ASTRYX integrated Android workflow](https://github.com/xkksvz-oss/Astryx/actions/workflows/integrated-apk.yml) on the `work/native-mod-runtime` branch. A successful run publishes an `ASTRYX-0.1.0-Android-arm64` artifact containing the debug APK and native package.

The validated build from December 16, 2026 is available in [workflow run 3](https://github.com/xkksvz-oss/Astryx/actions/runs/49923206108). Install the APK, then select/import the official Minecraft **1.26.60.4** instance in ASTRYX before launching. The native module loader intentionally skips other Minecraft versions.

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
