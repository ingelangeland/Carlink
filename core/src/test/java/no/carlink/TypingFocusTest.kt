package no.carlink

import no.carlink.TypingFocus.Step
import org.junit.Assert.*
import org.junit.Test

/** Musas lag og tastaturet (opptak i bilen 28. desember 16:27). */
class TypingFocusTest {
    private val f = TypingFocus()
    private fun step(now: Long, up: Boolean = true, startedAt: Long = 0, hiddenAt: Long = -9999, keys: Boolean = f.held, app: Boolean = true, field: String = "a", back: Long = -9999, other: Boolean = false, inText: Boolean = true) =
        f.step(now, keys, up, hiddenAt, -9999, app, field, startedAt, back, inText) { other }

    /** Slik joyActive var i 3.15.0. */
    private fun before(now: Long, keyFocus: Boolean, up: Boolean, hiddenAt: Long, noFocusUntil: Long, other: Boolean): Step {
        if (up || now - hiddenAt < 1500) return if (keyFocus) Step.DROP else Step.STAY
        if (!keyFocus && now >= noFocusUntil) return if (other) Step.WAIT else Step.KEYS
        return Step.REST
    }

    /** Uten tastaturet i en annen app: hver tilstand gir det samme som før, også like etter at et trykk slapp fokuset. */
    @Test fun withoutTheKeyboardNothingIsChanged() {
        var n = 0; val b = listOf(false, true); val now = 100_000L
        for (freed in b) for (keys in b) for (up in b) for (ago in listOf(0L, 1499, 1500, 1501, 90_000)) for (wait in listOf(-1L, 0, 1, 2000)) for (app in b) for (other in b) {
            if (up && app) continue
            val t = TypingFocus(); if (freed) t.freed(now - 10)
            assertEquals("$keys $up $ago $wait $app $other", before(now, keys, up, now - ago, now + wait, other), t.step(now, keys, up, now - ago, now + wait, app, "a", 0, -9999) { other }); n++
        }
        assertEquals(480, n)
    }

    @Test fun theLayerTakesTheKeysWhenTheFieldIsReady() {
        f.freed(1000)                                               // trykket i feltet
        assertEquals("too early", Step.STAY, step(1500, startedAt = 1400)); assertEquals(Step.TYPE, step(1550, startedAt = 1400))
        f.took(1550); assertEquals(Step.STAY, step(60_000, startedAt = 1400))
    }
    @Test fun notInCarLinkItself() { assertEquals(Step.STAY, step(5000, app = false)); assertEquals("as before", Step.DROP, step(5000, app = false, keys = true)) }

    /** Laget hadde tastene på vanlig måte da tastaturet kom: appen må få dem først. */
    @Test fun neverStraightFromTheOrdinaryWay() { assertEquals(Step.DROP, step(5000, keys = true)) }

    /** Trykk utenfor: slipp, så trykket, og bare én gang. Laget tar ikke tastene igjen før det nye feltet er i gang, eller etter 1,5 s. */
    @Test fun letGoFirstThenThePressOnce() {
        val done = mutableListOf<String>(); val waiting = mutableListOf<Pair<Long, () -> Unit>>()
        f.took(1000)
        fun press(now: Long, on: Boolean, up: Boolean = true) = f.press(now, up, on, { done += "let go"; f.freed(now) }, { ms, go -> waiting += ms to go }) { done += "press" }
        assertFalse("a letter goes straight on", press(5000, on = true)); assertTrue(f.held); assertTrue(done.isEmpty())
        assertTrue(press(5000, on = false)); assertEquals(listOf("let go"), done); assertFalse(f.held)
        assertEquals(1, waiting.size); assertEquals(90L, waiting[0].first); waiting[0].second(); assertEquals(listOf("let go", "press"), done)
        assertEquals(Step.STAY, step(6589)); assertEquals("the new field", Step.TYPE, step(5500, startedAt = 5300)); assertEquals("the same field", Step.TYPE, step(6590))
        assertFalse("nothing to let go of: sent the ordinary way", press(6600, on = false)); assertEquals(1, waiting.size); assertEquals(2, done.size)
        assertEquals("but the app has time for it", Step.STAY, step(8000)); assertEquals(Step.TYPE, step(8100))
        assertFalse("no keyboard: not our business", press(20_000, on = false, up = false))
    }

    /** Skjult: laget holder tastene i høyst 1,5 s, og så er alt som ellers. */
    @Test fun backToTheOrdinaryWayWithin1500() {
        f.took(1000)
        assertEquals(Step.STAY, step(6499, up = false, hiddenAt = 5000)); assertEquals(Step.KEYS, step(6500, up = false, hiddenAt = 5000))
        assertEquals("another keyboard", Step.DROP, step(6500, up = false, hiddenAt = 5000, other = true))
        f.ordinary(); assertEquals(Step.REST, step(6600, up = false, hiddenAt = 5000, keys = true))
    }

    /** YouTube Music 28. desember 16:47:18,81: laget slapp av seg selv, og tastaturet kom 70 ms etter. Det tok tastene først 1,6 s senere, og linja sto imens. */
    @Test fun aFieldRightAfterItLetGoIsReadyAtOnce() { f.freed(18_810); assertEquals(Step.STAY, step(19_029, startedAt = 18_880)); assertEquals(Step.TYPE, step(19_030, startedAt = 18_880)) }

    /** Play 28. desember 17:23:24: Hjem, og tastaturet sto i 13 s fordi laget hadde tastene. */
    @Test fun anotherPageInFront() {
        val play = "com.android.vending"; val own = "no.carlink.launcher"
        for (held in listOf(true, false)) { val t = TypingFocus(); if (held) t.took(1000)
            for (other in listOf(own, "com.android.chrome", "com.android.launcher3")) assertTrue(t.left(true, play, other))
            assertFalse("the app itself, also its other windows", t.left(true, play, play))
            assertFalse("the status bar", t.left(true, play, "com.android.systemui")); assertFalse("not known", t.left(true, play, null)); assertFalse(t.left(true, null, own))
            assertEquals("not on the way out", held, t.left(false, play, own))
        }
        // Etterpå tar laget ikke tastene igjen mens tastaturet er på vei bort, og så er alt som vanlig
        f.took(1000); f.freed(5000); assertEquals(Step.STAY, step(5300)); assertEquals(Step.STAY, step(5400, up = false, hiddenAt = 5100)); assertEquals(Step.KEYS, step(6600, up = false, hiddenAt = 5100))
    }

    /** YouTube Music 28. desember 17:26:19,154: laget tok tastene mens markøren sto på krysset. */
    @Test fun neverOutsideAText() {
        f.freed(17_794); f.sent(17_991)
        assertEquals(Step.STAY, step(19_154, startedAt = 18_970, inText = false)); assertEquals(Step.TYPE, step(19_154, startedAt = 18_970))
        f.freed(17_794); f.sent(17_991); assertEquals("the same field: as in the car", Step.STAY, step(18_900, startedAt = 15_860))
        f.ready(); assertEquals(Step.TYPE, step(18_200, startedAt = 15_860))
        f.sent(20_000); assertFalse(f.fresh(20_050)); assertTrue(f.fresh(20_100))
    }

    /** Tilbake slipper laget; det tar ikke tastene igjen mens Tilbake er på vei til tastaturet. */
    @Test fun backIsNotCaught() { f.took(1000); f.freed(5000); assertEquals(Step.STAY, step(5400, back = 5000)); assertEquals(Step.STAY, step(8300, back = 8000)); assertEquals(Step.TYPE, step(8350, back = 8000)) }

    @Test fun aFieldThatDoesNotTakeItIsLeftAlone() {
        f.took(1000); assertTrue(f.early(1999)); assertFalse(f.early(2000))
        f.giveUp("a"); f.freed(1500); f.started("a")
        assertEquals(Step.STAY, step(9000)); assertEquals("the next field", Step.TYPE, step(9000, field = "b"))
        f.started("b"); assertEquals(Step.TYPE, step(9000)); assertFalse(f.early(1200))
    }

    /** Koblingen i musetjenesten og tastaturet. */
    @Test fun wiredIn() {
        val root = generateSequence(java.io.File("").absoluteFile) { it.parentFile }.first { java.io.File(it, "launcher/src/main").isDirectory }
        fun text(n: String) = java.io.File(root, "launcher/src/main/java/no/carlink/$n.kt").readText().replace("\r\n", "\n")
        val m = text("JoyMouseService"); val k = text("CarLinkKeyboard")
        val tap = m.substringAfter("private fun tap(").substringBefore("\n    }\n")
        assertTrue("the keyboard and a free app: straight on", "else if (onKeys || !keyFocus) {" in tap)
        assertTrue("a field already on its way is not pressed twice", tap.indexOf("fieldWait?.first?.same(x, y) == true -> {}") in 0 until tap.indexOf("!keyFocus -> { fieldWait = null; send() }"))
        assertTrue("the ordinary press is unchanged", "send) -> send()" in tap)
        val go = m.substringAfter("private fun letGoAndTap(").substringBefore("\n    }\n")
        assertTrue("one of two ways", "if (!(node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK))) main.post { sendAt(px, py) } }\n                else sendAt(px, py)" in go)
        assertTrue("the bar that comes is not the press's fault", "topTapAt = 0L" in go)
        assertTrue("found by its cursor too (YouTube Music)", "findFocus(AccessibilityNodeInfo.FOCUS_INPUT)" in m.substringAfter("private fun fieldAt("))
        assertTrue("{ perform() } != true) perform()" in k)
        val set = m.substringAfter("private fun setKeyFocus(").substringBefore("\n    }\n")
        assertTrue("the flag is off unless you type", "if (whileTyping) lp.flags or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM else lp.flags and WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM.inv()" in set)
        assertEquals("only from joyActive", 1, Regex("whileTyping = true").findAll(m).count())
        assertTrue("typing.freed(" in m.substringAfter("private fun removeOverlay()").substringBefore("\n    }\n"))
        // En annen side framme, rygging og samtale: laget slipper og tastaturet skjules, uten at mer skrives
        val stop = m.substringAfter("private fun stopTyping(").substringBefore("\n    }\n")
        assertTrue(stop.indexOf("setKeyFocus(false)") in 0 until stop.indexOf("CarLinkKeyboard.close()"))
        for (w in listOf("if (on) stopTyping(", "if (c != null && !callShown) stopTyping(", "topApp() == pkg) pageInFront(pkg)")) assertTrue(w, w in m)
        assertEquals("CarLink's own page: when it is asked for, and when it comes", 2, Regex("instance\\?\\.pageInFront\\(packageName\\)").findAll(text("ReceiverActivity")).count())
        val leave = k.substringAfter("private fun leave()").substringBefore("\n    }\n")
        assertFalse("nothing more is written", "commit" in leave || "InputConnection" in leave); assertTrue("seq = \"\"" in leave && "abcKey = ' '" in leave && "requestHideSelf(0)" in leave)
        // Statuslinja: to utlegginger etter at laget tok tastene, aldri ellers, og ingen gjentakelse
        assertTrue("if (whileTyping) { main.postDelayed(layOut, 80); main.postDelayed(layOut, 400) }" in set); assertEquals(2, Regex("postDelayed\\(layOut").findAll(m).count())
        assertTrue("if (typing.held && o != null" in m.substringAfter("private val layOut = Runnable {"))
        // Markøren skal stå i feltet når laget tar tastene, og et nytt trykk eller den grønne knappen slutter å passe på det
        assertTrue("CarLinkKeyboard.startedAt, backAt, CarLinkKeyboard.inText)" in m); assertTrue("if (node.isEditable) watchField(node, true)" in go && "watch?.sent(t)" in go)
        assertTrue("if (!inWatched(x, y)) stopWatch()" in tap); assertTrue("stopWatch()" in m.substringAfter("fun typingPress(").substringBefore("return")); assertTrue("stopWatch()" in stop)
        assertTrue("if (!CarLinkKeyboard.alive) return" in m)
        assertEquals("only the field itself is asked", 1, Regex("performAction\\(if \\(d == FieldGuard").findAll(m).count())
        // Stilen fra telefonen: lyset bak bestemmer ikke høyden, tastene er ikke med i musas egen liste, og Classic beholder sitt
        val skin = text("KeySkin")
        assertTrue("skin = s; tall = h" in k && "if (tall > 0) MeasureSpec.makeMeasureSpec(tall, MeasureSpec.EXACTLY) else h" in text("KeyArea"))
        assertFalse("growth.attached()" in skin || "Hover.Target" in skin); assertTrue("if (PhoneSkin.on(ctx)) KeySkin(ctx) else null" in k)
        // Tilbake: samme vei som ellers, uten egen kode for skriving
        assertFalse("typing" in m.substringAfter("private fun sendBack()").substringBefore("\n    }\n"))
    }
}
