# Apollon analysis and ASTRYX embedded-runtime direction

## What the supplied report establishes

The supplied `Apollon_analysis_reports.zip` is a static-analysis export for an Android package named `MCPE_Apollon_Client_1.26.60_v6.71_64Bit.apk`. Its manifest reports package ID `com.mojang.minecraftpe`, game version `1.26.60.4`, Android minimum SDK 29, and ARM64 libraries. It also reports a custom Application class and Apollon-specific Java classes in the DEX files. This means the analyzed package is not evidence of an unmodified Play Store APK.

The app-specific method report records:

- `com.subroutineZEFF.ApollonClient.MainActivity`, with a `Start(Context)` entry point and `WindowManager` use.
- `GLES3JNIView`, which extends Android `GLSurfaceView` and registers a GL renderer.
- `TouchInputQueue`, which queues touch state for the GL thread.
- JNI methods named `init`, `resize`, `setPackageName`, `step`, `MotionEventClick`, `getWindowRect`, and `imgui_Shutdown`.
- The renderer's recorded lifecycle calls `init()` on surface creation, `resize(width,height)` on size change, polls touch events and calls `step()` per frame, and schedules shutdown on detachment.
- A native library named `libReverseSigma.so`, with OpenGL ES, ImGui, and ShadowHook references.

The report supports an **architectural pattern**: a Java bootstrap and GL view live inside the Minecraft package/process, a JNI bridge drives an independently implemented native UI, and touch input is passed to the render thread. It does not disclose a complete supported API for Bedrock's internal render pass, nor prove every feature named in the binary works.

## How the four supplied sites relate

The public pages identify `zihao-il.github.io` as a web archive and `mc233.endyun.ltd` / `bbk.endyun.ltd` as Minecraft Android version-library sites. `mcarc.top` presents itself as another version archive. Their pages describe version listings, downloads, and APIs for querying version metadata. They are **not** an Android embedding SDK, Minecraft source tree, or documented client-injection framework.

They may help identify which Minecraft version a package claims to contain, but the actual user-supplied base package must be inspected locally before ASTRYX pins any signatures or compatibility values. Do not use these sites as proof that a particular binary matches the user's installed build.

## ASTRYX target architecture

The final target on this branch is **Minecraft-hosted ASTRYX**, not a launcher which starts Minecraft.

1. A user supplies a legitimate ARM64 Minecraft base package for local processing. Game APKs, their libraries, signing material, and account data are not committed to this repository or redistributed.
2. ASTRYX adds its own Java bootstrap and native library to a local test build. The bootstrap is connected to the actual game's Activity/Application lifecycle, with startup and shutdown handled explicitly.
3. ASTRYX owns its GL view and native UI runtime. Surface creation, resize, frame scheduling, touch events, pause/resume, and detach must be paired correctly. A separate `GLSurfaceView` is an Android surface layered in the game process; it must not be described as a hook into Bedrock's internal render pass unless that is independently proven.
4. ASTRYX defines its own JNI/module API. Existing buttons must call real module enable/disable/configuration methods; visual toggles that have no native implementation must remain unavailable.
5. Native HUD/visual modules are ported off the Preloader-specific `.levipack` format. The old BedrockTools/Preloader output is a reference/prototype, not the final embedded runtime.
6. CI verifies packaging and compilation. Actual startup, touch mapping, visual ordering, orientation changes, pause/resume, shutdown, and stability require a device test on the exact Minecraft build.

## What is legacy in the previous branch

The older `work/native-mod-runtime` branch uses a LeviLauncher-derived Android host, the host's `ExternalModBridge`, and Preloader's native module loader. Its ClickGUI can be displayed inside the Minecraft activity hosted by that launcher, but it is still a launcher-based product architecture. It is preserved as a reference and is not the final direction of this branch.

The old `HudOverlayService` prototype is also not the final route: it depends on cross-app overlay permission and runs separately from the Minecraft process. Do not revive it for the embedded build.

## Deliberate non-porting

ASTRYX must implement its own Java/C++ integration. Do not copy `libReverseSigma.so`, Apollon's DEX implementation, Mojang's proprietary game libraries, private keys, or undocumented offsets from the analyzed APK. The report is not a source project or a license to reuse its binaries.

This project is limited to legitimate HUD, visual presentation, and user-controlled interface settings. It does not include anti-cheat bypass, ban evasion, network manipulation, or automated combat features.

## Current boundary

The native code currently available in the repository is still based on BedrockTools/Preloader, and the earlier GUI bridge is still tied to LeviLauncher classes. The new branch has therefore only established the architecture direction and stopped automatic production of more launcher-based APKs. **It does not yet contain a finished embedded bootstrap, a Preloader-free native module API, or a working Minecraft-patched APK.**

To complete the embedded build, the exact base package/version/ABI needs to be inspected locally, then the new bootstrap, JNI runtime, and module port must be built and tested against that exact package. The Apollon static report is sufficient to guide lifecycle design, not to substitute for those implementation and test steps.
