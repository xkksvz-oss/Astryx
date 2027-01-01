# SIRIUS — Bedrock Android

Initial Android/NDK project structure for the SIRIUS companion overlay.

## Requirements

- Android SDK Platform 35
- Android SDK Build-Tools
- NDK 27.0.12077973
- CMake 3.22.1
- JDK 17
- Gradle 8.7 (or Android Studio with Gradle sync)

Java source/target compatibility is set to Java 8. The Android build toolchain itself requires JDK 17.

## Build with Android Studio

Open this folder as an existing Gradle project, install the SDK/NDK/CMake versions above when prompted, then run the app debug build.

## Build from a terminal

If Gradle 8.7 is installed:

```bash
gradle assembleDebug
```

Generate the Gradle wrapper scripts and wrapper JAR locally:

```bash
gradle wrapper --gradle-version 8.7
```

Then run `./gradlew assembleDebug` (Windows: `gradlew.bat assembleDebug`).

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Integration boundary

This phase creates a normal Android application and JNI library. It does not inject code into Minecraft or claim access to private Bedrock engine APIs. The overlay/service and supported Bedrock pack integration are separate implementation work.
