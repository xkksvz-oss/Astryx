# ASTRYX embedded runtime (ARM64)

This branch contains the first in-process runtime implementation. It is separate
from the old LeviLauncher-based build.

## What is implemented

- `AstryxBootstrapProvider` is registered as an Android `ContentProvider`
  so Android starts it inside the Minecraft package process.
- The provider registers `Application.ActivityLifecycleCallbacks` and creates
  the ASTRYX HUD only when the actual `com.mojang.minecraftpe` Activity is resumed.
- The HUD and the floating star button use `TYPE_APPLICATION_PANEL` and the
  Minecraft Activity window token. No `SYSTEM_ALERT_WINDOW` permission is requested.
- Touching the star opens a panel with three implemented controls: client label,
  local clock, and elapsed session timer. Their state is saved in Minecraft's
  shared preferences.
- The ARM64 JNI library is ASTRYX-owned and has a small frame/lifecycle API. It
  does not copy Apollon's native library or depend on Preloader.
- Pause/destroy callbacks remove the attached views, stop frame callbacks, and
  release the Activity references.

## Build

GitHub Actions workflow `embedded-bootstrap.yml` builds the Android shell
and exports `ASTRYX-embedded-runtime.zip`. The ZIP contains the DEX files,
`lib/arm64-v8a/libastryx_runtime.so`, and a runtime manifest.

The separately built debug APK is only a test host for verifying compilation.
It is **not** Minecraft and is not the final installable client.

## Patch a local Minecraft APK

Requirements on the build computer:

- A local, complete, monolithic Minecraft Bedrock ARM64 APK.
- `apktool`.
- Android SDK build-tools (`zipalign` and `apksigner`).
- JDK 17+ (`keytool`).

After downloading the runtime ZIP and `patch_minecraft_apk.py` from the workflow
artifact, run:

```bash
python3 patch_minecraft_apk.py \\
  --base Minecraft-ARM64.apk \\
  --runtime ASTRYX-embedded-runtime.zip \\
  --output Minecraft-ASTRYX-test.apk
```

The packager:
1. Decodes the supplied APK using apktool.
2. Registers the provider in the existing manifest without replacing the game's
   Application class.
3. Rebuilds the APK and adds ASTRYX DEX plus its ARM64 JNI library.
4. Aligns, signs, and verifies a separate test APK.

The script never changes the source APK, downloads Minecraft, or automatically
uninstalls an app.

## Installation and data warning

The patched APK is signed with a local ASTRYX test key, not Mojang/Microsoft's
original signing key. Android therefore will not install it as an update over
the Google Play signature. A separate install with the same package ID requires
the original app to be removed first; that can remove local game data. Back up
worlds and app data before any uninstall/reinstall. This project does not perform
that step automatically.

## Current limitations

- The provider, embedded panel, Java HUD controls, and JNI runtime compile path
  are implemented here, but the APK must still be built against the exact Minecraft
  base APK and tested on a device.
- The initial controls are UI-only clock/session/client-label HUD options.
  They do not claim to read Minecraft's world state or actual renderer FPS.
- Native Bedrock data sources and version-specific rendering integration remain
  separate work. No unverified offsets or copied proprietary libraries are used.
- Only ARM64 is exported in this first integration.
