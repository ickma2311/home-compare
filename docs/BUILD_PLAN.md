# Home Compare: build plan

PICO Space Program hackathon, Android track (PICO Spatial SDK, Kotlin).
Submission deadline: 2027-02-01 12:00 PST. No headset: every step must work on the PICO Emulator.

## Idea in one line
Tour two or three homes in 360 and compare them side by side in spatial windows: notes, checklist, price and (later) an AI pros and cons table.

## Judging (25% each) and how we answer it
| Criterion | Our answer |
|---|---|
| Innovation and creativity | Compare homes in space, not one home at a time. Notes windows of each home stay side by side. |
| Spatial experience design | Immersive 360 room (Stage), floating panel in the room, one notes window per home, home list window. |
| Technical implementation | PICO Spatial SDK 6.3.4: WindowContainer, Stage, SpatialView, ECS entity with UnlitMaterial on an inside-out sphere, attachment panel. |
| Polish and presentation | Real emulator capture, clean CC0 rooms, under 3 minute video. |

## Milestones
| Date | Gate | Scope |
|---|---|---|
| 2026-12-17 | M1: first emulator build | 1 or more 360 rooms (Stage) + 1 notes window. **This version (0.1.0).** |
| 2026-12-21 | Real-use set | Chao chose the full real-use set (10 features). **Version 0.2.0 has all 10.** Emulator test by Chao. |
| 2027-01-03 | M2: compare | Pins on a spot in the room ("no outlet here"), compare window (table of all homes), room switch inside a home, load your own 360 photo from storage. **Done early in 0.2.0.** |
| 2027-01-17 | M3: AI | Frontier model reads listing text and the notes and makes a pros and cons table (Frontier Models category). Key entered by Chao on the device only. |
| 2027-01-25 | M4: polish | Floor plan window, sounds, onboarding, emulator video capture, README with testing steps. |
| 2027-01-31 | Submit | APK, public repo, YouTube video < 3 min, Devpost text. Chao does the final submission. |

## Version 0.2.0 (real-use set) scope
See README "What works in 0.2.0". Data: one JSON file (`files/home_compare.json`, written to a temp file, synced, then renamed) plus photos in `files/panoramas/`. Reminders: `AlarmManager.setAndAllowWhileIdle`, set again at app start and at boot. File pickers and the notification prompt run in a small `PickerActivity`. Pins are attachment panels, children of the photo sphere, placed from the head direction (`HMDTrackingProvider`); if the head pose is not known, the pin goes in front and the user moves it with arrows.

Two separate review agents checked the code (13 findings, then 7 on the fixes). All are fixed, except one limit: reminders can come some minutes late, because exact alarms need a special permission.

## Version 0.1.0 (M1) scope
- Window 1, Home list: 2 demo homes side by side. Price, size, summary, checklist score, first note line. Buttons: Tour in 360, Notes.
- Window 2, Notes (one instance per home): 5-item checklist and free text. Saved on the device (SharedPreferences). Synced live with the other windows.
- Stage, Room: full immersive 360 photo on a 20 m inside-out sphere at eye height (1.6 m). Panel in the room: home name, checklist score, Notes, Go to other home, Leave.

## Known risks for M1 (check on the emulator)
1. Photo is mirrored left to right: set `PanoramaSphere.FLIP_HORIZONTAL` to the other value.
2. Photo starts at a bad direction: set `Room.yawOffsetDeg`.
3. Room panel is not visible: the attachment panel is a child of the sphere; move it in `RoomStage.kt`.
4. Emulator runs PICO OS 6.3.0 on API 36. The app targets API 35 with minSdk 26; this is fine for install.

## Build
- Cloud or any machine with JDK 17 and Android SDK 35: `./gradlew assembleDebug testDebugUnitTest`.
- The build uses Google's Maven Central mirror first, because Maven Central often answers HTTP 429 to cloud builds.
- PICO packages come from `https://artifact.bytedance.com/repository/Volcengine`.

## Run on the PICO Emulator (Mac)
1. Start the emulator: `./start-emulator.sh` in the emulator folder.
2. Install: `<emulator folder>/system-images/platform-tools/adb install -r app-debug.apk`.
3. Open "Home Compare" from the app library, or `adb shell am start -n com.ickma.homecompare/.platform.LaunchActivity`.

## Version 0.2.1 (fixes from the demo video review, Mission Control ticket 4)
- 360 photo import: the 0.2.0 import treated the empty result of a bounds-only decode as "Cannot open the file.", so every import failed. 0.2.1 copies the picked file to a temp file in cache while the picker activity is still open (the read grant holds only then), then decodes from that file. Photos wider than 6144 px decode at half size (or less) before the scale to 4096 x 2048, to limit memory. Old temp copies are deleted at app start. Unit tests: `PanoramaImporterTest`.
- Room panel: center moved from 0.55 m down / 0.9 m away (about 31 degrees down) to 0.22 m down / 1.0 m away (about 12 degrees down). The pin row is now the first row under the title.
- Visit time and reminder rows scroll sideways (the last chip was squeezed into a thin pill).
- Known limit: the room panel height is fixed for a standing user (eye at 1.6 m). For a seated user it is near the eye line.
- Debug signing: the 0.2.1 APK uses a new debug key, so it cannot update 0.2.0 in place: uninstall 0.2.0 first (`adb uninstall com.ickma.homecompare`; this deletes app data, so save a backup first).

## Version 0.2.2 (smooth tour for demo video v4, Mission Control ticket 7)
- Why: the PICO Emulator cannot turn the head from a script, and 0.2.1 turned the photo in jumps. A smooth look-around must come from the app.
- `ViewTurn` (pure Kotlin, unit tests in `ViewTurnTest`): the temporary view yaw as a function of time. "Turn left / right" = eased 45 degree turn in 0.8 s. "Look around" = constant speed until "Stop". Not saved; `Room.yawOffsetDeg` keeps its meaning. A late frame never changes the speed. Quick taps queue at most 4 steps and the time grows with the distance, so the peak speed stays that of one step (about 88 degrees/s).
- `RoomStageState`: the room scene is built one time and lives as long as the stage. Photo spheres, pin labels and the panel change in place (0.2.1 built the scene again for each room and pin change, which gave a dark flash and would reset a turn). The old photo stays until the new texture is ready. Optional cross fade: the new sphere is a little smaller (0.97) and transparent, its opacity goes 0 to 1, then it becomes opaque.
- Frames: the PICO engine frame hook (`RoomFrameSystem`, an ECS `System`) applies the yaw in step with the rendered frames. If that hook does not run, the display frames (`Choreographer`) do the same work. Logcat tag `HomeCompare/Room` says "Frame driver: engine frames" when the hook runs.
- "Pin where I look" uses the saved room yaw plus the temporary yaw.
- Hide: the room panel becomes a "Show" pill about 32 degrees below the eye line. The window of the toured home closes (`Nav.closeHome`); the home list minimizes (`SpatialNavigator.minimizeWindowContainer`) and comes back on "Leave" or "Home list".
- Pin label ids hold a number that is new for each photo that goes into the scene (`Shown.pinTag`). Reason: with "attachment V2" the SDK keeps a destroyed label under its old id, so a room that the user comes back to needs new ids.
- A home window with typed visit text that is not saved (`TourState.hasUnsavedDraft`) does not close at the tour start.
- Settings (section "360 tour"): look speed 4 to 30 degrees/s (default 12), fade 0 to 1.5 s (default off), pin label size 1 to 5 (default 3), 2 window options.
- Not done: an `Immersion` ramp at the tour start. SDK 6.3.4 gives the immersion level as read-only (`StageImmersionManager`), with no call to set it from the app.
- Photo size: the limit stays 4096 x 2048 (32 MB per decoded photo). 8192 x 4096 is 128 MB per photo, and a room change holds 2 photos for a moment, so 8192 needs a test on a device first.
- To check on the emulator (the cloud build cannot see it): the direction of "Turn right", even steps of "Look around", the minimize of the home list, the pin label size, and the cross fade (panels must stay visible during a fade).
