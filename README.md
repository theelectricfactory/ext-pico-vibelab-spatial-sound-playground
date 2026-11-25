# Spatial Sound Playground

## Overview

Spatial Sound Playground is a mixed-reality app for PICO headsets: five sound objects float in the
user's real room, each playing its own looping sound in 3D space. Users grab and move them to hear
the sound move with them, choose one of ten sounds per object, switch them on and off, and change
the volume, which also changes the object's size. Real objects in the room hide the shapes, and
each shape's light falls on the room around it. The UI is available in English and Simplified
Chinese.

## Tech Stack

### Platform

- **PICO OS 6**
- **App type:** one full-space **Stage** (no WindowContainer), opened at launch, in **Mixed** style:
  the virtual content is shown over the real room's passthrough video.
- **Panels:** all attached to the Stage — the instructions panel, a Settings toolbar that follows
  the user's gaze (instructions, reset layout, language, exit), a per-object controller (sound,
  on/off, volume), and an exit confirmation.

### Language and SDK

- **Kotlin** 2.0.0
- **Jetpack Compose**, through PICO SpatialUI's Compose implementation
- **PICO Spatial SDK** 6.2.8 (BOM `com.pico.spatial:bom`):
  - `com.pico.spatial.core:core` — entities, components and systems (ECS): the 3D scene, spatial
    audio, materials, collisions and math.
  - `com.pico.spatial.ui:platform` — app launch activity, the Stage navigator (used to exit), and
    dp-to-meter conversion.
  - `com.pico.spatial.ui:foundation` — the Stage and its `SpatialView`, attachment panels, spatial
    tap and drag gestures, hover effect and controller haptics.
  - `com.pico.spatial.ui:design` — the SpatialUI theme (`PicoTheme`) and the `Text` and `Icon`
    components.
  - `com.pico.spatial.tracking:tracking` — head pose, to place the scene and panels around the user.
  - `com.pico.spatial.sense:sense` — the room's spatial mesh, so real objects hide the shapes and
    the shapes' light reaches the room.
- **PICO Spatial Editor** scene, packed at build time by the `com.pico.spatial.tools` Gradle plugin
  6.2.2 (module `editor-asset`).

### Build

| | |
|---|---|
| Gradle | 8.13 (wrapper included) |
| Android Gradle Plugin | 8.11.2 |
| Java | 11 (source and target compatibility) |
| compileSdk / minSdk / targetSdk | 35 / 35 / 35 |
| ABI | `arm64-v8a` |

### Content creation tools

ElevenLabs, Tripo AI, Figma Make, Weavy, Blender, OpenAI.

### AI Model

Claude Opus 5.5 (Anthropic).

## Requirements and Setup

- PICO Spatial SDK 6.2 installed, including the Spatial Editor 6.2
- JDK 17 or newer, to run the Android Gradle Plugin 8.x (the code itself targets Java 11)
- Android SDK with API level 35
- A PICO headset running PICO OS 6, or the PICO emulator
- Recommended: the PICO CLI (`npm install -g @picoxr/pico-cli`), to run the PICO emulator and
  install the app on a headset or emulator

Create a `local.properties` file in the project root with the paths to the Android SDK and to the
PICO SDK root (the `editor-asset` module needs the latter to pack the scene):

```properties
sdk.dir=/path/to/Android/sdk
spatial.tools.dir=/path/to/PICO/sdk
```

On macOS these are usually `~/Library/Android/sdk` and `~/Library/PICO/sdk`.

## Build

```bash
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. A release build needs its own
signing configuration.

## Project Structure

```
app/                      The application module
  src/main/java/…/        Kotlin sources: app entry (Main.kt), platform/ (launch activity),
                          content/ (Stage, panels, sound objects), theme/
  src/main/assets/        Sounds (audio/) and their precomputed animation curves (envelopes/)
  src/main/res/           Strings (English, Simplified Chinese), fonts, icons
editor-asset/             The Spatial Editor project with the 3D scene, packed into the APK
```
