package no.carlink

import android.annotation.SuppressLint
import android.media.AudioPlaybackConfiguration
import android.media.VolumeShaper
import android.os.IBinder
import android.os.SystemClock
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Den delen av [StartGuard] som senker YouTube Music når Google Maps snakker ([Ducker], PLAN 2.72). Android lar bare systemet og root
 * styre en annen apps avspiller, derfor ligger den her. Egen tråd: vaktens svar til Android og bilens meldinger venter aldri på den,
 * og en feil her stopper bare dempingen. Tråden finnes først når Maps har snakket, og sover når musikken ikke er nede.
 */
@SuppressLint("NewApi", "PrivateApi", "SoonBlockedPrivateApi", "BlockedPrivateApi", "DiscouragedPrivateApi")   // kjører bare på bilskjermen (Android 9), som eget program med root
object GuardDuck {
    private val queue = LinkedBlockingQueue<String>()
    private var thread: Thread? = null

    /** «DUCK 1 <uid>» = Maps snakker, «DUCK 0» = ferdig, «DUCK X» = slutt med en gang. Kaster aldri og venter aldri. */
    fun line(l: String) {
        try {
            queue.offer(l)
            if (thread == null) thread = Thread({ run() }, "guard-duck").apply { isDaemon = true; start() }
        } catch (e: Throwable) { println("DUCK-ERR $e") }
    }

    /** Vakten slutter: er musikken nede, går den mykt opp før det. Venter høyst [CLOSE_MS]; Android kjører kurven videre alene. */
    fun close() {
        if (thread == null) return
        queue.offer(END)
        closed.await(CLOSE_MS, TimeUnit.MILLISECONDS)
    }
    private val closed = java.util.concurrent.CountDownLatch(1)
    private const val END = "DUCK END"
    private const val CLOSE_MS = 300L

    private fun run() {
        // Alt står inne i try: en feil som slapp ut av tråden, ville tatt med seg hele vakten
        var d: Ducker? = null
        while (true) {
            try {
                val l = if (d?.down == true) queue.poll(200, TimeUnit.MILLISECONDS) else queue.take()
                if (l == END) { try { d?.stop(SystemClock.elapsedRealtime()) } finally { closed.countDown() }; return }
                val duck = d ?: Ducker(Players) { println("DUCK-$it") }.also { d = it }
                val now = SystemClock.elapsedRealtime()
                val f = l?.trim()?.split(' ').orEmpty()
                when (f.getOrNull(1)) {
                    "1" -> f.getOrNull(2)?.toIntOrNull()?.let { duck.voice(true, it, now) }
                    "0" -> duck.voice(false, -1, now)
                    "X" -> duck.stop(now)
                    else -> duck.tick(now)
                }
            } catch (e: Throwable) { d?.forget(); println("DUCK-ERR ${e.cause ?: e}") }
        }
    }

    private object Players : DuckPlayers {
        /** 0–15 er systemets egne kurver. Androids egen demping bruker 1. */
        private const val SHAPE = 9
        private const val STARTED = 2
        private val config = AudioPlaybackConfiguration::class.java
        private val uidOf = config.getMethod("getClientUid")
        private val stateOf = config.getMethod("getPlayerState")
        private val idOf = config.getMethod("getPlayerInterfaceId")
        private val proxyOf = config.getMethod("getPlayerProxy")
        private val apply = Class.forName("android.media.PlayerProxy").getMethod("applyVolumeShaper", VolumeShaper.Configuration::class.java, VolumeShaper.Operation::class.java)
        private val service: Any = Class.forName("android.media.IAudioService\$Stub").getMethod("asInterface", IBinder::class.java)
            .invoke(null, Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "audio"))!!
        private val active = Class.forName("android.media.IAudioService").getMethod("getActivePlaybackConfigurations")
        /** Ny kurve i stedet for den forrige (finnes den ikke, legges den bare på). */
        private val replace: VolumeShaper.Operation = Class.forName("android.media.VolumeShaper\$Operation\$Builder").let { c ->
            val b = c.getConstructor(VolumeShaper.Operation::class.java).newInstance(VolumeShaper.Operation.PLAY)
            c.getMethod("replace", Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType).invoke(b, SHAPE, false)
            c.getMethod("build").invoke(b) as VolumeShaper.Operation
        }
        private var last = emptyMap<Int, Any>()

        override fun playing(uid: Int): List<Int> {
            last = (active.invoke(service) as List<*>).filterNotNull().filter { uidOf.invoke(it) == uid && stateOf.invoke(it) == STARTED }.associateBy { idOf.invoke(it) as Int }
            return last.keys.toList()
        }

        override fun shape(player: Int, curve: DuckCurve) {
            val b = VolumeShaper.Configuration.Builder().setDuration(curve.ms).setCurve(curve.times, curve.volumes)
                .setInterpolatorType(VolumeShaper.Configuration.INTERPOLATOR_TYPE_LINEAR)
            b.javaClass.getMethod("setId", Int::class.javaPrimitiveType).invoke(b, SHAPE)
            apply.invoke(proxyOf.invoke(last.getValue(player)), b.build(), replace)
        }
    }
}
