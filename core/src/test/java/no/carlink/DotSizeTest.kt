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

    /** Det røde tallet når lengst ut (øverst i hjørnet). Med full vekst når det verken naboens ikon eller kanten av skjermen (44 dp over midten). */
    @Test fun neverOverTheNeighbour() {
        for (s in IconSize.entries) {
            val out = s.dp(IconSize.SMALL) / 2f * (1 + s.grow); val neighbour = IconSize.STEP - s.dp(IconSize.SMALL) * 0.51f / 2
            assertTrue("$s $out $neighbour", out < neighbour); assertTrue("$s $out", out < 44f); assertTrue(s.dp(IconSize.SMALL) < IconSize.STEP)
        }
    }
}
