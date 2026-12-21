package no.carlink

/**
 * Det raske søket etter telefonens hotspot (root, wpa_cli, bare hotspotens kanaler). Testversjon til bil-økta 22. desember 2026:
 * tre korte søk rett etter hverandre i samme skript i stedet for ett på 0,8 s og så en pause på 1–2 s, og det stopper i det øyeblikket
 * hotspoten er sett – eller når Android alt er i gang med å koble til. Da oppdages den innen ~0,5 s etter at den kom.
 */
object WifiSearch {
    const val ROUNDS = 3

    /** [ssid] er skrevet av noen andre (navnet på hotspoten): alltid i enkle anførselstegn, så det aldri kan bli en kommando. */
    fun script(freqs: List<Int>, ssid: String?): String {
        val name = quote(ssid.orEmpty())
        return "n=0\nwhile [ \$n -lt $ROUNDS ]; do n=\$((n+1))\n" +
            "wpa_cli -i wlan0 scan freq=${freqs.joinToString(",")} >/dev/null 2>&1\nsleep 0.45\n" +
            "r=\$(wpa_cli -i wlan0 scan_results 2>&1)\n" +
            (if (ssid.isNullOrEmpty()) "" else "printf '%s\\n' \"\$r\" | cut -f5 | grep -qxF -- $name && break\n") +
            "wpa_cli -i wlan0 status 2>/dev/null | grep -qE '^wpa_state=(ASSOCIATING|ASSOCIATED|4WAY_HANDSHAKE|GROUP_HANDSHAKE|COMPLETED)' && break\n" +
            "done\necho RESULTS\nprintf '%s\\n' \"\$r\""
    }

    fun quote(s: String) = "'" + s.replace("'", "'\\''") + "'"
}
