# Use my phone: the PamCal Wi-Fi

Use my phone lets someone add plans from a phone with no internet anywhere. The calendar starts an open network named `PamCal`, with no password, at `192.168.43.1`, and answers every web address on it with its own phone page.

## How it works

- **Root tethering.** `net/NamedWifi.kt` runs `RootWifiMain` (a plain Java `main` in the app's own APK) as the system user: `su 1000 -c "CLASSPATH=<apk> app_process /system/bin com.pamcal.net.RootWifiMain up PamCal"`. It stores an open soft-AP config, starts tethering with `ConnectivityManager.startTethering`, waits for the access point, then puts back the soft-AP config it found. It must run as uid 1000 with the calling package `android`; Android refuses the AP config to root. The network is up in about a second and a half.
- **Firewall, only while it is open.** A nat chain `pamcal_pre` on `wlan0` sends TCP 80 to 8080 and UDP 53 to 8053. A filter chain `pamcal_fwd` drops all forwarding, so a phone on PamCal can never reach anything through the calendar.
- **DNS.** `DnsServer` (in `net/Captive.kt`) answers every A query with `192.168.43.1`, so `pam.cal` and every other name is the calendar.
- **The sign-in page.** Any HTTP request for another host gets `302` to `http://pam.cal/`. Phones' connectivity checks see that and decide the network needs a sign-in: an iPhone opens its sign-in sheet by itself, and Android offers "Sign in to Wi-Fi network", which opens on the Wi-Fi even when mobile data is on. That matters, because an Android phone with mobile data on sends a typed address over mobile data, where it goes nowhere.
- **Closing.** Done, or ten minutes with no request, closes it. The phone page sends `GET /api/ping` about once a minute while it is on screen, so the network stays up while someone is using it. Redirects and connectivity checks do not count as use.
- **Fallback.** If root tethering fails, the screen falls back to `startLocalOnlyHotspot()` and shows its generated `AndroidShare_NNNN` name and password. `net/Hotspot.kt` holds every hotspot reservation for the life of the process, because on Android 8.1 a reservation that is garbage collected stops the current hotspot.

The screen shows two QR codes, `WIFI:T:nopass;S:PamCal;;` and `http://pam.cal`, with `http://192.168.43.1:8080` small underneath for phones that cannot look up `pam.cal` (a named Private DNS provider, or forced DNS over HTTPS).

## Clean-up

`NamedWifi.down` stops tethering, removes the chains and turns Wi-Fi off, on Done, on the ten-minute close, on failure, and when the calendar leaves the glass. A marker file, `files/named-wifi-up`, is written before anything starts and removed after `down`. If PamCal starts and finds it (after a crash or a kill), it takes everything down first.

## Wi-Fi is the calendar's own, or off

PamCal turns Wi-Fi off when it starts, and the radio ends off whenever Use my phone closes. The calendar never joins a home network and keeps no home password. Nothing depends on the network for the time ([clock.md](clock.md)).

## Using it

1. On the calendar, tap Use my phone.
2. Point the phone's camera at the first square and join `PamCal`. There is no password.
3. An iPhone opens the calendar by itself. On Android, tap "Sign in to Wi-Fi network", or scan the second square, or type `http://pam.cal`.
4. Add plans. They appear on the calendar at once. Tap Done.

To work on the phone page without a frame, see [`tools/phone-dev/`](../tools/phone-dev/README.md).
