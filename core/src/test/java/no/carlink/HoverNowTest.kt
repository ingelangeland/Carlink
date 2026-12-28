package no.carlink

import org.junit.Assert.*
import org.junit.Test

/** Den lille prikken over ikonene på hjemmeskjermen: liten bare der, og aldri liggende igjen. */
class HoverNowTest {
    private class Thing(val small: Boolean) { var under = false }
    private val icon = Thing(true); private val other = Thing(true); private val button = Thing(false)
    private var small = false; private var told = 0
    private val h = HoverNow<Thing>({ it.small }, { t, on -> t.under = on }).also { it.dot = { s -> small = s; told++ } }

    @Test fun smallOnlyOverTheIcons() {
        h.set(icon); assertTrue(small); assertTrue(icon.under)
        h.set(other); assertTrue(small); assertFalse(icon.under)
        h.set(button); assertFalse(small); assertTrue(button.under)
        h.set(icon); h.set(null); assertFalse(small); assertFalse(icon.under)
    }

    @Test fun neverLeftSmallWhenTheIconIsGone() {
        h.set(icon); assertFalse(h.gone(button)); assertTrue(small)
        assertTrue(h.gone(icon)); assertFalse(small); assertNull(h.now)
    }

    /** Prikken lages på nytt når et vindu kommer oppå: den nye er riktig fra første bilde, og den gamle får ikke mer. */
    @Test fun aNewDotIsRightAtOnce() {
        h.set(icon); var next: Boolean? = null; h.dot = { next = it }; assertEquals(true, next)
        val n = told; h.set(null); assertEquals(false, next); assertEquals(n, told)
        h.dot = { next = it }; assertEquals(false, next)
    }

    private val mouse by lazy { java.io.File(generateSequence(java.io.File("").absoluteFile) { it.parentFile }.first { java.io.File(it, "launcher/src/main").isDirectory },
        "launcher/src/main/java/no/carlink/JoyMouseService.kt").readText().replace("\r\n", "\n") }
    private fun body(f: String) = mouse.substringAfter("fun $f(").substringBefore("\n    }\n")

    /** Samtalevinduet kommer, og prikken er usynlig til stikka beveges: det den sto på, slippes med en gang. */
    @Test fun theCallWindowLetsGoOfWhatIsUnder() {
        assertTrue("callWindow?.show(call) == true && overlay != null) { Hover.away(); removeOverlay()" in body("showCall"))
        assertTrue("w.showAgain() && overlay != null) { Hover.away(); removeOverlay()" in body("callWindowBack"))
        // Derfor er det trygt: under en samtale bruker trykket ikke det som lyser
        assertTrue("|| callShown ||" in body("lightPage").substringBefore("return null\n        return f")); assertTrue("if (lightPage(tg) == null) return null" in body("lightPress").substringBefore("Hover.on"))
    }

    /** Et meldingskort (eller en dør) kommer idet du trykker på knappen som lyser: den slippes ikke, så trykket treffer. */
    @Test fun otherWindowsPutNothingOut() {
        assertFalse("Hover." in body("removeOverlay")); assertFalse("Hover." in body("addOverlay")); assertFalse("Hover." in body("showNotif")); assertFalse("Hover." in body("showDoors"))
        assertEquals("the call window twice, and when the dot fades", 3, Regex("Hover\\.(away|forget)\\(").findAll(mouse).count())
    }

    /** Musa i ro på samme knapp: ingen beskjed, så ingenting tegnes. */
    @Test fun nothingWhenNothingChanged() { h.set(icon); val n = told; repeat(100) { h.set(icon) }; assertEquals(n, told) }
}

/** Musa kan ha gamle plasser: da gjelder det prikken står på (bil-økt 3, 26. desember). */
class HoverListTest {
    @Test fun oldUntilTheMouseHasAskedAfterTheMove() {
        val l = HoverList(); assertTrue(l.old)
        l.listed(1000); assertFalse(l.old)
        l.moved(1200); assertTrue(l.old)
        l.listed(1100); assertTrue("spurte før knappene flyttet seg", l.old)
        l.listed(1200); assertTrue(l.old); l.listed(1201); assertFalse(l.old)
    }

    /** Målene fra bilen: Normal 76, Large 88, Extra large 98 × 97 punkter, alle med samme midte. */
    @Test fun theSameIconInAnotherSize() {
        fun box(w: Int, h: Int, x: Int = 660, y: Int = 76) = intArrayOf(x - w / 2, y - h / 2, x + w / 2, y + h / 2)
        val sizes = listOf(76 to 76, 88 to 88, 98 to 97)
        for (a in sizes) for (b in sizes) { val o = box(b.first, b.second)
            assertTrue("$a $b", HotPick.resized(box(a.first, a.second), o[0], o[1], o[2], o[3]))
            val next = box(b.first, b.second, x = 760); assertFalse(HotPick.resized(box(a.first, a.second), next[0], next[1], next[2], next[3])) }
        // Et vindu eller en rad med samme midte er ikke ikonet
        assertFalse(HotPick.resized(box(76, 76), 0, 0, 1320, 152)); assertFalse(HotPick.resized(box(300, 76), 622, 38, 698, 114))
    }
}
