# The hardware

PamCal runs on a Pastigio FRAME156, a 15.6 inch photo frame sold with the Frameo app. This page is what the frame has and lacks, and the facts about it that shape the app. The changes made to it are in [setup-a-calendar.md](setup-a-calendar.md).

| | |
|---|---|
| SoC | Rockchip RK3326, about 974 MB of RAM |
| Android | 8.1, API 27, armeabi-v7a, user build |
| Glass | 1920×1080, 60 Hz, touch. Hung tall it is 1080×1920. About 13.6" × 7.6", near 141 pixels per inch. |
| Root | `su` answers with no prompt. SELinux is permissive. |
| Wi-Fi | `rk915` chip on `wlan0`. `hostapd`, `dnsmasq` and `iptables` are present. |
| Other | A speaker, an accelerometer, the AOSP keyboard. No working clock chip. |

Android reports a density of 170 and a nonsense dpi; ignore both. The pixels are square, and the app lays out in device pixels.

## Connecting to it

- Use a USB-A to USB-C data cable and the frame's own 12V barrel plug. USB-C to USB-C does not enumerate. After a reboot, USB often stays missing until the cable is replugged at the frame.
- ADB is turned on in Frameo: Settings, About, Beta Program on, then ADB Access on.
- Name the frame in every command (`adb -s <serial>`) if another device may be attached.
- PowerShell mangles `$`, `|` and `&` inside `adb shell` strings. For anything longer than one command, push an LF-only script to `/data/local/tmp` and run it with `su -c`. There is no `/tmp`.

## Facts that shape the app

- **No working clock.** The board lists an `hym8563` RTC, but it does not answer on the bus, so there is no `/dev/rtc0`. After every power loss Android starts the clock at its floor: the modification time of the `/system` directory. Writing to `/system` moves that floor. With Wi-Fi off nothing corrects it, so PamCal keeps its own idea of the time ([clock.md](clock.md)).
- **The keyboard.** AOSP LatinIME is the only keyboard and works. In the wide hang it covers about 40% of the glass, so the write sheet sits above it. Its mic key does nothing.
- **Hotspot.** Both `WifiManager.startLocalOnlyHotspot()` (no root; a random `AndroidShare_NNNN` name and WPA2 password) and root tethering (a name of the app's choosing) bring up an access point on `wlan0` at `192.168.43.1`. The Wi-Fi client is off while it is up. Phones that join show in `/proc/net/arp`, which an app can read on 8.1.
- **The screen light.** The panel is a `pwm-backlight` with 256 linear levels at `/sys/class/backlight/backlight/`. Writing `brightness` 0 as root switches the light off; Android's own floor for a window's brightness is 10.
- **No sleep.** `com.android.systemui` and `com.android.launcher3` are disabled on arrival: no status bar, no notification shade, no Back or Home button. The power key is the only wake source, so the app never lets Android sleep; it only dims or switches off the light.
- **Window switches flash.** Destroying one window's surface and showing another's flashes the glass black, below anything Android can see ([display-flash.md](display-flash.md)). A full-screen frame takes 90 to 150 ms to draw, so the app does not fade or slide.
- **Crash dialogs and watchdogs.** Android's own crash handler puts up a dialog on the first crash, and `hide_error_dialogs` is not read by this firmware. The kernel has no hardware watchdog driver; Android's `system_server` watchdog is active ([crash-recovery.md](crash-recovery.md)).
- **The boot splash.** The first "Welcome" bitmap lives in the Rockchip resource partition with the kernel's device tree. Do not rewrite that partition.
