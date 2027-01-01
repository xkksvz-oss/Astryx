# SIRIUS — Bedrock Android

SIRIUS is an Android companion application for Minecraft Bedrock. It is not a Forge mod and does not inject code into Minecraft.

## Current project

- Android application package: `com.sirius`
- Java source/target compatibility: Java 8
- Android build JDK: 17
- Android SDK: 35
- NDK: 27.0.12077973
- CMake: 3.22.1
- Gradle: 8.7
- Native library: C++17 via JNI

## Phase 1 — Android foundation

Initial Android application, manifest, Gradle configuration, and JNI/CMake library.

## Phase 2 — Core systems

Implemented:
- Typed event bus and update/render/adapter event types.
- Module base, categories, module manager and annotation-backed registration.
- Boolean, number, enum, ARGB color and string settings.
- JSON configuration save/load with version checking and atomic file replacement.
- Android keybind dispatch.
- In-app notification queue with listeners and timed dismissal.
- Central `SiriusCore` lifecycle.

## Phase 3 — ClickGUI and HUD editor

Implemented:
- Native Android SIRIUS dashboard with white surfaces, gold accents, rounded cards and the custom astroide mark.
- Modules tab with category filtering and dynamic controls for Boolean, Number, Enum, Color and String settings.
- HUD Editor with a draggable FPS/CPS preview panel.
- HUD preview position and visibility preferences persist on the device.
- HUD reset action and clear preview-only labeling.

The module browser displays modules registered by a compatible adapter. No game modules are currently registered by default.

### Live Bedrock data boundary

FPS and CPS values currently display `--` placeholders. The HUD editor is a companion-app preview; it does not draw over Minecraft or read live game telemetry. A normal Android app cannot subscribe to Minecraft Bedrock's private game tick, render pipeline, or internal network packets. The adapter event contracts in Phase 2 are not connected to Minecraft. Actual Bedrock integration must use supported add-on/Script API capabilities or a separately implemented, supported bridge.

### Configuration storage

Android scoped storage does not expose a Java Edition `.minecraft` directory to this application. Configurations are saved privately at:

`/data/user/0/com.sirius/files/sirius/configs/`

## Phase 4 — Floating Android overlay

Implemented:
- Optional floating SIRIUS orb above other Android apps, with explicit user-granted overlay permission.
- Drag-to-move behavior and edge snapping.
- Compact panel with FPS/CPS placeholders and an explicit live-data disclaimer.
- Foreground service notification while the floating overlay is active.
- In-app enable/disable control; the overlay can also be stopped from its panel.

This is an Android `TYPE_APPLICATION_OVERLAY` window. It is not injected into Bedrock's renderer and does not read game telemetry. FPS/CPS remain `--` until a supported game-data bridge is implemented. Device-level behavior still needs physical testing.

## Build

The repository's GitHub Actions workflow compiles the debug APK with JDK 17, Gradle 8.7, Android SDK 35, NDK 27.0.12077973 and CMake 3.22.1. To build locally, open the project in Android Studio with those components installed and run `gradle :app:assembleDebug`.
