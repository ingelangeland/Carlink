package no.carlink

import no.carlink.SmartMagnet.Tune
import no.carlink.SmartMagnet.Way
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
     * rett før (SmartMagnet.press). Skriver tallene (LIT). KJENT FEIL, ikke rettet her: i Glide kan et valg komme og gå mellom to bilder når
     * hånden stopper. Den knappen har aldri lyst, men et trykk rett etter treffer den. Testen feiler hvis det blir vanligere.
     */
    @Test fun pressHitsTheLitButton() {
        for (w in Way.entries) for (p in listOf(25, 50)) {
            var all = 0; var before = 0; var never = 0; var notHit = 0; val boxes = MagnetBench.allApps.boxes
            for ((k, s) in MagnetBench.real.withIndex()) for (stop in k % 7 until 120 step 7) {
                val m = MagnetBench.Smart(boxes, w, 0.5f, Tune(p / 100f)); val t0 = s.s[0].t - 400; m.sample(t0, s.s[0].x, s.s[0].y); var t = t0
                while (t < s.s[0].t) { m.frame(t); t += 16 }
                var i = 1; val lit = arrayListOf(t to m.lit)       // når hver knapp begynte å lyse
                repeat(stop) { while (i < s.s.size && s.s[i].t <= t) { val q = s.s[i++]; m.sample(q.t, q.x, q.y) }; m.frame(t); if (m.lit != lit.last().second) lit.add(t to m.lit); t += 16 }
                if (lit.last().second < 0) continue
                all++; val got = m.press(t); if (got != m.m.target) notHit++
                if (got == lit.last().second) continue
                // 110 ms + ett bilde til trykket og ett til lyset
                if (lit.size > 1 && lit[lit.size - 2].second == got && t - lit.last().first <= 142) before++ else never++
            }
            println("LIT ${w.name} $p: $all presses, $before hit the button lit just before a change, $never hit a button that was not lit, $notHit missed the chosen button")
            assertTrue("$w $p missed", notHit == 0); assertTrue("$w $p: $never of $all", never <= if (w == Way.NEXT) all / 500 else 0)
        }
    }
}
