package no.carlink

import org.junit.Assert.*
import org.junit.Test

/** Størrelsen på musepekeren og på ikonene på hjemmeskjermen (PLAN 2.32 og 2.33). */
class DotSizeTest {
    @Test fun storedNamesKeepTheirPlace() {
        assertEquals(listOf("NORMAL", "LARGE", "XLARGE", "OFF"), DotSize.entries.map { it.name })
        assertEquals(listOf("Small", "Medium", "Large", "Off"), DotSize.entries.map { it.label })
        for (s in listOf(null, "", "NORMAL", "SOMETHING NEWER")) assertEquals("Small", DotSize.read(s).label)
        assertEquals("Large", DotSize.read("XLARGE").label)
    }

    /** Small = prikken utenfor knapper før, Large = over dem (1,4 ganger), Medium midt imellom. */
    @Test fun fromTheOldRestToTheOldHover() {
        assertEquals(1f, DotSize.NORMAL.part); assertEquals(1.4f, DotSize.XLARGE.part)
        assertEquals((DotSize.NORMAL.part + DotSize.XLARGE.part) / 2, DotSize.LARGE.part, 0.001f)
    }

    @Test fun theLittleDotOnlyForTheLargerOnes() = assertEquals(listOf(false, true, true, false), DotSize.entries.map { it.slimOverIcons })

    /** Small (og joystick-prikken når valget er Off) er helt fylt, også over knapper. */
    @Test fun theSmallestIsTheSameEverywhere() = assertEquals(listOf(false, true, true, false), DotSize.entries.map { it.coreOverButtons })

    @Test fun iconSizes() {
        assertEquals("iconSize", IconSize.KEY)
        assertEquals(listOf(44, 51, 57), IconSize.entries.map { it.dp(IconSize.SMALL) }); assertEquals(listOf(52, 60, 68), IconSize.entries.map { it.dp(IconSize.APPS) })
        for (s in listOf(-1, 0, 3, 99)) assertEquals(IconSize.NORMAL, IconSize.read(s))
        assertEquals(IconSize.XLARGE, IconSize.read(2))
    }

    /** De runde: Normal er som før, de får plass ved siden av hverandre og i toppstripen, og størrelsen er lagret for seg. */
    @Test fun roundButtons() {
        assertEquals(44 to 52, IconSize.NORMAL.dp(IconSize.SMALL, false) to IconSize.NORMAL.dp(IconSize.APPS, false))
        assertEquals(listOf(44, 48, 53), IconSize.entries.map { it.dp(IconSize.SMALL, false) })
        for (s in IconSize.entries) assertTrue("$s", IconSize.STEP - s.dp(IconSize.SMALL, false) >= 5)
        assertEquals("iconSize", IconSize.key(true)); assertEquals("roundIconSize", IconSize.key(false))
    }

    /** Under musa blir alle like store, og godt større enn prikken (bil-økt 3: på Normal og Large syntes veksten nesten ikke). */
    @Test fun growsWellOutsideTheDot() {
        val big = IconSize.entries.map { it.dp(IconSize.SMALL) * 0.51f * (1 + it.grow) }
        assertTrue("$big", big.all { it > DotSize.DP * 1.6f }); assertTrue("$big", big.max() - big.min() < 1f)
    }

    /** Det røde tallet når lengst ut (øverst i hjørnet). Med full vekst når det verken naboens ikon eller kanten av skjermen (44 dp over midten). */
    @Test fun neverOverTheNeighbour() {
        for (s in IconSize.entries) {
            val out = s.dp(IconSize.SMALL) / 2f * (1 + s.grow); val neighbour = IconSize.STEP - s.dp(IconSize.SMALL) * 0.51f / 2
            assertTrue("$s $out $neighbour", out < neighbour); assertTrue("$s $out", out < 44f); assertTrue(s.dp(IconSize.SMALL) < IconSize.STEP)
        }
    }
}
