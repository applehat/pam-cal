# Coming back after a crash

If PamCal crashes it restarts, and the person using it never meets an Android dialog or a dead screen. There are four layers, cheapest first. On this frame the calendar is back about two seconds after a crash, and a frozen screen is restarted in about a minute.

## 1. A crash log, and no Android crash dialog

`watch/CrashLog.kt` is the uncaught-exception handler in every PamCal process. It writes the stack to `files/crashes/NNNNNNNNNN.txt` (the last 20 are kept), with a first line the app reads back (`boot=<count>|<boot id> elapsed=<uptime ms> kind=crash|frozen|watch-crash`), the app version and the time, then ends its own process. It does not hand the crash on to Android: on this firmware that puts up "PamCal has stopped" on the very first crash, and no setting turns that off.

To read the log: `adb -s <serial> shell su -c "cat /data/data/com.pamcal/files/crashes/*"`.

Every plan write is one SQLite transaction, so a crash in the middle of one loses only that write.

## 2. Android restarts its Home app

PamCal is the only Home app, so Android starts it again by itself after a crash or a kill, with no "choose a Home app" list. This is why Frameo must stay disabled: Android clears a crashed Home app's preferred-Home entry, and with a second Home app installed the next crash would put up the chooser.

## 3. The watcher

`watch/WatchService.kt` runs in its own process (`:watch`), started at boot, from `App.onCreate` and whenever the calendar comes to the front. It is a foreground `START_STICKY` service, so Android restarts it if it is killed. Every 10 seconds it checks the main process and pings its main thread. The rule is `WatchRule` in `core/Watch.kt`, with tests:

- An Android dialog for PamCal ("has stopped", "isn't responding"): kill the process, which removes the dialog, and start the calendar.
- Main thread silent for 45 seconds, after a 30 second start-up grace: frozen. Its stacks are dumped to `/data/anr/`, it is killed and restarted, and the crash log records `frozen`.
- Calendar not running or not in front for 15 seconds: start it.
- It leaves the calendar alone while Android's Settings is open from PamCal's own row (bringing it back after 2 minutes only if the app died there), and while the screen rests. A calendar that froze while resting is caught when a touch makes Android say "isn't responding".

## 4. Safe screen for a crash loop

More than 3 crashes or frozen kills within 5 minutes of uptime on one boot, and the next start shows a plain screen instead of the calendar: "Something went wrong." / "Your plans are safe.", with "Try again" (forgets the crashes and opens the calendar) and "Restart the calendar". Nothing else is built on that start. A reboot always starts fresh. Rule `CrashRule` in `core/Watch.kt`; pictures `wide-safe.png`, `tall-safe.png` and `wide-safe-failed.png` in [screenshots/](screenshots/).

## If the whole of Android hangs

Android's `system_server` watchdog restarts the framework after a minute, and PamCal comes back as Home. The kernel has no hardware watchdog driver, and its soft-lockup detector only logs (`softlockup_panic` is 0); a kernel oops reboots after 5 seconds.

## Debug hooks

Only in a debug build (`watch/DebugHooks.kt`), through extras on `HomeActivity`'s intent, so only adb reaches them. The crash hooks act at the start of a new activity:

```
am start -n com.pamcal/.ui.HomeActivity --ei debug_freeze 300                       # main thread asleep 300 s
am start -n com.pamcal/.ui.HomeActivity --ei debug_freeze 300 --ez debug_as_resting true
am start -n com.pamcal/.ui.HomeActivity --ei debug_crash_starts 4                   # this and the next 3 starts crash
am start -n com.pamcal/.ui.HomeActivity --ez debug_crash_in_write true              # crash inside a plan write
```

The rest go with the Home intent, as root, so the one calendar gets them (an `am start -n` can build a second calendar beside the first):

```
H='am start -a android.intent.action.MAIN -c android.intent.category.HOME -p com.pamcal'
su -c "$H --el debug_connect_idle_ms 9000"                    # Use my phone closes after 9 s once
su -c "$H --es debug_rest DIM"                                # or OFF: the calendar rests now
su -c "$H --es debug_hang TALL"                               # or WIDE, AUTOMATIC
su -c "$H --ez debug_welcome true"                            # the welcome over the calendar
```
