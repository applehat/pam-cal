package com.pamcal.net

/** The words and codes the connect screen shows, worked out without Android so they can be tested. */
object WifiText {

    /**
     * The first QR: the standard Wi‑Fi join text, `WIFI:T:WPA;S:<name>;P:<password>;;`, or for an
     * open network (no password) `WIFI:T:nopass;S:<name>;;`, with \ ; , : " escaped.
     */
    fun joinQr(ssid: String, password: String): String =
        if (password.isEmpty()) "WIFI:T:nopass;S:${escape(ssid)};;"
        else "WIFI:T:WPA;S:${escape(ssid)};P:${escape(password)};;"

    /** The numeric address of the page: the local-only hotspot's only way in, and pam.cal's fallback. */
    fun pageUrl(address: String, port: Int = HttpServer.PORT): String = "http://$address:$port"

    /** The PamCal network's own address for the page, the second QR and the big typed address. */
    const val NAMED_URL = "http://${Captive.NAME}"

    /** The password in groups of four, as the mock shows it: "990d 2f42 4fe2". */
    fun grouped(password: String): String = password.chunked(4).joinToString(" ")

    private fun escape(s: String): String {
        val sb = StringBuilder()
        for (c in s) {
            if (c == '\\' || c == ';' || c == ',' || c == ':' || c == '"') sb.append('\\')
            sb.append(c)
        }
        return sb.toString()
    }
}

/** Reads /proc/net/arp, which apps may still read on Android 8.1 (docs/hardware.md). */
object ArpTable {

    /**
     * Addresses of neighbours on [device] whose entry is complete (flag 0x2) and has a real
     * hardware address. With [device] null, any device but lo. With [subnet] (as "192.168.43."),
     * only addresses that start with it.
     *
     * ```
     * IP address       HW type     Flags       HW address            Mask     Device
     * 192.168.43.57    0x1         0x2         3a:1c:42:9e:10:77     *        wlan0
     * ```
     */
    fun neighbours(text: String, device: String?, subnet: String? = null): List<String> {
        val out = ArrayList<String>()
        for (line in text.lineSequence().drop(1)) {
            val f = line.trim().split(Regex("\\s+"))
            if (f.size < 6) continue
            val flags = f[2].removePrefix("0x").toIntOrNull(16) ?: continue
            if (flags and 0x2 == 0) continue
            if (f[3] == "00:00:00:00:00:00") continue
            val dev = f[5]
            if (if (device != null) dev != device else dev == "lo") continue
            // An entry left over from before the hotspot (the old router) is not a phone on it.
            if (subnet != null && !f[0].startsWith(subnet)) continue
            out.add(f[0])
        }
        return out
    }
}
