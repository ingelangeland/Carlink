package no.carlink

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow

/** Fargen bak undersidene i menyen mot høyre. */
class MenuLightTest {
    private val names = listOf("Music", "Navigation", "Joystick", "Screen", "Connection", "Permissions", "Updates", "Android settings")
    private val table = listOf("3D081F 200854", "291B06 241902", "062848 022924", "220957 081F55", "032C28 07224D", "310C08 200645", "032E0A 03282B", "1D2736 11233E")
    private fun ch(c: Int, i: Int) = c shr (16 - 8 * i) and 0xFF
    private fun lin(v: Double) = if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    private fun lum(c: Int) = 0.2126 * lin(ch(c, 0) / 255.0) + 0.7152 * lin(ch(c, 1) / 255.0) + 0.0722 * lin(ch(c, 2) / 255.0)

    @Test fun everyPageHasItsPair() {
        names.forEachIndexed { g, n -> val (l, r) = MenuLight.of(g)!!; assertEquals(n, table[g], "%06X %06X".format(l, r)) }
        assertNull(MenuLight.of(8)); assertNull(MenuLight.of(-1)); assertNull(MenuLight.picture(8))
    }

    /** Punkt for punkt som oppskriften, i full størrelse, bortsett fra støyen (under ett trinn). */
    @Test fun followsTheRecipe() {
        for (g in names.indices) {
            val (l, r) = MenuLight.of(g)!!; val p = MenuLight.picture(g)!!
            for (y in 0 until MenuLight.H step 3) for (x in 0 until MenuLight.W step 3) for (i in 0..2) {
                val px = x * 2 + 0.5; val py = y * 2 + 0.5
                val a = exp(-2.2 * (((px + 60) / 980).pow(2) + ((py - 560) / 620).pow(2))); val b = exp(-2.2 * (((px - 1980) / 1050).pow(2) + ((py - 60) / 620).pow(2)))
                val v = 1 - (1 - ch(l, i) / 255.0 * a) * (1 - ch(r, i) / 255.0 * b)
                assertTrue("${names[g]} $x,$y: ${ch(p[y * MenuLight.W + x], i)} mot ${v * 255}", abs(ch(p[y * MenuLight.W + x], i) - v * 255) <= 1.5)
            }
        }
    }

    /** Ingen striper: snittet i ruter på 12 × 12 punkter på skjermen er innenfor 0,45 trinn av det jevne lyset, og bildet er det samme hver gang. */
    @Test fun noStripes() {
        for (g in names.indices) {
            val (l, r) = MenuLight.of(g)!!; val p = MenuLight.picture(g)!!; assertArrayEquals(p, MenuLight.picture(g))
            for (by in 0 until 60) for (bx in 0 until 160) for (i in 0..2) {
                var got = 0.0; var want = 0.0
                for (y in by * 6 until by * 6 + 6) for (x in bx * 6 until bx * 6 + 6) {
                    got += ch(p[y * MenuLight.W + x], i)
                    val a = exp(-2.2 * (((x * 2 + 61.0) / 980).pow(2) + ((y * 2 - 559.0) / 620).pow(2))); val b = exp(-2.2 * (((x * 2 - 1979.0) / 1050).pow(2) + ((y * 2 - 59.0) / 620).pow(2)))
                    want += 255 * (1 - (1 - ch(l, i) / 255.0 * a) * (1 - ch(r, i) / 255.0 * b))
                }
                if (want / 36 > 1) assertTrue("${names[g]} rute $bx,$by: ${got / 36} mot ${want / 36}", abs(got - want) / 36 < 0.45)
            }
        }
    }

    /** Laveste kontrast fra den ferdige fargen: verdiene i den smale kolonnen (#8F949E) og alt annet av liten tekst. */
    @Test fun smallTextIsReadable() {
        var narrow = 99.0; var rest = 99.0; var brightest = 0.0
        for (g in names.indices) MenuLight.picture(g)!!.forEachIndexed { i, c ->
            val x = i % MenuLight.W * 2; val y = i / MenuLight.W * 2; val l = lum(c)
            brightest = maxOf(brightest, l)
            if (y in 112..704 && x in 36..436) narrow = minOf(narrow, (lum(0x8F949E) + 0.05) / (l + 0.05))
            rest = minOf(rest, (lum(0xB4B7BC) + 0.05) / (l + 0.05))
        }
        println("MAAL laveste kontrast: verdier i den smale kolonnen %.2f, navnene som ikke er valgt %.2f, lyseste punkt %.4f".format(narrow, rest, brightest))
        assertTrue("$narrow", narrow >= 4.5); assertTrue("$rest", rest >= 6.5); assertTrue("$brightest", brightest < 0.03)
    }

    // ---- hva som vises når
    private fun open(s: MenuShade<String>, g: Int) { s.want(g, false); s.came(g, "$g", true); s.tone(1f); s.settled() }

    @Test fun blackUntilItIsReady() {
        val s = MenuShade<String>()
        assertTrue(s.want(2, false)); assertNull(s.now); assertFalse("spurt om én gang", s.want(2, false))
        assertTrue(s.came(2, "2", true)); assertTrue(s.toning); assertEquals("ikke noe hopp når det kommer", 0f, s.newAlpha(0.7f, 1f), 0f)
        s.tone(0.5f); assertEquals(0.5f, s.newAlpha(1f, 1f), 0f)
        s.tone(1f); assertFalse(s.toning); assertEquals(1f, s.newAlpha(1f, 1f), 0f); assertEquals("og på nivåene under", 1f, s.newAlpha(3f, 1f), 0f)
        assertEquals("borte på startbildet", 0f, s.newAlpha(0f, 1f), 0f); assertEquals(0.4f, s.newAlpha(0.4f, 1f), 0f)
    }

    @Test fun fromOneColourToAnother() {
        val s = MenuShade<String>(); open(s, 2)
        assertTrue(s.want(5, true)); assertEquals("den gamle står til den nye er klar", "2", s.now); assertEquals(1f, s.newAlpha(1f, 0.5f), 0f)
        s.came(5, "5", true); assertEquals("2", s.before); assertEquals(1f, s.oldAlpha(1f, 0.5f), 0f); assertEquals(0f, s.newAlpha(1f, 0.5f), 0f)
        s.tone(1f); assertEquals("følger glidningen", 0.5f, s.newAlpha(1f, 0.5f), 0f); assertEquals("aldri mørkere midt i", 1f, s.oldAlpha(1f, 0.5f), 0f)
        s.settled(); assertNull("ett bilde i ro", s.before); assertEquals("5", s.now); assertEquals(1f, s.newAlpha(1f, 0f), 0f)
    }

    /** Hele tiden akkurat så mye farge som dybden sier, delt mellom de to. */
    @Test fun theTwoTogetherAreEven() {
        val s = MenuShade<String>(); open(s, 2); s.want(5, true); s.came(5, "5", true); s.tone(0.6f)
        for (d in 1..10) for (a in 0..10) { val n = s.newAlpha(d / 10f, a / 10f); val o = s.oldAlpha(d / 10f, a / 10f); assertEquals(d / 10f, n + o * (1 - n), 0.001f) }
    }

    @Test fun lateAndInterrupted() {
        val s = MenuShade<String>(); open(s, 2)
        s.want(5, true); s.want(3, true); assertFalse("for sent: en annen er valgt", s.came(5, "5", true)); assertEquals("2", s.now)
        assertTrue(s.came(3, "3", true)); s.tone(0.3f)
        s.want(6, true); assertNull("en toning midt i gjøres ferdig", s.before); assertFalse(s.toning); assertEquals("3", s.now)
        s.want(3, true); assertFalse(s.came(6, "6", true)); assertEquals("tilbake til den som vises", "3", s.now)
        assertTrue("og den andre en gang til", s.want(6, true))
        s.clear(); assertFalse("menyen lukket mens det regnes", s.came(6, "6", true)); assertNull(s.now)
    }

    @Test fun fromTheFirstPageTheOldColourIsNeverSeen() {
        val s = MenuShade<String>(); open(s, 2)
        assertFalse("den samme igjen: klar med en gang", s.want(2, false)); assertNotNull(s.now)
        assertTrue(s.want(4, false)); assertNull(s.now); s.came(4, "4", false); assertNull(s.before); assertEquals("uten animasjoner rett på", 1f, s.newAlpha(1f, 1f), 0f)
    }

    @Test fun closedMidwayNothingIsKept() {
        val s = MenuShade<String>(); open(s, 2); s.want(5, true); s.came(5, "5", true); s.tone(0.4f); s.settled(); assertNotNull("ennå på vei", s.before)
        s.clear(); assertNull(s.now); assertNull(s.before); assertEquals(-1, s.wanted); assertTrue(s.want(5, false))
    }
}
