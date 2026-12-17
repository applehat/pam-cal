# Setting up a calendar

How to turn a fresh Pastigio FRAME156 into PamCal, start to finish. Every change to the device has its undo in [Changes to the device, and their undo](#changes-to-the-device-and-their-undo). What the frame is, and why each step is needed, is in [hardware.md](hardware.md). Nothing here needs the internet once the APK is built.

## Before you start

- A computer with the Android SDK's `platform-tools` (for `adb`) and a JDK 17 ([building.md](building.md)).
- A USB-A to USB-C **data** cable; USB-C to USB-C does not enumerate on this frame. Power the frame from its own 12V barrel plug.
- On the frame, in Frameo: Settings, About, Beta Program on, then ADB Access on. Leave "Enable transfer from computer" off.
- Name the frame in every `adb` command (`adb -s <serial>`; `adb devices` shows the serial).
- Check root: `adb -s <serial> shell su -c id` prints `uid=0(root)` with no prompt. From PowerShell, push longer commands as an LF-only script to `/data/local/tmp` and run it with `su -c`.

## The steps

1. **Build the release APK.** `./gradlew assembleRelease` writes `app/build/outputs/apk/release/app-release.apk`. It is signed with the build computer's `~/.android/debug.keystore` (`app/build.gradle.kts`). Every later update must be signed with the same key, because a different key needs an uninstall, which erases the plans: **keep a copy of that keystore**, or set up your own release key before the first install and keep that.
2. **Install it.** `adb -s <serial> install -r app/build/outputs/apk/release/app-release.apk`.
3. **Disable the updaters and the factory test app:** `pm disable-user` on `com.muxintu.app.mxota`, `android.rockchip.update.service` and `com.szclink.app.cldevicetest`, as root. A new PamCal is always sideloaded.
4. **Disable Frameo, do not uninstall it:** `pm disable-user net.frameo.frame`. PamCal is then the only real Home app (the stock `launcher3` is already disabled on this frame, and Settings' `FallbackHome` has priority -1000), so Android starts it at every boot and after every crash with no "choose a Home app" list. If any other Home app is enabled, a crash of PamCal brings up that list.
5. **Turn Android's window and transition animations off,** so the keyboard comes and goes in one picture: `settings put global window_animation_scale 0` and `settings put global transition_animation_scale 0`. Leave `animator_duration_scale` at 1.
6. **Forget the home network.** Remove any saved Wi-Fi network in Android's Wi-Fi settings, so no home password stays on the calendar. PamCal turns Wi-Fi off itself at every start and uses the radio only for its own network ([phone-wifi.md](phone-wifi.md)).
7. **The boot animation (optional).** Copy `boot/bootanimation.zip` over `/system/media/bootanimation.zip` ([brand-and-boot.md](brand-and-boot.md)). This means remounting `/system`: keep a copy of the stock ZIP first, and leave `/system` read-only afterwards. Writing to `/system` also moves the time the frame wakes at after a power cut ([clock.md](clock.md)), so do it before the calendar is in use, not after.
8. **Start it.** Reboot, or send the Home intent: `adb -s <serial> shell su -c "am start -a android.intent.action.MAIN -c android.intent.category.HOME -p com.pamcal"`. On the calendar, set the date and time from the welcome or from Settings, then look through the settings below.

PamCal turns hardware overlays off by itself at every start ([display-flash.md](display-flash.md)); there is nothing to do for that.

## Settings on the calendar

Every setting has a default for a first day on the wall, and each can be changed from the gear on the calendar:

| Row | Default |
|---|---|
| Week starts on | Sunday |
| Printed holidays, Seasonal looks | On, On |
| Coming up shows | 1 month |
| How it hangs | Automatic |
| At night | Dim, from 10:00 PM to 6:00 AM |
| When left alone | Stay bright |
| Start-up song | On |

Settings, More also has Android settings (with a gold button floating over it to come back), Restart the calendar and Turn the calendar off.

## Updating it later

Build again with the same keystore and `adb -s <serial> install -r` the new APK; the plans are kept. Never uninstall and never clear the app's data: both erase the plans. To read the crash log first: `adb -s <serial> shell su -c "cat /data/data/com.pamcal/files/crashes/*"` ([crash-recovery.md](crash-recovery.md)).

## Changes to the device, and their undo

| Change | Undo |
|---|---|
| Updaters and test app disabled (step 3) | `pm enable <package>` for each |
| Frameo disabled (step 4) | `pm enable net.frameo.frame`. With Frameo back, a PamCal crash brings up the "choose a Home app" list. |
| Window and transition animations at 0 (step 5) | `settings put global window_animation_scale 1` and the same for `transition_animation_scale`. PamCal does not depend on them. |
| Home network forgotten (step 6) | Join it again in Android's Wi-Fi settings. PamCal will turn Wi-Fi off at its next start. |
| Boot animation replaced (step 7) | Copy the stock ZIP back to `/system/media/bootanimation.zip` (remount, then read-only again). |
| Hardware overlays off, by PamCal at every start | Until the next boot: `adb -s <serial> shell su -c "service call SurfaceFlinger 1008 i32 0"`. For good: remove `HardwareOverlays.turnOffAtStart()` from `App.onCreate` and install that build. |
| PamCal installed as Home | `pm enable net.frameo.frame`, then `adb -s <serial> uninstall com.pamcal` (this erases the plans). |

`com.android.launcher3` and `com.android.systemui` are disabled on this frame as it arrives (no status bar, no Back or Home button); nothing here changes them.
