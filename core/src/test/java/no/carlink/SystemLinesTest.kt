package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Linjene som tas vare på ved hver start (PLAN 2.14). Formen er fra bilskjermen, alle navn og adresser er oppdiktet. */
class SystemLinesTest {
    private val mac = "02:11:22:33:44:55"
    private fun l(time: String, tag: String, msg: String, lv: String = "I") = "12-22 $time $lv/$tag( 1257): $msg"

    private val start = listOf(
        "--------- beginning of main",
        l("22:38:36.812", "BluetoothManagerService", "Bluetooth persisted state: 1", "D"),
        l("22:38:36.836", "wpa_supplicant", "wlan0: CTRL-EVENT-DISCONNECTED bssid=$mac reason=3 locally_generated=1"),
        l("22:38:37.221", "WifiService", "setWifiEnabled: true pid=7839, uid=10086, package=no.carlink.launcher", "D"),
        l("22:40:33.479", "wpa_supplicant", "nl80211: Supported cipher 00-0f-ac:1", "D"),
        l("22:40:33.700", "HeadsetClientNativeInterface", "Device addr $mac State 1", "D"),
        l("22:40:33.701", "HeadsetClientNativeInterface", "com.example.other is uninstall", "D"),
        l("22:40:40.900", "wpa_supplicant", "wlan0: Trying to associate with SSID 'Kari sin mobil'"),
        l("22:40:41.000", "wpa_supplicant", "wlan0: Associated with $mac"),
        l("22:40:41.010", "wpa_supplicant", "wlan0: WPA: RX message 1 of 4-Way Handshake from $mac (ver=2)"),
        l("22:40:41.011", "wpa_supplicant", "wlan0: WPA: Sending EAPOL-Key 2/4"),
        l("22:40:41.020", "wpa_supplicant", "wlan0: WPA: Key negotiation completed with $mac [PTK=CCMP GTK=CCMP]"),
        l("22:40:41.021", "wpa_supplicant", "wlan0: CTRL-EVENT-CONNECTED - Connection to $mac completed [id=0 id_str=%7B%22configKey%22%3A%22Kari-sin-mobil%22%7D]"),
        l("22:40:41.100", "DhcpClient", "Broadcasting DHCPDISCOVER", "D"),
        l("22:40:41.120", "DhcpClient", "Received packet: $mac OFFER, ip /192.0.2.52, mask /255.255.255.0, DNS servers: /192.0.2.9 , gateways [/192.0.2.9] lease time 3600, domain hjemme.example", "D"),
        l("22:40:41.121", "DhcpClient", "Broadcasting DHCPREQUEST ciaddr=0.0.0.0 request=192.0.2.52 serverid=192.0.2.9", "D"),
        l("22:40:41.140", "DhcpClient", "Received packet: $mac ACK: your new IP /192.0.2.52, netmask /255.255.255.0, gateways [/192.0.2.9]", "D"),
        l("22:40:41.141", "DhcpClient", "Confirmed lease: IP address 192.0.2.52/24 Gateway 192.0.2.9", "D"),
    )

    @Test fun aWholeStartInFixedWords() {
        assertEquals(listOf(
            "22:38:36.812 screen's Bluetooth setting: on",
            "22:38:36.836 Wi-Fi: DISCONNECTED reason=3 locally_generated=1",
            "22:38:37.221 Wi-Fi on asked by CarLink",
            "22:40:33.700 screen's Bluetooth to a phone: trying",
            "22:40:40.900 Wi-Fi: asks to join",
            "22:40:41.000 Wi-Fi: associated",
            "22:40:41.010 Wi-Fi: handshake 1/4 received",
            "22:40:41.011 Wi-Fi: handshake 2/4 sent",
            "22:40:41.020 Wi-Fi: handshake done",
            "22:40:41.021 Wi-Fi: CONNECTED",
            "22:40:41.100 address: discover sent",
            "22:40:41.120 address: offer received",
            "22:40:41.121 address: request sent",
            "22:40:41.140 address: ack received",
        ), SystemLines.pick(start.joinToString("\n")))
    }

    @Test fun refusalsKeepTheirReason() {
        fun w(m: String) = SystemLines.words("wpa_supplicant", m)
        assertEquals("Wi-Fi: ASSOC-REJECT status_code=1", w("wlan0: CTRL-EVENT-ASSOC-REJECT bssid=$mac status_code=1"))
        assertEquals("Wi-Fi: SCAN-FAILED ret=-16 retry=1", w("wlan0: CTRL-EVENT-SCAN-FAILED ret=-16 retry=1"))
        assertEquals("Wi-Fi: SSID-TEMP-DISABLED auth_failures=1 duration=10 reason=WRONG_KEY",
            w("wlan0: CTRL-EVENT-SSID-TEMP-DISABLED id=0 ssid=\"Kari sin mobil\" auth_failures=1 duration=10 reason=WRONG_KEY"))
        assertEquals("Wi-Fi: asks to join (2437 MHz)", w("wlan0: Trying to associate with $mac (SSID='Kari sin mobil' freq=2437 MHz)"))
        assertEquals("screen's Bluetooth to a phone: gives up", SystemLines.words("HeadsetClientNativeInterface", "Device addr $mac State 4"))
        assertEquals("address: nak received", SystemLines.words("DhcpClient", "Received packet: $mac NAK, reason (none)"))
        assertNull(w("wlan0: CTRL-EVENT-REGDOM-CHANGE init=USER type=COUNTRY alpha2=NO"))
    }

    /** Personvern: navn, adresser, passord og numre legges inn overalt i linjene – ingenting av det kommer med. */
    @Test fun nothingPrivateGetsThrough() {
        val secrets = listOf("Kari sin mobil", "KARI", mac, mac.uppercase(), "192.0.2.52", "2001:db8::17", "hemmelig-passord", "+4799999999", "99999999", "Ola Nordmann")
        val lines = ArrayList<String>()
        for (s in secrets) {
            for (m in listOf("wlan0: Trying to associate with SSID '$s'", "wlan0: Trying to associate with $s (SSID='$s' freq=2437 MHz)",
                "wlan0: Trying to authenticate with $s (SSID='$s' freq=2437 MHz)", "wlan0: Associated with $s", "wlan0: CTRL-EVENT-CONNECTED - Connection to $s completed [id=0 id_str=$s]",
                "wlan0: CTRL-EVENT-DISCONNECTED bssid=$s reason=3", "wlan0: CTRL-EVENT-SSID-TEMP-DISABLED id=0 ssid=\"$s\" auth_failures=1 reason=$s",
                "wlan0: CTRL-EVENT-SSID-TEMP-DISABLED id=0 ssid=\"a reason=$s b\" reason=CONN_FAILED", "wlan0: CTRL-EVENT-ASSOC-REJECT bssid=$s status_code=$s",
                "wlan0: WPA: 4-Way Handshake failed - pre-shared key may be incorrect $s", "wlan0: WPA: RX message 1 of 4-Way Handshake from $s", "psk=$s", s)) lines += l("10:00:00.000", "wpa_supplicant", m)
            for (m in listOf("Received packet: $s ACK: your new IP /$s, domain $s", "Broadcasting DHCPREQUEST ciaddr=$s", "Confirmed lease: $s")) lines += l("10:00:00.000", "DhcpClient", m)
            for (m in listOf("Device addr $s State 1", "Device name $s State 1", "$s is uninstall")) lines += l("10:00:00.000", "HeadsetClientNativeInterface", m)
            for (m in listOf("Bluetooth persisted state: $s", "Stored Bluetooth name: $s", "Bluetooth Adapter name changed to $s")) lines += l("10:00:00.000", "BluetoothManagerService", m)
            lines += l("10:00:00.000", "WifiService", "setWifiEnabled: true pid=1, uid=2, package=$s")
            lines += l("10:00:00.000", "SomethingElse", s)
        }
        val out = SystemLines.pick(lines.joinToString("\n")).joinToString("\n")
        assertTrue("known lines are still there", "handshake 1/4 received" in out && "Wi-Fi: associated" in out)
        for (s in secrets) assertFalse("«$s» in:\n$out", out.contains(s, ignoreCase = true))
        val allowed = Regex("""\d\d:\d\d:\d\d\.\d{3} [A-Za-z' :,/()_=0-9-]+""")
        for (o in out.lines()) {
            assertTrue(o, allowed.matches(o))
            assertFalse("long number: $o", Regex("\\d{5,}").containsMatchIn(o))
            assertFalse("address: $o", Regex("[0-9a-f]{2}(:[0-9a-f]{2}){3,}|\\d+\\.\\d+\\.\\d+").containsMatchIn(o.drop(13)))
        }
    }

    @Test fun repeatsAreMergedAndTheClockGoingBackIsShown() {
        val s = listOf(l("22:40:31.000", "WifiService", "setWifiEnabled: false pid=1, uid=1000, package=android", "D"),
            l("22:38:37.000", "wpa_supplicant", "wlan0: CTRL-EVENT-SCAN-FAILED ret=-16"), l("22:38:38.000", "wpa_supplicant", "wlan0: CTRL-EVENT-SCAN-FAILED ret=-16"))
        assertEquals(listOf("22:40:31.000 Wi-Fi off asked by Android", "-- the screen's clock went back 114 s here --",
            "22:38:37.000 Wi-Fi: SCAN-FAILED ret=-16 (x2)"), SystemLines.pick(s.joinToString("\n")))
        // Midnatt er ikke et klokkehopp
        val night = listOf(l("23:59:59.000", "DhcpClient", "Broadcasting DHCPDISCOVER"), l("00:00:01.000", "DhcpClient", "Broadcasting DHCPREQUEST"))
        assertEquals(2, SystemLines.pick(night.joinToString("\n")).size)
    }

    @Test fun theBlockNeverGrowsPastTheLimit() {
        val many = (0 until 5000).joinToString("\n") { i ->
            l("%02d:%02d:%02d.000".format(10 + i / 3600, i / 60 % 60, i % 60), "wpa_supplicant", "wlan0: CTRL-EVENT-SSID-TEMP-DISABLED id=0 ssid=\"x\" auth_failures=${i % 9000} duration=1000 reason=CONN_FAILED") }
        val b = SystemLines.block("$many\nSYSLINES-END\n0m0.01s 0m0.02s\n0m0.05s 0m0.11s\n", "connected", 420)!!
        assertTrue("${b.text.lines().size} lines", b.text.lines().size <= SystemLines.MAX_LINES)
        assertTrue("${b.text.length} bytes", b.text.toByteArray().size <= SystemLines.MAX_BYTES)
        assertTrue("the newest are kept", "auth_failures=4999" in b.text.lines().last())
        assertTrue(b.text.lines().first(), b.text.startsWith("connected · 59 lines from the screen's own log (4941 older left out) · reading took 420 ms, processor 160 ms"))
    }

    @Test fun aFailedReadingIsNotAnEmptyOne() {
        assertNull(SystemLines.block(null, "connected", 1))
        assertNull(SystemLines.block("su: failed to exec", "connected", 1))
        val empty = SystemLines.block("current_uid 0\nSYSLINES-END\n", "connected", 300)
        assertNotNull(empty)
        assertEquals("connected · 0 lines from the screen's own log · reading took 300 ms", empty!!.text)
    }

    @Test fun oneShortReadingAndNeverAQuietTag() {
        val s = SystemLines.script().lines().first()
        assertTrue(s, s.startsWith("nice -n 10 logcat -d ") && " -t 8000 -s wpa_supplicant:D " in s)
        for (t in SystemLines.TAGS) { assertTrue(t, t in LogQuiet.NEVER); assertFalse(t, t in LogQuiet.TAGS) }
    }
}
