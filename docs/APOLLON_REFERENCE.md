# Apollon reference and ASTRYX adaptation

## Scope of the reference

The supplied `Apollon_analysis_reports.zip` contains a static analysis of
`MCPE_Apollon_Client_1.26.60_v6.71_64Bit.apk`. The report identifies Bedrock
1.26.60.4, an app-specific `GLES3JNIView`, a JNI library named
`libReverseSigma.so`, and an Android `GLSurfaceView` renderer lifecycle.

This archive is an analysis report, not the original Apollon source project.
The APK was not executed as part of that analysis, and the report explicitly
does not recover the complete Java or C++ source. Native strings and exported
symbols do not prove that an identified feature works.

## Lifecycle observed in the report

The app-specific method inventory records this sequence:

1. `MainActivity.Start(Context)` loads `ReverseSigma` and creates
   `GLES3JNIView`.
2. `onSurfaceCreated()` calls JNI `init()`.
3. `onSurfaceChanged(width, height)` clears stale touch state, releases any
   pressed pointer, then calls JNI `resize(width, height)`.
4. `onDrawFrame()` polls a queued touch event, forwards it through
   `MotionEventClick()`, calls `step()`, then reads `getWindowRect()`.
5. `onDetachedFromWindow()` resets touch state and queues native shutdown on
   the GL thread via `imgui_Shutdown()`.
6. Java `TouchRegion` maps pointer coordinates into the view bounds and tracks
   the active pointer so cancellation or a region change can release input.

The ordering is useful as a lifecycle design reference. It is not evidence
that Apollon's renderer hooks, offsets, or native library can be transplanted
into a different Android host.

## ASTRYX implementation

ASTRYX already runs Minecraft and its native modules in the same process using
the pinned LeviLauncher-Android host and Preloader. The integration therefore
uses the host's existing activity lifecycle and supported bridge instead of
creating a second GL surface or loading Apollon's native library.

The in-game ASTRYX ClickGUI is an Android View hosted in a `TYPE_APPLICATION_PANEL`
window whose token belongs to the actual `MinecraftActivity`. This matches the
pinned host's own menu-window mechanism. It is not a separate launcher screen and
does not request the cross-application `SYSTEM_ALERT_WINDOW` permission. Its
controls communicate with the already loaded native modules through:

- `ExternalModBridge.getExternalModsInfo()` for the registered module list;
- `ExternalModBridge.toggleExternalMod()` for real module enable/disable;
- `ExternalModBridge.getExternalModConfigSchema()` and
  `setExternalModConfig()` for settings exposed by the native module;
- `InbuiltModManager` plus `InbuiltOverlayManager` for the existing
  touch-based Hotbar Slot / Slot Manager.

The visible pages are HUD, VISUAL, MOVEMENT, APPS, INFO and CONF. Unsupported
or absent configuration entries are not replaced with decorative controls.
Module categories are filtered to the reviewed HUD/visual allowlist produced
by `tools/prepare_native_mod.py`.

The panel follows the host activity lifecycle: the manager opens/closes it,
hides it when the activity pauses, and removes it during overlay cleanup.
Android handles its touch stream; configuration and toggle actions use the
verified Java/JNI/Preloader interfaces. The host's existing HUD render loop
continues to render native module draw commands.

## Deliberate non-porting

ASTRYX does not copy `libReverseSigma.so`, private Apollon symbols, unknown
memory offsets, hook implementations, or Nintendo Switch-specific input /
render code from Zeff's Switch sample. It also does not add combat automation,
anti-cheat evasion, ban evasion, or network manipulation.

The custom menu is currently rendered as an Android View over the Minecraft
activity, not injected into Bedrock's internal OpenGL render pass. A separate
in-process ImGui/GL renderer would require a supported Bedrock render callback
and a verified render-state contract for this exact game build; Apollon's
static strings do not provide that contract.

## Validation boundary

The Android/ARM64 CI build can prove that the Java integration compiles, that
the APK packages the native module, and that the native bridge APIs are linked
to the pinned host. It cannot execute Minecraft or prove visual behavior on a
physical device. Actual gameplay validation still requires launching the
official Minecraft Bedrock 1.26.60.4 instance on an Android ARM64 device.
