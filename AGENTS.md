# AGENTS.md

Notes for a coding agent (or a person) working in this repo, and above all for one who has forked it to make a calendar for somebody else.

PamCal was built for one person, on one photo frame. Her name, her portrait and one family birthday are built into it. If you are making this for your own "Pam", the first section lists what to change. Read `README.md` for what the app is and `docs/` for how it works.

## Making it yours

Ask the owner these before changing anything:

1. Who is it for, and what should it be called? (Here: Pam, "PamCal".)
2. Whose birthday, if any, should get the party look, and on what date? (Here: Cameron, March 26.)
3. Is there art for the new name, or should the app go without a portrait?
4. Is there a start-up jingle, or should it be silent?
5. What hardware will it run on? (See "Other hardware" below.)

Then work through this list. Each item names where the thing is defined; use a search for the old value to find the comments and tests that mention it.

### The birthday (do this one even if you change nothing else)

March 26 is the builder's birthday. It is a joke between him and Pam, and it is loud on purpose: a countdown in the week before, then bunting, balloons, confetti and a plan that reads "Be extra nice to Cameron". It will make no sense on anyone else's wall.

- The date: `core/src/main/kotlin/com/pamcal/core/Seasons.kt`, `BIRTHDAY = MonthDay.of(3, 26)`.
- The name printed in the day box: `core/src/main/kotlin/com/pamcal/core/Holidays.kt`, `CAMERONS_BIRTHDAY`.
- The on-screen words (title, countdown, the "Be extra nice" plan): `app/src/main/java/com/pamcal/ui/Birthday.kt`.
- The look itself: `Themes.kt`, `Ornaments.kt`, `DecoView.kt` and the birthday parts of `MonthView.kt` and `PanelView.kt` in `app/src/main/java/com/pamcal/ui/`.

To change whose birthday it is: change the date and the three sets of words, then check the name still fits. The layout was tuned for the length of "Cameron's Birthday"; a longer name may wrap or be cut, and the screenshot tests will show you.

To remove it: there is no switch for it. Take the birthday out of `Holidays.kt` and out of the look selection in `Seasons.kt`, then remove what no longer has a caller. Tests in `core/src/test` and `app/src/test` cover the birthday and its renders (`*-birthday*.png` in `docs/screenshots/`); update or delete them with it.

### The name

- App name the system shows: `app/src/main/res/values/strings.xml`, `app_name`.
- Words on the calendar's screens: `app/src/main/java/com/pamcal/welcome/Words.kt` ("Welcome to PamCal!"), `app/src/main/java/com/pamcal/settings/Words.kt`, and `ui/Tokens.kt`. Search `app/src/main` for `PamCal` in string literals.
- The phone page: `app/src/main/assets/phone/` (`index.html` title and "PamCal on the wall", messages in `app.js`).
- The Wi-Fi network name: `app/src/main/java/com/pamcal/net/NamedWifi.kt`, `SSID`.
- The address phones open: `app/src/main/java/com/pamcal/net/Captive.kt`, `NAME = "pam.cal"`. Any name works, since the calendar answers every DNS question itself while its Wi-Fi is up; keep it short and typeable.
- The package (`com.pamcal`, in `app/build.gradle.kts` and every source path) does not show on screen. Renaming it is optional and touches every file; the docs' adb commands use it too.

One wording rule to keep: on screen the device is never called a "frame" or a "tablet". It is "the calendar" or its name. The person using it may not know what it used to be. See `docs/design.md`.

### The art

- `brand/` holds the source art: Pam's portrait (`girl.png`), the sun, the lettering and the lockup. The app's copies are `app/src/main/res/drawable-nodpi/brand_girl.png`, `brand_sun.png` and `brand_wordmark.png`.
- This is a drawing of a real person, made for her. Do not reuse it for someone else's calendar, and do not ask an image model to redraw or "adapt" it. Replace all three with the owner's own art, or remove the portrait and set the name in the app's display font (Fraunces).
- `boot/bootanimation.zip` is the boot animation with the same art. Replace it or leave the device's own. `docs/brand-and-boot.md` gives the format rules (stored, not deflated; `desc.txt`).

### The jingle

`app/src/main/res/raw/startup_song.mp3` plays once per boot. It was made for this gift and sings about this calendar. Replace it with the owner's own, or turn the song off by default (`docs/startup-song.md`).

### Holidays, time zone and language

- The printed holidays and the holiday looks are United States ones (`Holidays.kt`, `Seasons.kt`). Seasons are northern-hemisphere.
- The time zone is whatever the device is set to.
- All words are English and live in code (`Tokens.kt`, the `Words.kt` files), not in string resources. The typed-time patterns in `PlanParser.kt` are English too.

### The signing key

The release build is signed with the build computer's Android debug key so that it could be installed over the earlier builds without erasing plans (`app/build.gradle.kts`, `docs/setup-a-calendar.md`). For a fresh install, make your own keystore and keep it: every later update must be signed with the same one.

## Other hardware

The app was built for and tested on one device only: a Pastigio FRAME156 (15.6 inch, 1920×1080, Rockchip RK3326, Android 8.1, rooted). Other Android photo frames and tablets will probably work, but nothing here has been tried on them. What to check, most likely trouble first:

- **Root.** Restart and Turn off, Screen off at night (it writes the backlight file), setting the clock, and the named open Wi-Fi all go through `su`. Without root the app still runs: the Wi-Fi falls back to Android's local-only hotspot with a generated name and password, and the rest need another way or go without.
- **Device paths.** The backlight path and the display fix in `docs/display-flash.md` are specific to this Rockchip build. `docs/hardware.md` lists what this frame has.
- **Screen size.** Layouts are in real pixels for 1920×1080 and 1080×1920. Another resolution needs the layout numbers revisited (`HomeLayout.kt`); the screenshot tests render at that size.
- **Android version.** `minSdk` and `targetSdk` are 27. Newer Android versions restrict background services, tethering and hidden APIs that this app uses; expect work there.
- **A real clock.** This frame forgets the time when unplugged, so the app keeps its own (`docs/clock.md`). On a device with a working clock that machinery is harmless.
- **Being the Home app.** `docs/setup-a-calendar.md` is the procedure used on this frame, with the undo for each step.

## Working in this repo

- Build and test: JDK 17 and the Android SDK, then `./gradlew assembleDebug test`. The tests also redraw every picture in `docs/screenshots/`; look at the ones your change affects.
- `core/` is pure Kotlin with the calendar rules. Put logic there with a test, and keep `app/` for drawing and Android.
- The app is one activity with plain views. Do not add activities for new screens: on this hardware a window switch flashes the display (`docs/display-flash.md`).
- No network libraries, no analytics, no outside addresses. It has to work with no internet for good.
- On a real device, never clear the app's data and never uninstall to update: both erase the owner's plans. Install with `adb install -r`. `connectedDebugAndroidTest` uninstalls the app afterwards; do not run it on a calendar that is in use.
- Do not write boot or resource partitions, and do not remount `/system`. Nothing in this project needed it.
