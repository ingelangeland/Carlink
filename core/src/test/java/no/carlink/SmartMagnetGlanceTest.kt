package no.carlink

import no.carlink.SmartMagnet.Tune
import no.carlink.SmartMagnet.Way
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Eier, 24. desember 2026: «målet er å treffe lettere ved kjøring slik at jeg kan ha blikket mer på veien og få hjelp til å treffe». */
class SmartMagnetGlanceTest {
    /** Samme sjåfør med korte blikk for alle musene, se MagnetBench.Driver.drive. Skriver tabellen (linjene som begynner med LOOK). */
    @Test fun shortLooks() {
        val jobs = listOf(0f, 1.5f).flatMap { shake -> MagnetBench.all.map { it to shake } }
        val r = jobs.parallelStream().map { (l, shake) ->
            listOf(MagnetBench.looks("today", l, shake, 300) { MagnetBench.Today(l.boxes, false) }, MagnetBench.looks("fast", l, shake, 300) { MagnetBench.Today(l.boxes, true) }) +
                listOf(Way.NEXT to "glide", Way.NEAREST to "nearest").flatMap { (w, n) -> listOf(25, 50).map { p ->
                    MagnetBench.looks("$n $p", l, shake, 300) { MagnetBench.Smart(l.boxes, w, 0.5f, Tune(p / 100f)) } } }
        }.toList()
        fun all(n: Int, pick: (Int) -> Boolean) = MagnetBench.Looks(r[0][n].name, r.filterIndexed { i, _ -> pick(i) }.flatMap { it[n].trips })
        for ((i, j) in jobs.withIndex()) { println("LOOK == ${j.first.name}, shake ${j.second}"); r[i].forEach { println("LOOK $it") } }
        for (shake in listOf(0f, 1.5f)) {
            println("LOOK == ALL, shake $shake"); val s = r[0].indices.map { n -> all(n) { jobs[it].second == shake } }
            s.forEach { println("LOOK $it") }
            for ((a, b) in listOf(2 to 0, 3 to 0, 4 to 0, 5 to 0, 3 to 2, 5 to 4, 4 to 2)) println("LOOK   " + s[a].against(s[b]))
        }
        // Benken selv: uten risting skal sjåføren klare de fleste turene med musa slik den er i dag, ellers måler den ingenting
        assertTrue("driver", all(0) { jobs[it].second == 0f }.gaveUp < 20)
    }

    /**
     * Trykk i ulike bilder av opptakene: treffer trykket knappen som lyser? Skiftet valget for under 110 ms siden, skal det treffe den som lyste
     * rett før (SmartMagnet.press), aldri en som ikke har lyst. Skriver tallene (LIT). [late] = trykket kommer etter en ny melding fra stikka,
     * men før bildet som viser hva den førte til.
     */
    @Test fun pressHitsTheLitButton() {
        var bad = 0; var missed = 0
        for (w in Way.entries) for (p in listOf(0, 25, 50)) for (late in listOf(false, true)) {
            var all = 0; var before = 0; var never = 0; var notHit = 0; val boxes = MagnetBench.allApps.boxes
            for ((k, s) in MagnetBench.real.withIndex()) for (stop in k % 7 until 120 step 7) {
                val m = MagnetBench.Smart(boxes, w, 0.5f, Tune(p / 100f)); val t0 = s.s[0].t - 400; m.sample(t0, s.s[0].x, s.s[0].y); var t = t0
                while (t < s.s[0].t) { m.frame(t); t += 16 }
                var i = 1; val lit = arrayListOf(t to m.lit)       // når hver knapp begynte å lyse
                repeat(stop) { while (i < s.s.size && s.s[i].t <= t) { val q = s.s[i++]; m.sample(q.t, q.x, q.y) }; m.frame(t); if (m.lit != lit.last().second) lit.add(t to m.lit); t += 16 }
                if (lit.last().second < 0) continue
                if (late) { if (i >= s.s.size || s.s[i].t > t + 16) continue; val q = s.s[i]; t = q.t; m.sample(q.t, q.x, q.y) }
                all++; val got = m.press(t); if (got != m.m.target) notHit++
                if (got == lit.last().second) continue
                // 110 ms + ett bilde til trykket og ett til lyset
                if (lit.size > 1 && lit[lit.size - 2].second == got && t - lit.last().first <= 142) before++ else never++
            }
            println("LIT ${w.name} $p${if (late) " late" else ""}: $all presses, $before hit the button lit just before a change, $never hit a button that was not lit, $notHit missed the chosen button")
            missed += notHit; bad += never; assertTrue("nothing measured", all > 100)
        }
        assertEquals("presses on a button that was not lit", 0, bad); assertEquals("presses beside the chosen button", 0, missed)
    }
}
