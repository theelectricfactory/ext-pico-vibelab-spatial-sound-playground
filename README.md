# Spatial Sound Playground

## Overview

Spatial Sound Playground is a mixed-reality app for PICO headsets: five sound objects float in the
user's real room, each playing its own looping sound in 3D space. Users grab and move them to hear
the sound move with them, choose one of ten sounds per object, switch them on and off, and change
the volume, which also changes the object's size. Real objects in the room hide the shapes, and
each shape's light falls on the room around it. The UI is available in English and Simplified
Chinese.

Each object plays its own note of one scale (D minor pentatonic), so any combination sounds good
together. The ten sounds are five sustained tones and five beats, kept in time with each other, and
each object pulses with the sound it plays. Tapping an object opens its controls, and tapping it
again switches it on or off; this works with controllers, with hands, or by looking and pinching.
The app saves the layout after every change and restores it at the next launch, and "Reset layout"
goes back to the original one.

Spatial Sound Playground is made to be published on **PICO VibeLab**.

## Tech Stack

### Platform

- **PICO OS 6**
- **App type:** one full-space **Stage** (no WindowContainer), opened at launch, in **Mixed** style:
  the virtual content is shown over the real room's passthrough video.
- **Panels:** all attached to the Stage — the instructions panel, a Settings toolbar that follows
  the user's gaze (instructions, reset layout, language, exit), a per-object controller (sound,
  on/off, volume), and an exit confirmation.
- **Permissions:** `com.picovr.permission.SPATIAL_DATA`, requested at launch, to read the room's
  spatial mesh. Without it the app still works, but real objects don't hide the shapes and their
  light doesn't reach the room.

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
- **PICO Spatial Editor** 6.2 scene, already packed and included as
  `app/src/main/assets/editor-asset.bundle`.

### Build

| | |
|---|---|
| Gradle | 8.13 (wrapper included) |
| Android Gradle Plugin | 8.13.2 |
| Java | 11 (source and target compatibility) |
| compileSdk / minSdk / targetSdk | 35 / 35 / 35 |
| ABI | `arm64-v8a` |

### Content creation tools

ElevenLabs, Tripo AI, Figma Make, Weavy, Blender, OpenAI.

### AI Model

Claude Opus 5.5 (Anthropic).

## Requirements and Setup

- JDK 17 or newer, to run the Android Gradle Plugin 8.x (the code itself targets Java 11)
- Android SDK with API level 35
- A PICO headset running PICO OS 6, or the PICO emulator
- Recommended: the PICO CLI (`npm install -g @picoxr/pico-cli`), to run the PICO emulator and
  install the app on a headset or emulator

Gradle downloads everything else, including the PICO Spatial SDK, from public Maven repositories.
The Spatial Editor is not needed to build.

Create a `local.properties` file in the project root with the path to the Android SDK (on macOS,
usually `~/Library/Android/sdk`):

```properties
sdk.dir=/path/to/Android/sdk
```

## Build

For testing on a headset or emulator:

```bash
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`, ready to install.

For publishing:

```bash
./gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/release/app-release-unsigned.apk`. It is unsigned on
purpose: PICO signs it when it publishes the app.

### The 3D scene

The scene's bundle is included, so no build step packs it. Only after changing the scene in
`editor-asset/` with the Spatial Editor does it need to be packed again, with the PICO CLI:

```bash
pico-cli editor pack --project editor-asset/src/main/res3d/SpatialPackContent --target-app-root .
```

## Project Structure

```
app/                      The application module
  src/main/java/…/        Kotlin sources: app entry (Main.kt), platform/ (launch activity),
                          content/ (Stage, panels, sound objects), theme/
  src/main/assets/        Sounds (audio/), their precomputed animation curves (envelopes/) and the
                          packed 3D scene (editor-asset.bundle)
  src/main/res/           Strings (English, Simplified Chinese), fonts, icons
editor-asset/             The Spatial Editor project with the 3D scene; not part of the build
licenses/                 Licenses of the fonts and icons
```
