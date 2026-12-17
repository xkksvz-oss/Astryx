# Apollon analysis and ASTRYX integration

## What the supplied report actually establishes

The report describes the APK MCPE_Apollon_Client_1.26.60_v6.71_64Bit.apk, package
com.mojang.minecraftpe, Minecraft version 1.26.60.4, Android min SDK 29,
and ARM64/AArch64 native libraries.

Its app-specific Java code includes GLES3JNIView, a subclass of GLSurfaceView.
The reported lifecycle is:

1. MainActivity.Start(Context) loads libReverseSigma.so.
2. It constructs GLES3JNIView, configures an OpenGL ES context and registers a renderer.
3. onSurfaceCreated() calls native init().
4. onSurfaceChanged() updates the surface size through native resize(width, height).
5. onDrawFrame() polls TouchInputQueue, forwards transitions to
   MotionEventClick(...), calls native step(), then reads getWindowRect().
6. onDetachedFromWindow() resets pending touch state, schedules native shutdown,
   and detaches the GL view.
7. The Java side attaches the GL view with WindowManager.addView() and keeps
   touch regions synchronized to the current surface dimensions.

The report lists JNI exports for init, resize, setPackageName, step,
MotionEventClick, getWindowRect, imgui_Shutdown, JNI_OnLoad, and
JNI_OnUnload. The native library contains references to OpenGL ES, ImGui,
and ShadowHook.

The report is explicitly a static analysis. It does not include the complete
Apollon Java/C++ source, does not prove every named feature works, and does not
include a successful runtime test. The strings KillAura, Scaffold, Blink,
Xray, etc. are identifiers found in the binary, not proof of working features.

## How ASTRYX applies the useful architecture

ASTRYX does not copy libReverseSigma.so, Apollon's DEX code, or Mojang's
proprietary game libraries. The report is used as an architectural reference only.

The current ASTRYX host is already the Minecraft process. Its ClickGUI is
attached as a touchable TYPE_APPLICATION_PANEL tied to the actual
MinecraftActivity window token. This avoids SYSTEM_ALERT_WINDOW permission
and prevents the menu from becoming a separate launcher screen.

The equivalent integration path is:

- Window / renderer host: AstryxClickGui is hosted by the real game
  activity. Android draws its UI, while BedrockTools' native module renders
  the HUD through the Preloader drawing API.
- Input: MinecraftActivity.dispatchTouchEvent() forwards events to
  InbuiltOverlayManager; the manager owns the ClickGUI, and it is hidden
  during pause/destroy. tick() continues the inbuilt overlay update path.
- JNI bridge: module discovery, enable/disable, and typed configuration
  go through LeviLauncher's ExternalModBridge and the Preloader's native
  ModMenu bridge.
- Native feature modules: BedrockTools is built for the same reported
  Minecraft version, 1.26.60.4, and packaged as a Preloader .levipack.
- Slot Manager: it reuses LeviLauncher's HotbarSlotMod and its real
  hotbar input/render state. The menu can enable/disable the nine slot
  buttons; this is not a general-purpose remapping of Minecraft inventory
  contents.

A separate GLSurfaceView would create a second EGL surface. The static
Apollon report does not reveal a supported callback for inserting a custom
renderer into Bedrock's own internal render pass. Therefore ASTRYX keeps the
existing in-activity panel and native Preloader drawing path rather than
assuming a GL hook that has not been verified for this game build.

The native runtime also has to recognize the process that hosts Minecraft.
This matters because ASTRYX changes the application ID from the upstream
`org.levimc.launcher` to `com.afterdarkz.astryx`. The build preparation now
patches BedrockTools' `Runtime::launcherContext()` to accept both
`com.afterdarkz.astryx` and `com.afterdarkz.astryx:minecraft`; CI checks
that those exact process identities are present. Without this change, the
native library could be loaded while its runtime deliberately skipped the
launcher process and never installed game hooks.

## Render-frame requirement

BedrockTools publishes its native `FrameEvent` from the EGL
`eglSwapBuffers` hook after verifying that a current EGL context exists.
Its module registry calls each enabled module's `onFrame()` from that event.
Consequently, the runtime must not report `GameHooks::install()` successful
unless the EGL hook was installed as well as the required game tick hooks.
The native preparation step now enforces this condition, and CI checks the
EGL hook result together with the `FrameEvent` publication path.

## Modules that are actually wired in this build

The build allowlist includes HUD and visual modules. The required entries
checked by CI are:

- Armor HUD (ArmorHudModule)
- Ping Counter (PingCounterModule)
- Tab List (TablistModule)
- FPS Counter (FpsCounterModule)
- Hotbar Slot support through LeviLauncher's native HotbarSlotMod

Ping remains -- until a live RakNet measurement is observed; it must not
display a fabricated zero. The native counter uses atomic state because the
RakNet update hook and HUD frame callback can run on different threads.

The menu only exposes settings that are backed by registered native config
keys. A switch or slider is not considered functional merely because it is
drawn on screen.

## Validation boundary

tools/verify_apollon_integration.py is run during the integrated APK build.
It verifies the ClickGUI/manager/activity/JNI path, required native module
registrations, Ping Counter validity/cleanup behavior, Armor HUD render hook,
and that the bundled library is a valid little-endian AArch64 ELF for
Minecraft 1.26.60.4.

A passing CI build confirms integration and compilation, not actual gameplay.
Armor texture rendering, live Ping signature resolution, touch behavior over
Minecraft, and thermal/performance impact still require a device test on the
target Bedrock build.
