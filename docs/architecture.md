# Architecture

How the code is laid out, how plans are stored, what the phone page calls, and the rules that explain why the app is built the way it is.

## Rules the app is built to

- **Offline for good.** No internet, no accounts, no analytics, no update check, no outside address in the app or the phone page. Network code lives only in `net/`.
- **One Android app, one activity.** `HomeActivity` is the Home app and the only activity. Every other screen is a view inside its window, because a window switch flashes the glass black on this hardware ([display-flash.md](display-flash.md)).
- **Plain views in real pixels.** The month is one custom `View` drawn on a `Canvas`. Sizes are device pixels for 1920×1080 (wide) and 1080×1920 (tall), not `dp`: the frame reports a wrong density. No Compose, no WebView.
- **`minSdk` and `targetSdk` 27.** The frame runs Android 8.1 and the app is only ever sideloaded. A newer target adds limits on hotspots and background work.
- **Few libraries.** Kotlin's own, and ZXing core for the QR codes. The HTTP server is hand-written on `ServerSocket`; the phone page is plain HTML, CSS and JavaScript with no build step.
- **Pam is never asked.** Anything that is a matter of taste ships with a default and a setting she can change on the calendar ([setup-a-calendar.md](setup-a-calendar.md#settings-on-the-calendar)).
- **It only offers.** The typed-time patterns put up offers; nothing changes a plan without a tap.
- **Wi-Fi is the calendar's own, or off.** It never joins a home network ([phone-wifi.md](phone-wifi.md)).

## Code layout

```
core/   :core, pure Kotlin, no Android. Tests: ./gradlew :core:test
  com/pamcal/core/
    MonthGrid, Holidays, Seasons    the month, printed holidays, which look today wears
    Plan, Model, Recurrence         plans; which plans fall on a day (repeats, runs, skipped days)
    PlanParser                      offers from typed words (patterns in design.md)
    CellFit, ComingUp, Format       fitting plans in a box; the Coming up list; time formats
    BootClock                       best guess of now after a boot; the clean-restart rule
    ScreenRest                      when the screen dims or goes off
    Watch                           the watcher's and the crash-loop rules
  com/pamcal/data/PlanStore         the store interface
app/    :app, the Android app
  data/SqlitePlanStore    plans in SQLite
  ui/                     HomeActivity, the month, the panel, the write sheet, themes, Layers, Popover, Tokens
  settings/               Settings and Set the date pop-overs, brightness, Restart and Turn off
  welcome/                the welcome after each boot
  net/                    Use my phone: the PamCal Wi-Fi, DNS, the HTTP server and the phone API
  clock/                  the app's clock and setting the system time as root
  sound/                  the start-up song and the volume
  watch/                  crash log, watcher service, safe screen, debug hooks
  assets/phone/           the phone page
```

`ui/Tokens.kt` holds every color, size and word on screen. Logic that can be wrong belongs in `:core`, with a test.

## The one window

`ui/Layers.kt` stacks these views in `HomeActivity`'s window, from the bottom: the calendar; Use my phone (`net/UseMyPhone.kt`); Settings (`settings/SettingsPopover.kt`); the Restart and Turn off question (`ConfirmSheet`); Set the date (`settings/SetDatePopover.kt`); the welcome (`welcome/WelcomeLayer.kt`). A pop-over (`ui/Popover.kt`) is a dark scrim over the glass with one paper card on it; it appears and leaves in one picture. The safe screen after a crash loop is drawn in the same window instead of the calendar. Only Android's own Settings is another window, with a gold "Back to the calendar" button floating over it (`settings/OverlayService.kt`).

The gold button and the watcher bring the calendar back with the Home intent kept to PamCal (`ui/HomeIntent.kt`), not by naming the activity: Android 8.1 only treats a Home intent with no component as a Home start, and otherwise builds a second calendar. The Home intent closes any open pop-over; the welcome stays until it is answered.

## How it hangs

Settings, How it hangs: Automatic (the default, full sensor, all four ways up), Wide (sensor landscape) or Tall (sensor portrait). Every screen lays itself out from the size it is given (`ui/HomeLayout.kt`). `HomeActivity` handles the turn itself (`configChanges`), so an open sheet, the open day, the month on screen, an open pop-over and Use my phone carry on through a turn. `app/src/test/java/com/pamcal/RotationTest.kt` turns each screen on the desktop.

## Plans

```
plan(id INTEGER PRIMARY KEY,
     start_date TEXT NOT NULL,        -- 2026-12-18
     end_date TEXT NULL,              -- only for a plan that runs more than one day
     time_min INTEGER NULL,           -- minutes after midnight, NULL for no time
     text TEXT NOT NULL,
     repeat TEXT NOT NULL,            -- none, week, 2week, month, year
     position INTEGER NOT NULL, updated_at INTEGER NOT NULL)
plan_skip(plan_id INTEGER, date TEXT, PRIMARY KEY (plan_id, date))   -- "erase just this day"
setting(key TEXT PRIMARY KEY, value TEXT NOT NULL)
```

Rules the store enforces: `text` is trimmed, one line, at most 120 characters. A plan with an `end_date` has no `time_min`, and repeats `none` or `year`. `end_date` is at most 31 days after `start_date`. A monthly plan on the 29th, 30th or 31st, and a yearly plan on February 29, fall on the last day of a shorter month. Repeats have no end date. Every write is one transaction, so a crash or a power cut loses at most the write in progress.

## Phone calls

JSON over plain HTTP on port 8080, served only while Use my phone is open. The exact shapes and errors are in [`tools/phone-dev/API.md`](../tools/phone-dev/API.md).

| Call | Does |
|---|---|
| `GET /` | The page |
| `GET /api/month?y=2026&m=12` | Plans and holidays for a month, and today's date |
| `POST /api/plans` `{date, text, time, endDate, repeat}` | Add |
| `PUT /api/plans/{id}` `{text, time, endDate, repeat}` | Edit |
| `DELETE /api/plans/{id}` | Erase every time |
| `DELETE /api/plans/{id}?date=2026-12-18` | Erase that day of a repeating plan |
| `GET /api/offers?date=2026-12-18&text=...` | The offers `PlanParser` finds, so there is one copy of the patterns |
| `POST /api/time` `{epochMs, zone}` | The phone's clock; the calendar sets its own if they differ by more than two minutes |
| `GET /api/ping` | Sent about once a minute while the page is on screen, to keep the Wi-Fi up |

## Screen rest, Restart and Turn off

The rule is `core/ScreenRest.kt`; [design.md](design.md#behavior) has it in words. Only the calendar rests. Dim sets the window's brightness to 12 of 255. Off puts a black cover up and, as root, writes 0 to the backlight's `brightness` (`ui/ScreenLight.kt`). Android stays awake throughout, since with `systemui` disabled a touch would not wake it from sleep. Whenever the window's request goes away (a wake, the app dying) Android restores the brightness, and at every start the app switches the backlight back on if it finds it off.

Restart and Turn off ask first, save the clock with a clean-stop record ([clock.md](clock.md)), close the plan store, and run `svc power reboot` or `svc power shutdown` as root (`settings/FramePower.kt`), falling back to `reboot` or `reboot -p` only if `svc` fails. If nothing works, the card says so.

## Tests

`./gradlew test` runs the `:core` tests and the app's Robolectric tests, which render every screen in both hangs with Android's real drawing code into [`docs/screenshots/`](screenshots/). `SqlitePlanStoreTest` also runs on a device as an instrumented test; `connectedDebugAndroidTest` uninstalls the app afterwards, so never run it on a calendar in use.
