package no.carlink

import no.carlink.MagnetBench.How
import no.carlink.SmartMagnet.Tune
import no.carlink.SmartMagnet.Way
import org.junit.Assert.assertTrue
import org.junit.Test

/** Dagens mus mot den smarte magneten, med den samme sjåføren. Skriver tabellen, og stopper bygget hvis magneten blir dårligere enn musa i dag. */
class SmartMagnetBenchTest {
    @Test fun betterThanToday() {
        val jobs = MagnetBench.all.flatMap { l -> listOf(0.5f, 1.5f).map { l to it } }
        println("BENCH name  ms p90|hand|first moves|wrong|changes|step max 90%|against|gave up")
        val r = jobs.parallelStream().map { (l, shake) ->
            listOf(MagnetBench.run("today", l, How.FULL, shake, 300) { MagnetBench.Today(l.boxes, false) },
                MagnetBench.run("fast", l, How.FULL, shake, 300) { MagnetBench.Today(l.boxes, true) },
                MagnetBench.run("nearest", l, How.FULL, shake, 300) { MagnetBench.Smart(l.boxes, Way.NEAREST) }) +
                listOf(0f, 0.5f, 1f).map { s -> val t = Tune(s); MagnetBench.run("next $s", l, How.FULL, shake, 300, t.amp) { MagnetBench.Smart(l.boxes, Way.NEXT, 0.5f, t) } } +
                MagnetBench.run("next unused", l, How.FULL, shake, 300) { MagnetBench.Smart(l.boxes, Way.NEXT) } +
                MagnetBench.run("next nudge", l, How.NUDGE, shake, 300, Tune().amp) { MagnetBench.Smart(l.boxes, Way.NEXT) }
        }.toList()
        for ((i, j) in jobs.withIndex()) { println("BENCH == ${j.first.name} (${j.first.boxes.size}), ${if (j.second < 1) "calm" else "bumpy"}"); r[i].forEach { println("BENCH $it") } }
        println("BENCH == average"); for (n in r[0].indices) println("BENCH " + MagnetBench.Sum(r[0][n].name, r.flatMap { it[n].trips }))
        fun avg(n: Int, f: (MagnetBench.Sum) -> Double) = r.map { f(it[n]) }.average()
        assertTrue("hand", avg(4) { it.hand } < avg(0) { it.hand } * 0.85)
        assertTrue("typical time", avg(4) { it.ms } < avg(0) { it.ms } * 1.05)
        assertTrue("slow ones", avg(4) { it.ms90 } < avg(0) { it.ms90 } * 0.75)
        assertTrue("wrong taps", avg(4) { it.wrong } <= avg(0) { it.wrong })
        assertTrue("jumps", avg(4) { it.step90 } < avg(0) { it.step90 })
        // «Nearest» skal ikke bli dårligere å treffe med enn dagens mus, og begge skal ha kortere steg enn Fast response
        assertTrue("nearest: typical time", avg(2) { it.ms } < avg(0) { it.ms } * 1.08)
        assertTrue("nearest: slow ones", avg(2) { it.ms90 } < avg(0) { it.ms90 } * 1.05)
        assertTrue("nearest: not reached", avg(2) { it.gaveUp } <= avg(0) { it.gaveUp } + 0.5)
        assertTrue("nearest: wrong taps", avg(2) { it.wrong } <= avg(0) { it.wrong })
        for (n in listOf(2, 4)) assertTrue("${r[0][n].name}: steps against Fast response", avg(n) { it.step90 } < avg(1) { it.step90 } * 0.9)
    }

    /**
     * Ekte strøk fra bilen (minst 300 punkter) over rutenett av knapper: når lyste riktig knapp for godt? Hånden i opptaket kunne ikke svare på det
     * den nye magneten viste, så dette sier bare hvor tidlig og hvor riktig valget er når hånden gjør akkurat som i dag (styrke 0).
     */
    @Test fun realStrokes() {
        for ((w, h) in listOf(90f to 62f, 124f to 138f, 360f to 107f)) for (n in listOf("today", "next", "nearest")) {
            val r = MagnetBench.realTrips(w, h, 6, n == "next", 300f) { b -> if (n == "today") MagnetBench.Today(b, false) else MagnetBench.Smart(b, if (n == "next") Way.NEXT else Way.NEAREST, 0.5f, Tune(0f)) }
            println("REAL ${w.toInt()}x${h.toInt()} %-8s right %3.0f %%, lit with %2.0f %% of the way left, %4.0f ms before the end, changes %.1f".format(java.util.Locale.US, n, r[0], r[1], r[2], r[3]))
        }
    }
}
