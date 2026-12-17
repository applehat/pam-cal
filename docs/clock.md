# The clock and the welcome

The frame has no working clock chip: after a power cut it wakes at Android's floor, the last time `/system` was written, and with Wi-Fi off nothing corrects it ([hardware.md](hardware.md#facts-that-shape-the-app)). So PamCal keeps its own idea of the time, asks after every boot whether the date is right, and sets the clock itself after its own Restart. The rules are in `core/BootClock.kt`; the app side is `clock/FrameClock.kt`.

## What it keeps

`shared_prefs/pamcal_clock.xml` holds the last time PamCal trusted the clock (`last_trusted_ms`, and `last_trusted_mark` with the boot count, boot id and uptime), saved about once a minute while the clock looks right, whenever the clock is set, and at Restart and Turn off. After Restart or Turn off it also holds `clean_stop`. A clock earlier than the day the APK was built, or than the last trusted time, "looks wrong" and is never trusted.

**The best guess of now** (`BootClock.bestGuess`) is the system clock if it looks right; otherwise the last trusted time plus what the uptime clock says has passed since (exact on the same boot; after a boot, at least this boot's uptime). The welcome and Set the date both use it.

## Setting the time

- **By hand:** the welcome's "Fix the date and time", or Settings, Set the date and time. Set the date opens on the best guess.
- **From a phone:** opening the phone page sends the phone's clock (`POST /api/time`), and the calendar sets its own if they differ by more than two minutes.
- **After a clean Restart:** Restart saves the time and `clean_stop` just before rebooting. At the first start of the next boot, before anything is drawn, PamCal sets the clock as root to the saved time + 10 seconds (a guess for shutdown and the boot loader, `BootClock.SHUTDOWN_AND_LOADER_MS`) + this boot's uptime. The record is used once.

The clock is set with `date -u` as root (`clock/TimeSetter.kt`).

## The welcome after each boot

The first time PamCal comes up after a boot it opens the welcome over the calendar (`welcome/`): Pam, the wordmark, "Welcome to PamCal!" and "Your Wi-Fi-free calendar.", in the look of the day, then:

- **When the clock looks right:** "Is this still right?" with the date and time, and "Yes, that's right" (saves the clock as trusted) or "Fix the date and time".
- **When it looks wrong** (a power cut, Turn off): "The calendar lost track of the time while it was off.", then "It was last right on ..." with the last trusted time, and only Fix. No time is shown as now. If Set the date closes without setting the clock, the welcome comes back.

It never goes away by itself and Back does nothing. If the clock is corrected while it is up, it turns into the normal question. It is opaque, so the calendar never shows on a day it knows is wrong, and the night rule does not apply while it is up.

Once per boot is decided by `StartupSong.claimStart`, which stores the handled boot (count, boot id, uptime) in `shared_prefs/pamcal_startup_song.xml`; the song and the welcome both go by its answer. Reopening the app, waking the screen or turning the frame never shows it again on the same boot.

While the clock is untrusted nothing is saved, so a second power cut before anyone fixes the time leaves the best guess at the first one's last save plus the newest boot's uptime.
