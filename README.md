# Home Compare

Tour homes in 360 and compare them side by side on PICO OS 6.

Built with the PICO Spatial SDK 6.3.4 (Kotlin) for the PICO Space Program hackathon, Android track.

## What works in 0.1.0
- **Home list window**: two demo homes side by side, with price, size, checklist score and your first note.
- **360 room**: tap "Tour in 360" to stand inside the room (full immersive Stage). A panel in the room lets you open notes, go to the other home, or leave.
- **Notes window**: one window per home, with a 5-item checklist and free text. Notes save on the device and update every window at once.

## Build
Needs JDK 17 and Android SDK 35.
```
./gradlew assembleDebug testDebugUnitTest
```
The APK is `app/build/outputs/apk/debug/app-debug.apk`.

## Test on the PICO Emulator
1. Download PICO Emulator 6.3.0 from https://developer.picoxr.com/resources/ and start it with `./start-emulator.sh`.
2. `adb install -r app-debug.apk` (use the `adb` in the emulator's `system-images/platform-tools/`).
3. Open Home Compare. Tap **Notes** on a home, tick two checklist items, type a note. Tap **Tour in 360**. In the room, tap **Go to** the other home, then **Leave**.

## Plan
See [docs/BUILD_PLAN.md](docs/BUILD_PLAN.md). Asset credits: [ASSETS.md](ASSETS.md).
