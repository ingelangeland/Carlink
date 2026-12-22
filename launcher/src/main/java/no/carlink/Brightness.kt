package no.carlink

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import kotlin.math.abs

/**
 * Lysstyrke på bilskjermen med to settpunkter (dag/natt, valgt under Settings → Screen).
 * Natt når sola har gått ned, eller når bilen sier fra at lyset er på OG klokka er etter et
 * valgt tidspunkt (i Norge er lyset alltid på, så signalet alene ville gitt natt midt på dagen).
 * Endringer glir mykt over ca. 2 sekunder.
 */
object Brightness {
    private val main = Handler(Looper.getMainLooper())
    private var current = -1
    private var target = -1
    @Volatile private var granted = false
    @Volatile private var paused = false   // skjermen er «av» – ikke rør lyset

    fun enabled(ctx: Context) = ctx.prefs().getBoolean("brightAuto", false)
    fun dayLevel(ctx: Context) = ctx.prefs().getInt("brightDay", 90)
    fun nightLevel(ctx: Context) = ctx.prefs().getInt("brightNight", 15)

    /** Hvor lang tid overgangen tar: etter solnedgang (ned til natt) og før soloppgang (opp til dag). */
    fun nightAfter(ctx: Context) = ctx.prefs().getInt("brightNightAfter", 30).coerceAtLeast(30)

    /** Så lenge før solnedgang begynner dimmingen, og så lenge etter soloppgang er dagnivået tilbake (minutter, 0 = som før 3.6). */
    fun beforeSunset(ctx: Context) = ctx.prefs().getInt("brightBeforeSunset", 0).coerceIn(0, 240)
    fun afterSunrise(ctx: Context) = ctx.prefs().getInt("brightAfterSunrise", 0).coerceIn(0, 240)

    /** Sola er oppe: minutter til (steg 1) eller siden (steg -1) den krysser horisonten, eller null hvis det er mer enn [within]. */
    private fun minutesToHorizon(ctx: Context, now: Long, step: Int, within: Int): Int? {
        for (k in 0..within / 2) if (elevation(ctx, now + step * k * 120_000L) < HORIZON) return k * 2
        return null
    }

    private fun twilight(ctx: Context, now: Long): Twilight.Now {
        val b = beforeSunset(ctx); val a = afterSunrise(ctx)
        val t = Twilight(b, a, nightAfter(ctx))
        val since = minutesSinceSunset(ctx, now)
        return if (since < 0) t.sunUp(minutesToHorizon(ctx, now, 1, b), minutesToHorizon(ctx, now, -1, a)) else t.sunDown(since, minutesUntilSunrise(ctx, now))
    }

    private const val HORIZON = -0.833   // offisiell solnedgang (sola helt under horisonten)

    private fun elevation(ctx: Context, t: Long): Double {
        val p = ctx.prefs()
        return DayNight.sunElevation(p.getFloat("lastLat", 59.91f).toDouble(), p.getFloat("lastLon", 10.75f).toDouble(), t)
    }

    /** Minutter siden sola gikk ned, eller -1 hvis sola er oppe. */
    private fun minutesSinceSunset(ctx: Context, now: Long = System.currentTimeMillis()): Int {
        if (elevation(ctx, now) >= HORIZON) return -1
        var t = now
        for (k in 1..540) {                       // inntil 18 timer tilbake, 2 minutter av gangen
            t -= 120_000
            if (elevation(ctx, t) >= HORIZON) return k * 2
        }
        return 24 * 60                            // midtvinter uten soloppgang: alltid natt
    }

    /** Minutter til sola står opp, eller -1 hvis sola er oppe. */
    private fun minutesUntilSunrise(ctx: Context, now: Long = System.currentTimeMillis()): Int {
        if (elevation(ctx, now) >= HORIZON) return -1
        var t = now
        for (k in 1..540) {
            t += 120_000
            if (elevation(ctx, t) >= HORIZON) return k * 2
        }
        return 24 * 60
    }

    /**
     * Hvor mørkt skjermen skal være: 0 = dagnivå, 1 = nattnivå.
     * - Sola oppe: dag. I tunnel (telefonens posisjon og vegdata, se [knownTunnel]) → natt. Uten telefon: bare
     *   sol og klokke – bilens lysbryter betyr ingenting.
     * - Rundt solnedgang: glir jevnt ned til natt, fra valgt tid før til valgt tid etter. Rundt soloppgang: jevnt opp igjen ([Twilight]).
     *   Regnes ut fra klokka, så det stemmer også når bilen slås på midt i overgangen.
     *   Bilens lys betyr ingenting her (de slår seg på automatisk i skumringen).
     */
    fun darkness(ctx: Context, now: Long = System.currentTimeMillis()): Double {
        // Klokka står på feil dato (kald start uten nett): dagslys til riktig tid er kommet, ikke natt fra en tilfeldig klokke
        if (ClockSync.clockWrong(now)) return 0.0
        if (knownTunnel(ctx)) return 1.0      // også i skumringen: nattnivå med en gang, ikke bare det klokka sier
        return twilight(ctx, now).dark
    }

    /** Formen på overgangen om kvelden (fra dag til natt), med navn som sier hva som skjer. */
    val curves = arrayOf("Steady", "Slow, then fast", "Fast, then slow", "Soft at both ends")
    fun curve(ctx: Context) = ctx.prefs().getInt("brightCurve", 0).coerceIn(0, curves.size - 1)

    /** Hvor langt overgangen har kommet (0–1) → hvor langt lyset har endret seg (0–1). */
    fun shapeOf(curve: Int, x: Double) = when (curve) {
        1 -> x * x                              // endrer seg lite først, mest mot slutten
        2 -> 1 - (1 - x) * (1 - x)              // endrer seg mest med en gang
        3 -> x * x * (3 - 2 * x)                // rolig – raskest i midten – rolig
        else -> x                               // jevnt
    }

    /**
     * Morgenen: false (som før) = kvelden baklengs i tid («Slow, then fast» om kvelden blir «Fast, then slow»
     * om morgenen). true = samme følelse som kvelden: starter like rolig fra natt som kvelden starter fra dag.
     * Gjør bare en forskjell for «Slow, then fast» og «Fast, then slow».
     */
    fun dawnSame(ctx: Context) = ctx.prefs().getBoolean("brightDawnSame", false)

    /** Navnet på hva som skjer om morgenen med valgt kurve og morgenvalg. */
    fun dawnCurve(curve: Int, same: Boolean) = if (same) curve else when (curve) { 1 -> 2; 2 -> 1; else -> curve }

    fun levelNow(ctx: Context): Int {
        val x = darkness(ctx)
        val d = if (x <= 0.0 || x >= 1.0) x else {
            val dawn = twilight(ctx, System.currentTimeMillis()).dawn
            // Om morgenen går x fra 1 (natt) mot 0 (dag): «samme som kvelden» = samme form regnet fra natt
            if (dawn && dawnSame(ctx)) 1 - shapeOf(curve(ctx), 1 - x) else shapeOf(curve(ctx), x)
        }
        return Math.round(dayLevel(ctx) + (nightLevel(ctx) - dayLevel(ctx)) * d).toInt()
    }

    /** Tidspunktet for dagens (eller siste) solnedgang, til visning. */
    private fun sunsetTime(ctx: Context): Long? {
        val now = System.currentTimeMillis()
        val since = minutesSinceSunset(ctx, now)
        if (since in 0..1000) return now - since * 60_000L
        var t = now
        for (k in 1..720) { t += 120_000; if (elevation(ctx, t) < HORIZON) return t }
        return null
    }

    /** Tunnel ifølge posisjon og vegdata (gjelder også etter solnedgang, før det er helt natt). */
    private fun knownTunnel(ctx: Context) = RoadWatch.tunnelDimOn(ctx) && RoadWatch.positionKnown() && RoadWatch.inTunnel.value

    private fun phase(ctx: Context): String {
        val since = minutesSinceSunset(ctx)
        val d = darkness(ctx)
        return when {
            knownTunnel(ctx) -> "dark (tunnel)"
            d >= 1.0 -> "night"
            since < 0 && d <= 0.0 -> "day"
            twilight(ctx, System.currentTimeMillis()).dawn -> if (since < 0) "brightening after sunrise" else "brightening before sunrise"
            else -> if (since < 0) "dimming before sunset" else "dimming after sunset"
        }
    }
    private var lastPhase: String? = null

    /** Bilens lys-signal: bilskjermens egen innstilling (1 = lys på), eller Androids nattmodus-flagg. */
    fun carLights(ctx: Context): Boolean =
        runCatching { Settings.System.getInt(ctx.contentResolver, "SETTING_SCREEN_ILL", -1) }.getOrDefault(-1) == 1 ||
            DayNight.systemNight == true

    /**
     * Bilskjermen har sin egen nedre grense (140 av 255) og demper selv om natta. Mens automatisk
     * lysstyrke er på, senkes grensen og den egne dempingen slås av (verdiene huskes og settes tilbake).
     */
    fun takeOver(ctx: Context, on: Boolean) {
        val p = ctx.prefs()
        Thread {
            if (on) {
                if (!p.contains("vendorBrightMin")) {
                    val min = Root.run("settings get system SETTING_SCREEN_BRIGHTNESS_MIN")?.lines()?.lastOrNull { it.isNotBlank() }?.trim()
                    val dec = Root.run("settings get system SETTING_SCREEN_BRIGHTNESS_NIGHT_DECLINE")?.lines()?.lastOrNull { it.isNotBlank() }?.trim()
                    p.edit().putString("vendorBrightMin", min ?: "140").putString("vendorNightDecline", dec ?: "50").apply()
                }
                Root.run("settings put system SETTING_SCREEN_BRIGHTNESS_MIN 3\nsettings put system SETTING_SCREEN_BRIGHTNESS_NIGHT_DECLINE 0")
            } else if (p.contains("vendorBrightMin")) {
                Root.run("settings put system SETTING_SCREEN_BRIGHTNESS_MIN ${p.getString("vendorBrightMin", "140")}\n" +
                    "settings put system SETTING_SCREEN_BRIGHTNESS_NIGHT_DECLINE ${p.getString("vendorNightDecline", "50")}")
                p.edit().remove("vendorBrightMin").remove("vendorNightDecline").apply()
            }
        }.start()
    }

    /** Kalles hvert minutt og når bilens lys-signal endrer seg. */
    private var tookOver = false

    fun tick(ctx: Context) {
        if (!enabled(ctx) || paused || Hub.parked.value) LightHold.release()
        if (!enabled(ctx) || paused || android.os.SystemClock.uptimeMillis() < previewUntil) return
        if (!tookOver) { tookOver = true; takeOver(ctx, true) }
        val ph = phase(ctx)
        val pct = levelNow(ctx)
        if (ph != lastPhase) { AppLog.i("light", "$ph – $pct %"); lastPhase = ph }
        setPercent(ctx, pct)
    }

    fun setPercent(ctx: Context, pct: Int) {
        ensurePermission(ctx)
        target = (pct.coerceIn(1, 100) * 255 / 100).coerceIn(3, 255)
        if (current < 0) {
            current = runCatching { Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(target)
            // Første gang etter oppstart: bilskjermen kan ha satt skjermlyset selv (mørkt) uten å endre
            // Androids verdi. Skriv verdien på nytt (litt av og så på) så lyset faktisk settes.
            val v = current
            write(ctx, (v - 2).coerceAtLeast(1)); write(ctx, v)
            AppLog.i("light", "start: brightness $v → target $target")
        }
        main.removeCallbacksAndMessages(this)
        // Billysene på: bilskjermen styrer lyset i maskinvaren – start gliingen der med en gang, samtidig med
        // Androids, i stedet for å vente til Androids er ferdig (da ville det tatt dobbelt så lang tid)
        // (bare hvis lysvakten ikke er i gang – den gjør gliingen selv, se [step])
        if (carLights(ctx) && enabled(ctx) && !paused && !LightHold.active) writeHardware(ctx.applicationContext, target, "level")
        step(ctx.applicationContext)
    }

    // ---- Når bilens lys er på, setter bilskjermen selve skjermlyset rett i maskinvaren (forbi Android).
    //      Da skriver CarLink nivået dit selv (root), og passer på at det blir stående.
    private const val BACKLIGHT = "/sys/class/leds/lcd-backlight/brightness"
    @Volatile private var hwBusy = false
    @Volatile private var hwWanted = -1
    private var lastHw = -1
    private var lastHwLog = 0L

    /**
     * Skriver lysnivået rett i maskinvaren. Brukes bare til lysvakten ([LightHold]) er i gang; den gjør gliingen.
     */
    private fun writeHardware(ctx: Context, v: Int, why: String) {
        if (LightHold.active) return
        hwWanted = v
        if (hwBusy) return
        hwBusy = true
        Thread {
            // Settes rett på, uten å gli: det maskinvaren svarer er ikke alltid det som sist ble skrevet, så en
            // glidning fra svaret kunne starte på et mye sterkere lys – det ga lyshoppene 9. desember.
            val d = "$"
            val out = Root.run("""
                c=${d}(cat $BACKLIGHT); echo "FROM ${d}c"
                [ "${d}c" -gt 0 ] && echo $v > $BACKLIGHT
            """.trimIndent(), 10)
            val from = out?.lines()?.firstOrNull { it.startsWith("FROM") }?.removePrefix("FROM")?.trim()?.toIntOrNull()
            if (from != null && kotlin.math.abs(from - v) > 3) {
                // Bilskjermen setter lyset tilbake jevnlig: logg bare når nivået endres, ellers høyst hvert 10. minutt
                val now = android.os.SystemClock.elapsedRealtime()
                if (lastHw != v || now - lastHwLog > 600_000) { lastHwLog = now; AppLog.i("light", "screen light set directly: $v (it read $from before) ($why)") }
            }
            lastHw = v
            hwBusy = false
            val next = hwWanted
            if (next >= 0 && next != v) writeHardware(ctx, next, why)
        }.start()
    }

    /** Bilens lys slått av/på: bilskjermen setter sitt eget lys – vent litt og sett vårt. */
    fun carLightsChanged(ctx: Context) {
        tick(ctx)
        if (!enabled(ctx) || paused) return
        watchHardware(ctx)
        main.postDelayed({ if (target >= 0 && carLights(ctx)) writeHardware(ctx, target, "car lights") }, 700)
        main.postDelayed({ if (target >= 0 && carLights(ctx)) writeHardware(ctx, target, "car lights") }, 2500)
    }

    /** Hvert 10. sekund, uansett om bilens lys er av eller på: pass på at lysvakten holder lyset der vi vil ha det. */
    fun watchHardware(ctx: Context) {
        if (!enabled(ctx) || paused || Hub.parked.value || target <= 0) return
        LightHold.hold(ctx, current.coerceAtLeast(1))
        if (!LightHold.active && carLights(ctx)) writeHardware(ctx, target, "watch")
    }

    private fun step(ctx: Context) {
        // CarLink bestemmer lyset hele tiden bilen er på – ikke bare når billysene er på (eier, 9. desember)
        val held = !paused && !Hub.parked.value && enabled(ctx)
        val now = android.os.SystemClock.uptimeMillis()
        // Midt i en myk overgang: vent med Androids verdi til den er framme
        if (current == target && target > 0 && now < glideUntil && LightHold.active) {
            main.postAtTime({ step(ctx) }, this, glideUntil + 20); return
        }
        if (held && LightHold.active && !waking && current > 0 && target > 0 && current != target) {
            // Lysvakten gjør overgangen selv, 60 ganger i sekundet: store endringer tar 2 sekunder, små er raskere
            val change = abs(Math.log(target.toDouble() / current))
            val ms = (2000 * change / 1.5).toLong().coerceIn(400, 2000)
            LightHold.glide(target, ms)
            current = target; glideUntil = now + ms + 60
            main.postAtTime({ step(ctx) }, this, glideUntil + 20)
            return
        }
        if (current == target || target < 0) {
            waking = false
            if (target >= 0 && target != written) write(ctx, target)
            if (target > 0 && held) {
                LightHold.hold(ctx, target)
                if (!LightHold.active && carLights(ctx)) writeHardware(ctx, target, "level")
            }
            return
        }
        val d = target - current
        current += if (abs(d) <= 4) d else d / 6 + (if (d > 0) 1 else -1)
        // Gli rett i maskinvaren, og skriv Androids verdi først når vi er framme. Hver gang
        // Androids verdi endres, kan bilskjermen sette sitt eget, sterke lys – det ga blink under dempingen.
        if (held && LightHold.active && !waking && current > 0) LightHold.hold(ctx, current)
        else { write(ctx, current); if (held && current > 0) LightHold.hold(ctx, current) }
        main.postAtTime({ step(ctx) }, this, android.os.SystemClock.uptimeMillis() + 80)
    }

    /** Siste verdi skrevet til Android. */
    private var written = -1
    /** Skjermen er på vei opp fra helt av: da må Androids verdi skrives hele veien. */
    private var waking = false
    /** Når den myke overgangen som pågår er ferdig. */
    private var glideUntil = 0L

    private fun write(ctx: Context, v: Int) {
        written = v
        runCatching {
            Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, v)
        }.onFailure { granted = false }
    }

    private fun ensurePermission(ctx: Context) {
        if (granted || Settings.System.canWrite(ctx)) { granted = true; return }
        granted = true
        Thread { Root.run("appops set ${ctx.packageName} WRITE_SETTINGS allow") }.start()
    }

    // ---------------------------------------------------------------- «skjerm av»

    /** Vis et valgt nivå i noen sekunder, så du ser hvordan det blir – så tilbake til riktig nivå. */
    fun preview(ctx: Context, pct: Int) {
        if (paused) return
        previewUntil = android.os.SystemClock.uptimeMillis() + 4000
        setPercent(ctx, pct)
        main.postDelayed({ previewUntil = 0; tick(ctx) }, 4100)
    }
    private var previewUntil = 0L

    /** Skjermen selv (bilskjermens programvare) endret lysstyrken: sett vår tilbake. */
    fun systemChanged(ctx: Context) {
        if (!enabled(ctx) || paused || target < 0) return
        val v = runCatching { Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(target)
        if (abs(v - target) > 6 && current == target) {
            AppLog.i("light", "screen changed brightness to $v – setting it back to $target")
            written = v
            if (LightHold.active) step(ctx.applicationContext)   // rett tilbake, uten å gli
            else { current = v; step(ctx.applicationContext) }
        }
    }

    fun status(ctx: Context): String {
        val fmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
        val sunset = sunsetTime(ctx)
        val times = sunset?.let { " · sunset ${fmt.format(it)}, night from ${fmt.format(it + nightAfter(ctx) * 60_000L)}" } ?: ""
        return "Now: ${levelNow(ctx)} % (${phase(ctx)})$times"
    }

    private var before = -1

    /** Skjermen helt mørk (lyset av), musikken spiller videre. */
    fun blackout(ctx: Context, on: Boolean) {
        if (on) {
            paused = true; glideUntil = 0L
            LightHold.release()
            ensurePermission(ctx)
            before = runCatching { Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(200)
            main.removeCallbacksAndMessages(this)
            current = 0; target = 0; write(ctx, 0)
        } else {
            paused = false
            val level = if (enabled(ctx)) (levelNow(ctx).coerceIn(1, 100) * 255 / 100).coerceIn(3, 255) else if (before > 0) before else 200
            if (Reversing.known) {
                // Ryggekameraet trenger bildet nå: rett på riktig nivå
                waking = false; current = level; target = level; write(ctx, current)
                if (enabled(ctx)) { lastPhase = null; tick(ctx) }
            } else {
                // Skjermen slått på igjen med knappen: lyset glir mykt opp fra nesten mørkt (eier, 13. desember)
                waking = true; current = 3; target = level; write(ctx, current)
                if (carLights(ctx)) writeHardware(ctx.applicationContext, 3, "wake")   // billysene på: lyset styres i maskinvaren
                main.removeCallbacksAndMessages(this)
                main.postAtTime({ step(ctx) }, this, android.os.SystemClock.uptimeMillis() + 80)
                if (enabled(ctx)) main.postDelayed({ lastPhase = null; tick(ctx) }, 2500)
            }
        }
    }
}
