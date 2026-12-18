# ASTRYX embedded Minecraft runtime (ARM64)

ASTRYX starts inside the Minecraft Bedrock Android process through a manifest
ContentProvider. The module runtime is separate from LeviLauncher; it uses the
pinned Preloader JNI/runtime API and an allowlisted BedrockTools native module.

## In-process startup

- `AstryxBootstrapProvider` is registered in the supplied Minecraft APK.
- Android starts it inside `com.mojang.minecraftpe`.
- It loads `libpreloader.so`, then extracts the packaged
  `ASTRYX.levipack` into the app's private files directory.
- A small JNI compatibility surface calls Preloader's native module loader and
  module registry APIs. ASTRYX adds its own JNI exports for loading, enabling,
  disabling and unloading the module package; these are compiled into the
  embedded Preloader library.
- BedrockTools detects the Minecraft process, waits for
  `libminecraftpe.so`, resolves the version-specific signatures, and installs
  its tick and EGL frame hooks.
- The ClickGUI reads the live module registry. Switches call the Preloader
  toggle API; HUD rendering consumes the native draw-command stream.

## Native module allowlist

The build uses BedrockTools commit
`3de9a7d641c8222a9bf536d828449a27b58cd20a` and Preloader commit
`cc08b40a31471d3e2dedb267f5f17b28da2b0604`. The build preparation script
removes unapproved module registrations and retains HUD/visual features only.

Required module registrations checked by the build include:

- FPS Counter
- Armor HUD
- Keystrokes
- Ping Counter
- Tab List
- Zoom

Other allowlisted visual/HUD modules include Fullbright, No Fog, Glint Color,
Compass, Potion HUD, World Time, Totem Counter, Arrow Counter, Speed Display,
View Model, Map Preview, Chat Heads, Chunk Border, Cinematic Camera, Breadcrumbs,
Light Overlay, Shulker Preview and Connected Glass. Freelook is excluded because
its launcher-specific touch-button host has not been ported to the embedded UI.

Player/combat automation, attack automation, movement automation, network
manipulation and anti-cheat/bans evasion are not included in the allowlist.

## Native dependencies and version lock

The runtime payload contains:

- `libastryx_runtime.so`: ASTRYX-owned JNI lifecycle/frame library.
- `libpreloader.so`: pinned Preloader runtime and module bridge.
- `libc++_shared.so`: Android C++ runtime dependency.
- `assets/astryx/ASTRYX.levipack`: BedrockTools ARM64 module package.

The native module package is pinned to Minecraft Bedrock **1.26.60.4**.
Native signatures and offsets must not be assumed compatible with another
Minecraft build. The APK packager validates the ABI, package manifest, and
required native dependencies before signing a test copy.

## Current module UI

The in-game panel lists modules returned by the native Preloader registry.
Tapping a module enables or disables the actual native module. The HUD canvas
renders BedrockTools' native draw commands, including text, shapes, and
registered image assets.

The panel exposes live module toggles and a per-module settings view for
boolean toggles, numeric sliders, radio choices, colors and common Android
keybind values. Text-only settings are not yet editable. A module is not
considered runtime-verified just because it appears in the list.

## Validation boundary

CI verifies:

- Java shim class names and Preloader JNI exports.
- ARM64 ELF format for each bundled library.
- BedrockTools' dependency on the bundled Preloader and C++ runtime.
- The module package manifest and Minecraft version pin.
- The allowlisted module registry and successful native compilation.

A passing build does **not** prove that every hook resolves or that every HUD
element behaves correctly on a physical device. Armor item textures, live ping,
player-list data, input state, and performance still require gameplay testing
on Minecraft 1.26.60.4 on ARM64 Android.

## Patch a local Minecraft APK

Requirements on the build computer:

- A local, complete, monolithic Minecraft Bedrock ARM64 APK.
- `apktool`.
- Android SDK build-tools (`zipalign` and `apksigner`).
- JDK 17+ (`keytool`).

Run:

```bash
python3 patch_minecraft_apk.py \
  --base Minecraft-ARM64.apk \
  --runtime ASTRYX-embedded-runtime.zip \
  --output Minecraft-ASTRYX-test.apk
```

The tool never downloads Minecraft, changes the source APK, or uninstalls an
application. It signs a separate test APK with a local test key. Android will
not install that APK as an update over the Google Play signature. Back up
worlds and app data before any uninstall/reinstall.
