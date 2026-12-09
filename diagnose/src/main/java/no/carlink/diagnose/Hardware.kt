package no.carlink.diagnose

import android.content.Context

/**
 * Leser hva slags maskinvare bilskjermen har (bare lesing, ingenting endres): skjerm, prosessor, minne, grafikkbrikke,
 * Android-innstillinger og innganger. Øverst i rapporten står «simulator settings», som limes inn i
 * tools/hardware/carscreen.conf i CarLink-prosjektet, så simuleringen på GitHub ligner mest mulig på bilskjermen.
 * Ingen serienumre, nettverksnavn eller adresser tas med.
 */
class Hardware(ctx: Context) : Section(ctx, "Hardware") {
    data class D(val sim: List<Pair<String, String>>, val groups: List<Pair<String, String>>)

    private val d = "$"

    override fun collect(): Any {
        val out = Sh.run("""
            echo "@@size"; wm size; wm density; settings get system font_scale
            echo "@@mem"; grep -E '^(MemTotal|SwapTotal):' /proc/meminfo
            echo "@@cores"; ls -d /sys/devices/system/cpu/cpu[0-9]* | wc -l
            echo "@@Processor"; getprop ro.board.platform; getprop ro.product.cpu.abilist; uname -r
            for c in /sys/devices/system/cpu/cpu[0-9]*; do echo "${d}(basename ${d}c): ${d}(cat ${d}c/cpufreq/cpuinfo_min_freq 2>/dev/null)-${d}(cat ${d}c/cpufreq/cpuinfo_max_freq 2>/dev/null) kHz, ${d}(cat ${d}c/cpufreq/scaling_governor 2>/dev/null)"; done
            echo "@@Graphics"; dumpsys SurfaceFlinger 2>/dev/null | grep -m1 'GLES:'; dumpsys display 2>/dev/null | grep -m1 -o 'DisplayDeviceInfo{.*' | cut -c1-400
            echo "@@Display hardware"; for f in /sys/class/graphics/fb0/msm_fb_type /sys/class/graphics/fb0/modes /sys/class/graphics/fb0/virtual_size /sys/class/graphics/fb0/bits_per_pixel; do [ -e ${d}f ] && echo "${d}(basename ${d}f) = ${d}(cat ${d}f 2>/dev/null | head -1)"; done
            for f in /sys/class/leds/lcd-backlight/* /sys/class/backlight/*/*; do case "${d}(basename ${d}f)" in *bright*|bl_power|type) echo "${d}f = ${d}(cat ${d}f 2>/dev/null | head -1)";; esac; done
            echo "@@Android"; getprop | grep -E '^\[(ro.build.version.(sdk|release|security_patch)|ro.hardware|ro.opengles.version|ro.config.low_ram|ro.sf.lcd_density|dalvik.vm.[a-z0-9.-]+|debug.hwui.[a-z_.]+|ro.hwui.[a-z_.]+|persist.sys.(timezone|locale))\]'
            getenforce; for s in window_animation_scale transition_animation_scale animator_duration_scale; do echo "${d}s = ${d}(settings get global ${d}s)"; done
            echo "@@Input devices"; grep '^N:' /proc/bus/input/devices
            echo "@@Storage"; df /data /system /sdcard 2>/dev/null | awk '{print ${d}1, ${d}2, ${d}4}'
            echo "@@Temperature sensors"; for z in /sys/class/thermal/thermal_zone*; do cat ${d}z/type 2>/dev/null; done | tr '\n' ' '
            echo; echo "@@Features"; pm list features 2>/dev/null | sed 's/feature://' | tr '\n' ' '
            echo; echo "@@Car programs"; pm list packages 2>/dev/null | grep -E 'spd|zjinnova|goc|carlink' | sed 's/package://' | tr '\n' ' '
        """.trimIndent(), 25)
        val parts = LinkedHashMap<String, String>()
        out.split("@@").drop(1).forEach { p -> parts[p.substringBefore('\n').trim()] = p.substringAfter('\n', "").trim() }
        val size = parts.remove("size").orEmpty(); val mem = parts.remove("mem").orEmpty(); val cores = parts.remove("cores").orEmpty()
        fun num(re: String, s: String) = Regex(re).findAll(s).lastOrNull()?.groupValues?.get(1)
        val heap = Regex("""\[dalvik\.vm\.heapgrowthlimit]: \[(\d+)m]""").find(parts["Android"].orEmpty())?.groupValues?.get(1)
        val sim = listOf(
            "SKIN" to (num("""size: (\d+x\d+)""", size) ?: "?"),
            "DENS" to (num("""density: (\d+)""", size) ?: "?"),
            "API" to android.os.Build.VERSION.SDK_INT.toString(),
            "RAM_MB" to (num("""MemTotal:\s+(\d+)""", mem)?.toLongOrNull()?.let { (it / 1024).toString() } ?: "?"),
            "CORES" to cores.ifBlank { "?" },
            "HEAP_MB" to (heap ?: "?"),
        )
        parts["Car screen service (names only)"] = vendorNames()
        return D(sim, parts.filterValues { it.isNotBlank() }.toList())
    }

    /**
     * Navnene på det bilskjermens egen tjeneste tilbyr (f.eks. å slå av baklyset). Bare navn fra Android-systemet;
     * tjenesten kalles ikke og startes ikke.
     */
    private fun vendorNames(): String = listOf("com.spd.system.aidl.ISpdService", "android.spd.ISpdHalService", "android.spd.SpdManager").mapNotNull { n ->
        runCatching {
            val c = Class.forName(n)
            "$n: " + c.methods.filter { it.declaringClass == c }.map { m -> m.name + "(" + m.parameterTypes.joinToString(",") { it.simpleName } + ")" }.sorted().joinToString(", ")
        }.getOrNull()
    }.joinToString("\n").ifBlank { "not visible" }

    override fun render(d: Any) {
        d as D
        val c = cardOf("Simulator settings", "The test screen on GitHub can be set up with these, so it resembles the car screen. Included in the report." to C.DIM)
        d.sim.forEach { (k, v) -> kv(c, k, v) }
        d.groups.forEach { (t, v) -> cardOf(t, v.take(1500) to C.DIM) }
    }

    override fun report(d: Any): String {
        d as D
        return "Simulator settings:\n" + d.sim.joinToString("\n") { "${it.first}=${it.second}" } + "\n" +
            d.groups.joinToString("\n") { "\n${it.first}:\n${it.second}" }
    }
}
