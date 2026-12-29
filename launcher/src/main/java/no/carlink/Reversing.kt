package no.carlink

import android.os.Handler
import android.os.Looper

/**
 * Står bilen i revers? Da skal CarLink aldri ta skjermen fra bilens eget bilde (ryggekameraet).
 * [known] kommer fra vakten mens den går ([camera]), eller fra bilens egne signaler når de sier R og kameraprogrammet ikke gjør det ([held]). Like etter start kan vakten ha gått glipp av meldingen,
 * derfor spørres bilskjermens logg direkte før CarLink tar over skjermen av seg selv.
 */
object Reversing {
    /** Kameraprogrammets siste ord. */
    @Volatile var camera = false; private set
    /** Bilen står i R selv om kameraprogrammet sier «ute» (ReverseFlow). */
    @Volatile var held = false
    var known: Boolean
        get() = camera || held
        set(v) { if (v && !camera) backing.camera(); camera = v }
    /** Til retningen kartet får: ute av R så snart giret sier D. */
    val backing = HeldBearing.Backing()
    private val main = Handler(Looper.getMainLooper())

    private fun ask(): Boolean {
        if (known) return true
        val out = Root.run("set -- \$(pidof com.spd.dvr)\nlogcat -d -b main -v raw -t 4000 \${1:+--pid=\$1} -s DVR:I | grep -E '${ReverseLog.GREP}' | tail -n 5", 4)
        return known || out != null && ReverseLog.last(out) == true
    }

    /** Kjør [go] når bilen ikke står i revers, så lenge [still] fortsatt gjelder. Begge kjøres på hovedtråden. */
    fun whenNot(what: String, still: () -> Boolean, go: () -> Unit) = step(what, still, go, 0)

    /** Sjekk i bakgrunnen, og kjør [go] bare hvis bilen står i revers. */
    fun ifReversing(go: () -> Unit) {
        Thread({ if (ask()) main.post(go) }, "carlink-reverse").apply { isDaemon = true; start() }
    }

    private fun step(what: String, still: () -> Boolean, go: () -> Unit, tries: Int) {
        Thread({
            val r = ask()
            main.post {
                if (!still()) return@post
                if (!r) { go(); return@post }
                if (tries == 0) AppLog.i("app", "reversing – the car's own picture stays ($what waits)")
                // Opptil 3 minutter. Etter det lar CarLink skjermen være i fred.
                if (tries < 120) main.postDelayed({ if (still()) step(what, still, go, tries + 1) }, 1500)
            }
        }, "carlink-reverse").apply { isDaemon = true; start() }
    }
}
