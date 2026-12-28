package no.carlink

/**
 * De få linjene i bilskjermens systemlogg som forklarer en treg tilkobling (PLAN 2.14). Systemloggen rekker bare noen minutter
 * tilbake: 22. desember 2026 kunne tre av fire starter ikke forklares, fordi linjene var borte da loggen ble sendt.
 *
 * Personvern: teksten fra systemloggen kopieres aldri. Hver kjente linje blir til faste ord her, med bare korte tall (årsak, kode,
 * kanal) i tillegg. Nettnavn, MAC- og IP-adresser og enhetsnavn har dermed ingen vei inn, og en ukjent linje blir borte.
 * Rene funksjoner, testet i SystemLinesTest. Lesingen gjøres av StartLines i skjerm-appen.
 */
object SystemLines {
    const val MAX_LINES = 60
    const val MAX_BYTES = 8000

    /** Så mange av de nyeste linjene (alle tagger) leses. En start skriver ca. 4500 på 30 s (22. desember 22:40); hele loggen er ca. 11000. */
    const val READ_LINES = 8000

    /** Taggene som leses. De må aldri dempes ([LogQuiet.NEVER]). */
    val TAGS = listOf("wpa_supplicant", "DhcpClient", "HeadsetClientNativeInterface", "BluetoothManagerService", "WifiService")

    /**
     * Skriptet (kjøres med root): én kort lesing med lav prioritet. Antall linjer og ikke klokkeslett, for skjermens klokke hopper
     * ca. 2 min ved start. «times» skriver til slutt hvor mye prosessortid lesingen brukte.
     */
    fun script(): String = "nice -n 10 logcat -d -b main,system -v time -t $READ_LINES -s ${TAGS.joinToString(" ") { "$it:D" }}\necho $END\ntimes"
    private const val END = "SYSLINES-END"

    class Block(val text: String, val lines: Int)

    /** Svaret fra [script] som én blokk til CarLinks logg, eller null når loggen ikke lot seg lese. */
    fun block(out: String?, how: String, tookMs: Long): Block? {
        if (out == null || END !in out) return null
        val all = pick(out.substringBefore(END))
        // De nyeste beholdes: der er tilkoblingen
        val kept = ArrayDeque<String>()
        var bytes = HEAD_BYTES
        for (l in all.asReversed()) {
            bytes += INDENT.length + l.length + 1
            if (kept.size >= MAX_LINES - 1 || bytes > MAX_BYTES) break
            kept.addFirst(l)
        }
        val cpu = cpuMs(out.substringAfter(END))
        val head = "$how · ${kept.size} lines from the screen's own log" + (if (kept.size < all.size) " (${all.size - kept.size} older left out)" else "") +
            " · reading took $tookMs ms" + (cpu?.let { ", processor $it ms" } ?: "")
        return Block((listOf(head) + kept.map { INDENT + it }).joinToString("\n"), kept.size)
    }
    private const val INDENT = "    "
    private const val HEAD_BYTES = 200

    private val LINE = Regex("""^\d\d-\d\d (\d\d):(\d\d):(\d\d)\.(\d{3}) [VDIWEF]/([A-Za-z_]+) *\( *\d+\): (.*)$""")

    /** De kjente linjene med faste ord, i loggens rekkefølge. Like linjer rett etter hverandre slås sammen, og klokka som stilles tilbake vises. */
    fun pick(log: String): List<String> {
        val res = ArrayList<String>()
        var same = ""; var n = 0; var at = ""
        var before = -1L
        fun flush() { if (n > 0) res += "$at $same" + (if (n > 1) " (x$n)" else "") }
        for (raw in log.lineSequence()) {
            val m = LINE.find(raw.trimEnd()) ?: continue
            val (h, min, s, ms, tag, msg) = m.destructured
            val words = words(tag, msg) ?: continue
            val t = ((h.toLong() * 60 + min.toLong()) * 60 + s.toLong()) * 1000 + ms.toLong()
            val back = before - t
            before = t
            // Mer enn et halvt døgn «tilbake» er midnatt, ikke klokka
            val jumped = back in 2_000..43_200_000
            if (words == same && !jumped) { n++; continue }
            flush()
            if (jumped) res += "-- the screen's clock went back ${back / 1000} s here --"
            same = words; n = 1; at = "$h:$min:$s.$ms"
        }
        flush()
        return res
    }

    /** Faste ord for en kjent linje, null for alt annet. Bare korte tall hentes fra selve linjen. */
    fun words(tag: String, msg: String): String? = when (tag) {
        "wpa_supplicant" -> wifi(msg)
        "DhcpClient" -> when {
            msg.startsWith("Broadcasting DHCPDISCOVER") -> "address: discover sent"
            DHCP_REQUEST.containsMatchIn(msg) -> "address: request sent"
            else -> DHCP_ANSWER.find(msg)?.let { "address: ${it.groupValues[1].lowercase()} received" }
        }
        "HeadsetClientNativeInterface" -> BT_TRY.find(msg)?.let { "screen's Bluetooth to a phone: ${BT_STATES[it.groupValues[1].toInt()]}" }
        "BluetoothManagerService" -> BT_SAVED.find(msg)?.let { "screen's Bluetooth setting: ${if (it.groupValues[1] == "0") "off" else "on"}" }
            ?: BT_CHANGE.find(msg)?.let { "screen's Bluetooth now ${it.groupValues[1].lowercase().replace('_', ' ')}" }
        "WifiService" -> WIFI_SWITCH.find(msg)?.let { "Wi-Fi ${if (it.groupValues[1] == "true") "on" else "off"} asked by ${WHO[it.groupValues[2]] ?: "another app"}" }
        else -> null
    }

    private fun wifi(full: String): String? {
        val msg = full.replace(IFACE, "")
        EVENT.find(msg)?.let { e ->
            // Nettnavnet står i anførselstegn i noen av hendelsene: bort før tallene leses
            val rest = msg.substring(e.range.last + 1).replace(QUOTED, "")
            val facts = FACT.findAll(rest).map { it.value }.toList()
            return "Wi-Fi: ${e.groupValues[1]}" + (if (facts.isEmpty()) "" else facts.joinToString(" ", " "))
        }
        HANDSHAKE_IN.find(msg)?.let { return "Wi-Fi: handshake ${it.groupValues[1]}/4 received" }
        HANDSHAKE_OUT.find(msg)?.let { return "Wi-Fi: handshake ${it.groupValues[1]}/4 sent" }
        return when {
            msg.startsWith("Trying to associate with ") -> "Wi-Fi: asks to join" + (FREQ.find(msg)?.let { " (${it.groupValues[1]} MHz)" } ?: "")
            msg.startsWith("Trying to authenticate with ") -> "Wi-Fi: authenticates" + (FREQ.find(msg)?.let { " (${it.groupValues[1]} MHz)" } ?: "")
            msg.startsWith("Associated with ") -> "Wi-Fi: associated"
            msg.startsWith("WPA: Key negotiation completed") -> "Wi-Fi: handshake done"
            msg.startsWith("WPA: 4-Way Handshake failed") -> "Wi-Fi: handshake FAILED"
            else -> null
        }
    }

    private val IFACE = Regex("""^wlan\d: """)
    private val EVENT = Regex("""^CTRL-EVENT-(CONNECTED|DISCONNECTED|ASSOC-REJECT|AUTH-REJECT|SSID-TEMP-DISABLED|SSID-REENABLED|NETWORK-NOT-FOUND|SCAN-FAILED|TERMINATING)(?![A-Z-])""")
    private val QUOTED = Regex("""(["']).*\1""")
    private val FACT = Regex("""(?<= )(?:(?:reason|status_code|ret|retry|locally_generated|auth_failures|duration)=-?\d{1,4}|reason=(?:WRONG_KEY|CONN_FAILED|AUTH_FAILED))(?= |$)""")
    private val HANDSHAKE_IN = Regex("""^WPA: RX message ([1-4]) of 4-Way Handshake""")
    private val HANDSHAKE_OUT = Regex("""^WPA: Sending EAPOL-Key ([1-4])/4""")
    private val FREQ = Regex(""" freq=(\d{4}) MHz\)$""")
    private val DHCP_REQUEST = Regex("""^(?:Broadcasting|Unicasting) DHCPREQUEST""")
    private val DHCP_ANSWER = Regex("""^Received packet: \S+ (OFFER|ACK|NAK)\b""")
    private val BT_TRY = Regex("""^Device addr \S+ State ([0-4])$""")
    private val BT_STATES = listOf("not connected", "trying", "connected", "ready", "gives up")
    private val BT_SAVED = Regex("""^Bluetooth persisted state: ([0-2])$""")
    private val BT_CHANGE = Regex("""^MESSAGE_BLUETOOTH_STATE_CHANGE: [A-Z_]+ > (ON|TURNING_OFF|OFF)$""")
    private val WIFI_SWITCH = Regex("""^setWifiEnabled: (true|false) pid=\d+, uid=\d+, package=(\S+)$""")
    private val WHO = mapOf("no.carlink.launcher" to "CarLink", "com.android.shell" to "a root command", "android" to "Android",
        "com.android.settings" to "Settings", "com.android.systemui" to "the status bar")

    /** Prosessortiden fra «times» i skallet: andre linje er programmene det startet («0m0.05s 0m0.11s»). */
    internal fun cpuMs(times: String): Long? {
        val v = TIME.findAll(times).map { it.groupValues[1].toLong() * 60_000 + (it.groupValues[2].toDouble() * 1000).toLong() }.toList()
        return if (v.size >= 4) v[2] + v[3] else null
    }
    private val TIME = Regex("""(\d+)m(\d+(?:\.\d+)?)s""")
}
