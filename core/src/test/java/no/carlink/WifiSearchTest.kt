package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Skriptet kjøres på ordentlig i et skall, med en falsk wpa_cli som teller søkene. */
class WifiSearchTest {
    private fun run(ssid: String, results: String, state: String = "SCANNING"): Pair<Int, String> {
        val dir = File.createTempFile("wifi", "").apply { delete(); mkdirs() }
        try {
            File(dir, "results").writeText(results); File(dir, "state").writeText("wpa_state=$state\n")
            val d = dir.absolutePath.replace('\\', '/')
            val fake = "wpa_cli() { case \"\$3\" in scan) echo x >> '$d/scans';; scan_results) cat '$d/results';; status) cat '$d/state';; esac; }\nsleep() { :; }\n"
            val p = runCatching { ProcessBuilder("sh").redirectErrorStream(true).start() }.getOrNull()
            assumeTrue("needs a shell", p != null)
            p!!.outputStream.bufferedWriter().use { it.write(fake + WifiSearch.script(listOf(2412, 2437), ssid) + "\nexit\n") }
            val out = p.inputStream.bufferedReader().readText(); p.waitFor()
            return File(dir, "scans").readLines().size to out.substringAfter("RESULTS", "missing").trim()
        } finally { dir.deleteRecursively() }
    }
    private val head = "bssid / frequency / signal level / flags / ssid\n"

    @Test fun stopsAtOnceWhenTheHotspotIsSeen() {
        val line = "02:00:00:00:00:01\t2412\t-40\t[WPA2-PSK-CCMP][ESS]\tMy phone"
        val (scans, out) = run("My phone", head + line + "\n")
        assertEquals(1, scans); assertTrue(line in out)
    }

    @Test fun keepsLookingWhileItIsNotThere() {
        // Et annet nett med et navn som ligner, er ikke hotspoten
        val (scans, _) = run("My phone", head + "02:00:00:00:00:02\t2412\t-40\t[ESS]\tMy phone 2\n")
        assertEquals(WifiSearch.ROUNDS, scans)
    }

    @Test fun doesNotDisturbAJoinInProgress() = assertEquals(1, run("My phone", head, "ASSOCIATING").first)

    @Test fun aNameCanNeverBecomeACommand() {
        val evil = "a'; echo HACKED; '"
        val (scans, out) = run(evil, head)
        assertEquals(WifiSearch.ROUNDS, scans); assertFalse("HACKED" in out.lines())
        assertEquals("'it'\\''s'", WifiSearch.quote("it's"))
    }
}
