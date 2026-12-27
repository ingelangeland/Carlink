package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Magneten «lys, ikke dra» i musa (JoyMouseService): av er musa som før, og den gjelder bare på CarLinks egen side. */
class LightMouseTest {
    private val launcher = File(generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "launcher/src/main").isDirectory }, "launcher/src/main/java/no/carlink")
    private val src = File(launcher, "JoyMouseService.kt").readText().replace("\r\n", "\n")

    /**
     * Tas linjene for magneten bort, skal koden som flytter prikken og trykker, være ord for ord den som var der før (mus-uten-smart.txt).
     * Med magneten av er de borttatte tallene null. Endres musa med vilje, lages fila på nytt fra den nye koden.
     */
    @Test fun offIsTheMouseAsBefore() {
        var now = PARTS.joinToString("\n----\n") { (a, b) -> src.substring(src.indexOf(a).also { assertTrue("missing: $a", it >= 0) }, src.indexOf(b, src.indexOf(a)).also { assertTrue("missing: $b", it >= 0) }) }
        for ((a, b) in LIGHT) { assertTrue("missing: $a", a in now); now = now.replace(a, b) }
        assertEquals(javaClass.getResource("/mus-uten-smart.txt")!!.readText().replace("\r\n", "\n").trimEnd(), now.trimEnd())
        fun body(f: String) = src.substringAfter("private fun $f(").substringBefore("\n    }\n")
        assertTrue("off: no page", "if (!lightOn || currentPkg != packageName) return null" in body("lightPage"))
        assertTrue("no page: nothing else is done", "if (f == null) { if (lightTg != null) { light.reset(); lightTg = null }; return false }" in body("lightFrame"))
        assertTrue("no page: the press of today", "val f = lightTg?.found ?: return null" in body("lightPress"))
    }

    /** Av til eieren slår den på, og et lagret Glide eller Nearest («joyMagnet») leses ikke noe sted. */
    @Test fun offUntilChosen() {
        val menu = File(launcher, "SettingsPanel.kt").readText()
        for (f in listOf(src, menu)) { assertTrue("getBoolean(LightMagnet.KEY, false)" in f); assertFalse("getBoolean(LightMagnet.KEY, true)" in f) }
        assertEquals(emptyList<String>(), launcher.listFiles()!!.filter { it.name.endsWith(".kt") && "joyMagnet" in it.readText() }.map { it.name })
        assertTrue(LightMagnet.KEY != "joyMagnet")
        assertEquals("only the menu and the simulation change it", listOf("ReceiverActivity.kt", "SettingsPanel.kt"), launcher.listFiles()!!.filter { "putBoolean(LightMagnet.KEY" in it.readText() }.map { it.name }.sorted())
        assertTrue("the simulation only in demo mode", "if (DemoFeeder.active && i.hasExtra(\"lightmagnet\"))" in File(launcher, "ReceiverActivity.kt").readText())
    }

    /** Et trykk bedømmes 1,6 s senere: om magneten gjaldt, avgjøres da knappen gikk ned. */
    @Test fun tapsWithTheLightTeachNothing() {
        assertEquals("the only place that learns from taps", 1, Regex("tapResult\\(").findAll(src).count())
        assertTrue("if (TapRules.learns(v, lastTapLight)) learn?.tapResult(" in src); assertTrue("lastTapLight = lightHeld" in src.substringAfter("private fun judgeTap(").substringBefore("\n    }\n"))
    }

    @Test fun onlyOnCarLinksOwnPage() {
        fun b(l: Int, t: Int, r: Int, b: Int) = SnapLogic.Box(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat())
        val full = b(0, 0, 1920, 720); val button = listOf(b(100, 200, 300, 300)); val page = PagePlaces(7, button)
        fun found(vararg over: SnapLogic.Box, own: Int? = 7, area: SnapLogic.Box = full) = Places.find((over.map { a -> Places.Window(1, a) { emptyList() } } + Places.Window(7, area) { button }).asSequence(), own, page.takeIf { own == 7 })
        assertTrue(found().clear(500f, 500f)); assertFalse("another app", found(own = null).clear(500f, 500f)); assertFalse("no page on the screen", found(own = 3).clear(500f, 500f))
        assertFalse("a window on top, also beside it", found(b(600, 100, 1300, 600)).clear(100f, 100f)); assertFalse("the camera", found(full).clear(100f, 100f)); assertFalse("a small card", found(b(700, 0, 1200, 90)).clear(100f, 500f))
        assertTrue("the status bar", found(b(0, 0, 1920, 77)).clear(500f, 500f)); assertFalse("on the status bar", found(b(0, 0, 1920, 77)).clear(500f, 40f))
        val half = found(area = b(0, 0, 960, 720)); assertTrue(half.clear(500f, 500f)); assertFalse("the other app in split screen", half.clear(1000f, 500f))
    }

    private companion object {
        val PARTS = listOf("        val now = SystemClock.uptimeMillis()\n        motion.sample(" to "    /** Simuleringen: sett pekeren her",
            "    private val frame = object" to "    // ---- Magneten «lys, ikke dra»",
            "    private fun kick() {" to "    private val fade",
            "    /** Trykket treffer knappen som er valgt" to "    // Bom: nytt klikk",
            "    private fun choose(" to "    // ------------------------------------------------------------------ prikken")
        /** Alt magneten har lagt inn i den koden, og det som sto der før. */
        val LIGHT = listOf(
            "sx = downX - besideX; sy = downY - besideY" to "sx = downX; sy = downY",
            "            val lit = lightPress(now, ax, ay)\n            if (lit != null) snapTarget = lightTg?.mine?.getOrNull(lit.button)\n" to "",
            "if (lit != null) lit.x to lit.y else landOnButton(ax, ay)" to "landOnButton(ax, ay)",
            "            besideX = if (lit != null) px - lit.dotX else 0f; besideY = if (lit != null) py - lit.dotY else 0f; lightHeld = lit != null\n" to "",
            "cx = px - besideX; cy = py - besideY; placeDot()" to "cx = px; cy = py; placeDot()",
            "\n                if (held <= 650) lightTap()" to "",
            "        if (lightFrame(x, y)) return\n" to "", " || light.pending" to "")
    }
}
