package no.carlink

import no.carlink.MagnetBench.How
import org.junit.Test

class SmartMagnetBenchTest {
    @Test fun table() {
        val jobs = MagnetBench.all.flatMap { l -> listOf(0.5f, 1.5f).map { l to it } }
        jobs.parallelStream().map { (l, shake) ->
            listOf("== ${l.name} (${l.boxes.size} buttons), ${if (shake < 1) "calm" else "bumpy"}",
                MagnetBench.run("today", l, How.FULL, shake, 300) { MagnetBench.Today(l.boxes, false) },
                MagnetBench.run("today + Fast response", l, How.FULL, shake, 300) { MagnetBench.Today(l.boxes, true) },
                MagnetBench.run("smart, hand as today", l, How.FULL, shake, 300) { MagnetBench.Smart(l.boxes) },
                MagnetBench.run("smart, stops when lit", l, How.STOP, shake, 300) { MagnetBench.Smart(l.boxes) },
                MagnetBench.run("smart, light pushes", l, How.NUDGE, shake, 300) { MagnetBench.Smart(l.boxes) }).joinToString("\n")
        }.toList().forEach { println(it) }
    }

    @Test fun trace() {
        val l = MagnetBench.ytList; val d = MagnetBench.Driver(42, How.FULL, 0.5f); val m = MagnetBench.Smart(l.boxes); val r = java.util.Random(7); var shown = 0
        repeat(300) { val g = r.nextInt(l.boxes.size); val tr = ArrayList<String>(); d.trace = tr
            val b = l.boxes[g]; val s = d.go(m, g, b)
            if ((s.gaveUp || s.moves > 4) && shown++ < 4) { println("TRIP to $g (${b.l},${b.t},${b.r},${b.b}) gaveUp ${s.gaveUp}"); tr.take(70).forEach { println(it) } } }
    }
}
