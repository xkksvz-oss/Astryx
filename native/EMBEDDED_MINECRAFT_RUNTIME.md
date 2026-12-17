# Embedded Minecraft runtime — implementation contract

This file defines the target before the old launcher bridge is replaced. It is intentionally explicit about what is known and what still needs a real Minecraft base package and device validation.

## Runtime ownership

- Minecraft's own Android package/process is the host.
- ASTRYX supplies its own Java bootstrap, JNI bridge, native renderer, and HUD/visual module registry.
- No LeviLauncher Activity, launcher UI, Preloader loader, or cross-application overlay service is required by the final runtime.
- The user-provided game package is processed locally. The repository must not store or publish Minecraft game binaries or signing material.

## Lifecycle contract

The supplied Apollon report records a Java `GLSurfaceView` renderer and a queued touch path. ASTRYX should implement equivalent responsibilities with its own classes:

| Event | ASTRYX responsibility |
|---|---|
| Game activity starts | Create/attach ASTRYX view once, initialize native state on its render thread |
| GL surface created | Create the native UI renderer and its GL resources |
| Surface size changes | Update viewport and touch-coordinate mapping |
| Each GL frame | Drain queued input, update enabled HUD modules, draw the ASTRYX UI |
| Touch events | Queue pointer ID, action, and coordinates; handle cancel and pointer release |
| Activity pause | Stop frame work and release any pressed pointer state |
| Activity resume | Revalidate surface and restore rendering safely |
| View detached / activity destroyed | Run native shutdown on the GL thread and release all GL resources |

All UI state and view attachment must be owned by the actual Minecraft activity. The implementation must not request `SYSTEM_ALERT_WINDOW` merely to place the menu over Minecraft.

## JNI boundary

Use ASTRYX-owned entry points with a narrow contract, for example:

- `nativeCreate()` / `nativeDestroy()`
- `nativeResize(width, height, density)`
- `nativeFrame(frameTimeNanos)`
- `nativeTouch(pointerId, action, x, y)`
- `nativeSetModuleEnabled(id, enabled)`
- `nativeSetModuleConfig(id, key, value)`

Names can change during implementation, but Java and C++ signatures must be declared in one place and verified in CI. No JNI calls should depend on Apollon's class names or private library.

## Native module port

The current BedrockTools package is a Preloader `.levipack`. It cannot simply be loaded as a standalone Android native library. Each retained module must be moved behind an ASTRYX interface with explicit lifecycle methods and a documented data source. Initially target legitimate HUD/visual functions such as FPS measurement from frame timing, UI configuration, and visual presentation. Do not expose controls whose native operation is not implemented.

Any game-state integration must use a separately verified, version-specific interface. Do not claim support from symbol names or static strings alone. Unknown offsets and guessed hooks must not be presented as working functionality.

## APK build stages

1. Inspect the exact user-provided base package: application ID, version code/name, ABI/splits, min SDK, native library layout, manifest launcher activity, and signing state.
2. Generate an isolated test package using the user's own base package. Keep the original installation/data backed up; do not overwrite or redistribute the original game.
3. Add ASTRYX Java/Dex classes, native ARM64 library, and only the manifest changes required for the in-process bootstrap.
4. Verify package contents, DEX/JNI symbol consistency, ABI, signing output, and installation.
5. Test in-game startup, GL composition, taps/scroll, resize/orientation, activity pause/resume, repeated open/close, and clean shutdown on the exact supported device and game version.
6. Only after those tests pass, publish an ASTRYX build artifact. CI compilation by itself is not evidence of working gameplay.

## Required base-package metadata

The current analysis reference is Bedrock 1.26.60.4, ARM64, with package ID `com.mojang.minecraftpe`. Treat these as provisional until the actual base package is inspected. The version archive websites supplied in chat may show version metadata, but they are not SDKs and are not authoritative proof of the installed binary.

