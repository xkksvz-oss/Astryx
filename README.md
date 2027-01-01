# SIRIUS — Bedrock Android

SIRIUS is being built as an Android companion overlay for Minecraft Bedrock. It is not a Forge mod and does not inject code into Minecraft.

## Current project

- Android application package: `com.sirius`
- Java source/target compatibility: Java 8
- Android build JDK: 17
- Android SDK: 35
- NDK: 27.0.12077973
- CMake: 3.22.1
- Gradle: 8.7
- Native library: C++17 via JNI

## Phase 1

Initial Android application, manifest, Gradle configuration, and JNI/CMake library.

## Phase 2 — Core

Implemented:
- Typed event bus and update/render/adapter event types.
- Module base, categories, module manager and annotation-backed registration.
- Boolean, number, enum, ARGB color and string settings.
- JSON configuration save/load with version checking and atomic file replacement.
- Android keybind dispatch.
- In-app notification queue with listeners and timed dismissal.
- Central `SiriusCore` lifecycle.

### Configuration storage

Android scoped storage does not expose a Java Edition `.minecraft` directory to this application. Configurations are saved privately at:

`/data/user/0/com.sirius/files/sirius/configs/`

## Bedrock integration boundary

A normal Android app cannot subscribe to Minecraft Bedrock's private game tick, render pipeline, or internal network packets. This repository exposes adapter event contracts but does not claim those events are connected to Minecraft. The overlay can draw above the game after Android's overlay permission is granted. Bedrock-native gameplay changes must use supported add-on/Script API capabilities; unsupported internal cheats cannot be implemented as ordinary Android modules.

## Build

Open the project in Android Studio with the required SDK, NDK and CMake versions installed. Build the `app` debug variant. Gradle wrapper properties target Gradle 8.7; generate wrapper scripts locally with `gradle wrapper --gradle-version 8.7` if they are not present.
