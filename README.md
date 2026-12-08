# Home Compare

Tour homes in 360 and compare them side by side on PICO OS 6.

Built with the PICO Spatial SDK 6.3.4 (Kotlin) for the PICO Space Program hackathon, Android track.

## What works in 0.2.2 (real-use set)
1. **Your own homes**: add, edit and delete homes (name, rent or buy price, size, beds, baths, address, listing link, description, status). All data stays on the device.
2. **Search, filter, sort**: search name, address and notes. Filter by status, rent or buy, minimum beds, maximum price, favorites. Sort by newest, price, size, price per size, checklist, rating or visit date.
3. **Favorites and rating**: a star on each card, and 1 to 5 stars per home.
4. **Your own 360 photos**: add any 2:1 360 photo from the device as a room. Rename, turn, sort and delete rooms.
5. **Room tour**: stand inside a room (full immersive Stage). Switch rooms and homes from the panel in the room. **Turn left** and **Turn right** turn the room smoothly by 45 degrees. **Look around** turns the room slowly at a constant speed until you tap **Stop** (it never starts by itself). **Hide** makes the panel a small **Show** pill, so the room is free. The home window closes and the home list minimizes when a tour starts.
6. **Pins in the room**: put a note where you look ("crack in the wall"), move it with arrows, edit or delete it.
7. **Checklist and notes**: your own checklist items (Settings), ticks per home, free notes.
8. **Compare window**: one column per home, one row per fact. The best value in a row is green.
9. **Visits**: plan a viewing (date, time, agent contact). Reminder notification, add to calendar, call, email.
10. **Backup and share**: save or load all data and photos as one .zip file. Share a text summary.

## Changes
- **0.2.2**: Smooth 360 tour. "Turn left" and "Turn right" on the room panel turn the view by 45 degrees in 0.8 s (slow start, slow end). Quick taps add steps (4 at most) and more time, so the turn never gets faster. "Look around" turns the room at a constant speed (Settings: 4 to 30 degrees per second, default 12) until "Stop". The turn is temporary: it is not saved, and "Pin where I look" stays correct after a turn. "Hide" makes the room panel a small "Show" pill. When a tour starts, the window of that home closes and the home list minimizes ("Home window" and "Home list" on the room panel open them again; both can be switched off in Settings; a home window with a visit draft that is not saved stays open). The room scene is built one time: a new room or a new pin changes it in place, so the old photo stays until the new photo is ready (no dark gap) and the view does not snap back. An optional cross fade between photos (Settings, default off). Pin labels are 3 times larger (Settings: 1 to 5). Text fix: "1 pin in this room". This APK updates 0.2.1 in place (same signing key).
- **0.2.1**: Fix: adding a 360 photo always showed "Cannot open the file." (the size check read the result of a bounds-only decode, which is always empty). The app now copies the picked file into app storage first, then checks and decodes it, and shows a clear message only when the file really cannot be read. The room panel is now just below the eye line (it was at the bottom edge of the view), and "Pin where I look" is the first row under the title. The time and reminder rows on the Visit tab scroll sideways instead of squeezing the last choice. Photos wider than 6144 px decode at a smaller size first, to use less memory. Note: this debug APK has a new signing key, so uninstall 0.2.0 before you install it.
- **0.2.0**: All 10 real-use features.

## Build
Needs JDK 17 and Android SDK 35.
```
./gradlew assembleDebug testDebugUnitTest
```
The APK is `app/build/outputs/apk/debug/app-debug.apk`.

## Test on the PICO Emulator
1. Download PICO Emulator 6.3.0 from https://developer.picoxr.com/resources/ and start it with `./start-emulator.sh`.
2. Download `home-compare-0.2.2-debug.apk` from the [release v0.2.2](https://github.com/ickma2311/home-compare/releases/tag/v0.2.2), or build it (see Build). Then `adb install -r home-compare-0.2.2-debug.apk` (use the `adb` in the emulator's `system-images/platform-tools/`).
3. Open Home Compare. Two demo homes show. Try: search, Filters, the sort buttons, the ☆ star, **Compare**.
4. Tap **+ Add home**, fill in the details, then on **360 rooms** add a 360 photo from the device (push one with `adb push photo.jpg /sdcard/Download/`).
5. Tap **Tour**. The home window closes and the home list minimizes. In the room, tap **Turn right**, then **▶ Look around**, then **▼ Hide** (the room keeps turning; **▲ Show** brings the panel back), then **■ Stop**. Tap **📍 Pin where I look**, type a note, move it with the arrows. Switch rooms or homes (the old photo stays until the new one shows), then **Leave** (the home list comes back).
6. On **Visit**, plan a visit 70 minutes from now with a 1 hour reminder. Allow notifications.
7. In **Settings**, change the "Look around" speed, the fade between photos and the pin label size (section **360 tour**). Save a backup, then load it again.

## Plan
See [docs/BUILD_PLAN.md](docs/BUILD_PLAN.md). Asset credits: [ASSETS.md](ASSETS.md).

## License
[MIT](LICENSE). The two demo 360 photos are CC0 (see [ASSETS.md](ASSETS.md)).
