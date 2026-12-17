# ASTRYX native runtime

ASTRYX builds its native HUD module as a LeviPack and loads it through the Android Preloader runtime hosted in the Minecraft process.

## Sources

- [BedrockTools](https://github.com/QYCottage/BedrockTools), commit `3de9a7d641c8222a9bf536d828449a27b58cd20a`.
- [LeviLauncher-Android](https://github.com/LiteLDev/LeviLauncher-Android), commit `b2be0e4bf9c44631a24d595f4c900ffed12e637c`.
- [Preloader Android](https://github.com/LiteLDev/preloader-android), commit `cc08b40a31471d3e2dedb267f5f17b28da2b0604`.

BedrockTools is MIT licensed and retains attribution to RadiantByte. LeviLauncher-Android is Apache-2.0 licensed; its license is packaged in the APK assets.

## Target version

The bundled native package is pinned to Minecraft Bedrock **1.26.60.4** in `manifest.json`. The runtime loader skips it on other versions. Native signatures and offsets must not be assumed compatible with another Bedrock build.

## In-process startup

The integrated launcher imports and prepares the selected official Minecraft instance. In `MinecraftRuntimePreparer`, ASTRYX installs its packaged `.levipack` into the version's `mods` directory after `ModManager.setCurrentVersion()` and before `ModNativeLoader.loadEnabledSoMods()`.

The launcher loads Preloader, loads the native module library, registers it with the mod manager, then enables loaded modules before calling Mojang's `MainActivity.onCreate()`. This is the required same-process host architecture; a normal external launch intent or a floating Android overlay cannot provide it.

## Modules retained

The native module preparation script keeps the reviewed HUD and visual allowlist, including FPS, Armor HUD, Keystrokes, Ping Counter, Tab List and Zoom. It excludes unapproved registrations, including player/combat automation.

## ASTRYX in-game ClickGUI

The APK integration step installs `AstryxClickGui.java` into the pinned Android host and patches `InbuiltOverlayManager` so its open/toggle/close paths use this menu from the real `MinecraftActivity`. The menu reads Preloader's registered-module list, sends module state changes through `ExternalModBridge.toggleExternalMod`, and saves settings through `setExternalModConfig`. The host's existing `HotbarSlotMod` is reused for Slot Manager. Controls are generated only for native schema types the menu understands; unsupported settings are not presented as functional controls.

The ClickGUI is an Android View hosted in a touchable `TYPE_APPLICATION_PANEL` window tokened to MinecraftActivity. It is rendered in the game activity, but it is not an ImGui renderer inserted into Bedrock's internal GL pass. A GL insertion requires a verified callback / render-state interface for this exact Bedrock build; Apollon's static APK report does not supply that interface.

## Validation status

The native package has compiled successfully as ARM64 and passed ZIP/manifest validation in GitHub Actions. The integrated Android APK workflow is separate. Neither CI result substitutes for an actual device test in Minecraft 1.26.60.4.
