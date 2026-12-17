<p align="center">
  <img src="brand/lockup.png" alt="PamCal" width="560">
</p>

<p align="center"><b>A wall calendar that never needs the internet.</b><br>
Tap a day, write a plan, and it stays on the wall where everyone can see it.</p>

<p align="center">
  <img src="docs/screenshots/wide-home.png" alt="The PamCal home screen, hung wide: December 2026 with plans written in the boxes, and Today and Coming up in the green panel" width="100%">
</p>

PamCal turns a 15.6 inch touch photo frame into a paper-style month calendar for the kitchen wall. The whole month stays on screen with plans written in the boxes. A green panel beside it shows today's date and plans in large type, readable from the doorway, and what is coming up next.

It has no accounts, no sync, no cloud and no updates. It keeps its own clock, it looks after itself, and the only network it ever touches is a small one it makes for a few minutes when someone wants to add plans from their phone.

## Why it exists

Pam spent a month looking at a digital wall calendar at Costco, from a popular brand. She would stop at it, think it over, and walk on. A month of shopping trips later, she bought it.

She got it home and it asked for Wi-Fi.

Pam does not have internet at home and does not want it. She worries about identity theft, and she is sure that plans on a calendar connected to the internet tell someone exactly when she is out, so they can rob the house. So her husband drove the calendar to a McDonald's, set it up on the public Wi-Fi, and drove it home. Back on her wall with no internet, it refused to do anything at all.

She told this story at Thanksgiving dinner, with anger, disgust and passion.

I asked, "So you just want a paper calendar, but with extra steps?"

As it turns out, yes. Pam is the very small market for a digital calendar that does not sync with anything. So that is what she got for Christmas.

It is shared here because there may be a Pam in your life too: someone who would use a calendar on the wall and wants nothing to do with accounts, apps or Wi-Fi. Fork it and make it theirs. [AGENTS.md](AGENTS.md) lists what to change, and you can hand that file to a coding agent as it is.

## What it does

All the pictures on this page are drawn by the app's own code, in the test suite, at the frame's real 1920×1080 size.

### Write a plan the way you would on paper

Tap a day and the panel opens it. Tap **Write a plan** and type. That is all most plans need.

As you type, PamCal reads the words. "Bake cookies at 3pm" offers to set the time to 3:00 PM and take "at 3pm" out of the words. It only offers; nothing changes without a tap. It also spots repeats ("every week", "birthday") and runs of days ("for 3 days", "until Sunday"). There is no language model and no internet: a small set of fixed patterns, with a test for every case, including the ones that must not offer ("Buy 3 pies").

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/wide-day.png" alt="A tapped day open in the panel, with its plans and a Write a plan button"></td>
    <td width="50%"><img src="docs/screenshots/wide-write.png" alt="The write sheet with Bake cookies at 3pm typed, offering Set the time to 3:00 PM"></td>
  </tr>
  <tr>
    <td>Tap a day: the panel shows it.</td>
    <td>Type "at 3pm" and it offers the time.</td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/wide-time.png" alt="More options: a time of 3:00 PM picked and Repeats set to Every week"></td>
    <td><img src="docs/screenshots/wide-days.png" alt="More options: Kids visiting, More than one day, through Sunday, December 27"></td>
  </tr>
  <tr>
    <td>A time and a repeat: every week, every 2 weeks, every month or every year.</td>
    <td>A plan can run for several days. It shows as a ribbon across the boxes.</td>
  </tr>
</table>

Text never shrinks to fit. A box shows the plans that fit at a readable size, then "+2 more".

### Today, Coming up, and both ways up

The panel lists the next days with plans, from a week to three months ahead. A day in the next month names its month under the number. The frame can hang wide or tall; PamCal turns with it by itself, and every screen lays itself out for either shape.

<table>
  <tr>
    <td width="62%"><img src="docs/screenshots/wide-newyear.png" alt="New Year's Eve: Coming up lists Saturday 2 January, with JAN under the number"></td>
    <td width="38%" rowspan="2"><img src="docs/screenshots/tall-home.png" alt="The home screen hung tall: the month on top, Today and Coming up underneath"></td>
  </tr>
  <tr>
    <td>On New Year's Eve, Coming up reaches into January and says so.<br><br>Hung tall (right), the month sits on top and the panel underneath.</td>
  </tr>
</table>

### It dresses up for the seasons and the holidays

The look follows today: a palette and a few ornaments for each season, and for each holiday on the day itself. Holidays are printed in the boxes the way a paper calendar prints them. A setting turns the looks off.

<table>
  <tr>
    <td width="25%"><img src="docs/screenshots/wide-winter.png" alt="Winter look"><br>Winter</td>
    <td width="25%"><img src="docs/screenshots/wide-spring.png" alt="Spring look"><br>Spring</td>
    <td width="25%"><img src="docs/screenshots/wide-summer.png" alt="Summer look"><br>Summer</td>
    <td width="25%"><img src="docs/screenshots/wide-autumn.png" alt="Autumn look"><br>Autumn</td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/wide-valentine.png" alt="Valentine's Day look"><br>Valentine's Day</td>
    <td><img src="docs/screenshots/wide-stpat.png" alt="St. Patrick's Day look"><br>St. Patrick's Day</td>
    <td><img src="docs/screenshots/wide-easter.png" alt="Easter look"><br>Easter</td>
    <td><img src="docs/screenshots/wide-mothers.png" alt="Mother's Day look"><br>Mother's Day</td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/wide-fathers.png" alt="Father's Day look"><br>Father's Day</td>
    <td><img src="docs/screenshots/wide-july4.png" alt="Independence Day look"><br>July 4</td>
    <td><img src="docs/screenshots/wide-halloween.png" alt="Halloween look"><br>Halloween</td>
    <td><img src="docs/screenshots/wide-thanksgiving.png" alt="Thanksgiving look"><br>Thanksgiving</td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/wide-xmas.png" alt="Christmas look"><br>Christmas</td>
    <td><img src="docs/screenshots/wide-newyear.png" alt="New Year's look"><br>New Year's</td>
    <td><img src="docs/screenshots/wide-birthday-eve.png" alt="The birthday countdown: 3 days until Cameron's birthday"><br>The birthday countdown</td>
    <td><img src="docs/screenshots/wide-birthday.png" alt="The birthday look: bunting, balloons, confetti and a striped gold box"><br>The birthday</td>
  </tr>
</table>

One family birthday gets its own party: a countdown in the week before, then bunting, balloons and confetti on the day. That birthday is the builder's own, March 26, and it is a joke that only works on Pam's wall. If you fork this, change or remove it first: [AGENTS.md](AGENTS.md) says where.

### Add plans from a phone, with no internet

Tap **Use my phone** and the calendar starts its own open Wi-Fi network, named `PamCal`. Scan the first square to join it, then the second to open `http://pam.cal`, where the month is laid out for a phone. Most phones also offer that page by themselves, as the Wi-Fi's sign-in page. The network shares no internet, and it turns off when you tap Done or after ten quiet minutes.

<p align="center">
  <img src="docs/screenshots/wide-phone-open2.png" alt="Add plans from your phone: two QR codes, the first joined, the second opening http://pam.cal" width="80%">
</p>

### It looks after itself

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/wide-welcome.png" alt="Welcome to PamCal! Is this still right? with the date, the time, and Yes or Fix"></td>
    <td width="50%"><img src="docs/screenshots/wide-settings.png" alt="Settings: date and time, week start, holidays, looks, Coming up, how it hangs, brightness, night"></td>
  </tr>
  <tr>
    <td>After each boot it plays a short jingle once and asks whether the date is still right.</td>
    <td>Settings, in plain words, for the person it was given to.</td>
  </tr>
</table>

- **It keeps its own time.** The frame has no clock battery, so after a power cut it wakes up on the wrong day. PamCal remembers when it last knew the time and asks after every boot. After its own Restart it sets the clock by itself.
- **It rests at night.** Dim or screen off at night, and dim when left alone if you like; one touch wakes it.
- **It comes back after a crash**, with no Android dialog in front of it: a crash log, Android's own restart, a small watcher process, and a plain "Your plans are safe." screen if it ever crashes over and over.
- **It never says "frame" on screen.** To the person using it, it is a calendar.

## How it works

- **One Android app**, installed as the frame's Home app, with a single activity. Every screen (Settings, Use my phone, Set the date, the welcome) is a layer inside that one window, because a window switch flashes the glass black on this hardware.
- **Plain Android views** drawn on a `Canvas`, sized in real pixels for a 1920×1080 panel. No Compose, no WebView.
- **No libraries** beyond Kotlin's own and one QR code drawer (ZXing core). The web server for the phone page is written by hand on a `ServerSocket`, and the phone page is plain HTML, CSS and JavaScript.
- **A pure Kotlin core** (`core/`) with no Android in it: the month grid, holidays, repeats, the rule for fitting plans in a box, the typed-time patterns, the clock and the screen rest rules. Its tests run on the desktop in seconds.
- **Screenshot tests** render every screen in both hangs on the desktop with Android's real text and drawing code. They drew every picture on this page.
- **Plans in SQLite**, one transaction per write, so pulling the plug loses at most the write in progress.
- **Offline forever.** No analytics, no update check, no outside address anywhere in the app or the phone page.

## The hardware

A Pastigio FRAME156 photo frame: 15.6 inch 1920×1080 touch glass, a Rockchip RK3326, about 1 GB of RAM, Android 8.1 with root, a speaker, an accelerometer, Wi-Fi, and no working clock chip. Frameo, its photo app, is disabled, and PamCal takes its place. Details: [docs/hardware.md](docs/hardware.md).

Other Android photo frames and tablets can probably run it too, though it has only ever been tried on this one. Root, the screen size and the Android version are the things to check; [AGENTS.md](AGENTS.md) has the list.

## Build and install

You need a JDK 17 and the Android SDK.

```sh
./gradlew test               # desktop tests; they also redraw the pictures in docs/screenshots/
./gradlew assembleRelease    # app/build/outputs/apk/release/app-release.apk
adb -s <serial> install -r app/build/outputs/apk/release/app-release.apk
```

The full procedure, from a fresh frame to a calendar on the wall, with every change and its undo: [docs/setup-a-calendar.md](docs/setup-a-calendar.md). Build details: [docs/building.md](docs/building.md).

## Docs

| Doc | What it covers |
|---|---|
| [Setting up a calendar](docs/setup-a-calendar.md) | From a fresh frame to PamCal, and how to undo each step |
| [Building](docs/building.md) | JDK, modules, screenshots, versions, fonts |
| [Architecture](docs/architecture.md) | Rules, code layout, the one window, how it hangs, plans, phone calls, screen rest |
| [Design](docs/design.md) | Screens, colors, type, layout, words, typed-time patterns |
| [The hardware](docs/hardware.md) | The frame, and the facts that shape the app |
| [The clock and the welcome](docs/clock.md) | Keeping time with no clock chip and no internet; "Is this still right?" after each boot |
| [Use my phone](docs/phone-wifi.md) | The `PamCal` Wi-Fi and `http://pam.cal` |
| [Crash recovery](docs/crash-recovery.md) | Coming back by itself after a crash |
| [One window](docs/display-flash.md) | Why every screen lives in one window |
| [The start-up song](docs/startup-song.md) | The jingle, once per boot |
| [Brand and boot animation](docs/brand-and-boot.md) | The art, and the boot animation |
| [Screenshots](docs/screenshots/) | Every screen in both hangs, drawn by the tests |
| [AGENTS.md](AGENTS.md) | Making it yours: the name, the art, the birthday, other hardware |

All of it: [docs/](docs/README.md).

## Fonts

PamCal uses Fraunces and Figtree, both under the SIL Open Font License. Their licences ship inside the app, in [`app/src/main/assets/licenses/`](app/src/main/assets/licenses/).
