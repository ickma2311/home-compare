# Home Compare

Tour homes in 360 and compare them side by side on PICO OS 6.

Built with the PICO Spatial SDK 6.3.4 (Kotlin) for the PICO Space Program hackathon, Android track.

## What works in 0.2.1 (real-use set)
1. **Your own homes**: add, edit and delete homes (name, rent or buy price, size, beds, baths, address, listing link, description, status). All data stays on the device.
2. **Search, filter, sort**: search name, address and notes. Filter by status, rent or buy, minimum beds, maximum price, favorites. Sort by newest, price, size, price per size, checklist, rating or visit date.
3. **Favorites and rating**: a star on each card, and 1 to 5 stars per home.
4. **Your own 360 photos**: add any 2:1 360 photo from the device as a room. Rename, turn, sort and delete rooms.
5. **Room tour**: stand inside a room (full immersive Stage). Switch rooms and homes from the panel in the room.
6. **Pins in the room**: put a note where you look ("crack in the wall"), move it with arrows, edit or delete it.
7. **Checklist and notes**: your own checklist items (Settings), ticks per home, free notes.
8. **Compare window**: one column per home, one row per fact. The best value in a row is green.
9. **Visits**: plan a viewing (date, time, agent contact). Reminder notification, add to calendar, call, email.
10. **Backup and share**: save or load all data and photos as one .zip file. Share a text summary.

## Changes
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
2. `adb install -r app-debug.apk` (use the `adb` in the emulator's `system-images/platform-tools/`).
3. Open Home Compare. Two demo homes show. Try: search, Filters, the sort buttons, the ☆ star, **Compare**.
4. Tap **+ Add home**, fill in the details, then on **360 rooms** add a 360 photo from the device (push one with `adb push photo.jpg /sdcard/Download/`).
5. Tap **Tour**. In the room, tap **📍 Pin where I look**, type a note, move it with the arrows. Switch rooms or homes, then **Leave**.
6. On **Visit**, plan a visit 70 minutes from now with a 1 hour reminder. Allow notifications.
7. In **Settings**, save a backup, then load it again.

## Plan
See [docs/BUILD_PLAN.md](docs/BUILD_PLAN.md). Asset credits: [ASSETS.md](ASSETS.md).
