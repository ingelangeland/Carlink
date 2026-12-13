package no.carlink

import android.content.Context
import java.io.File
import java.util.zip.ZipFile

/**
 * Bare lesing (eier, 13. desember): hvor ligger skjermens oppstartsanimasjon, hvordan er den bygd, og kan systemdelen
 * skrives til? Svaret står i loggen, så den nye animasjonen kan lages riktig. Kjøres én gang per versjon, litt etter start.
 * Endrer ingenting, og spør ikke skjermens egne tjenester (ingen dumpsys).
 */
object BootAnimCheck {
    private val places = listOf(
        "/system/media/bootanimation.zip", "/oem/media/bootanimation.zip", "/product/media/bootanimation.zip",
        "/vendor/media/bootanimation.zip", "/system/product/media/bootanimation.zip", "/data/local/bootanimation.zip",
        "/system/media/shutdownanimation.zip")

    fun maybeRun(ctx: Context) {
        val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).let {
            if (android.os.Build.VERSION.SDK_INT >= 28) it.longVersionCode else @Suppress("DEPRECATION") it.versionCode.toLong() } }.getOrDefault(0L)
        val p = ctx.prefs()
        if (p.getLong("bootAnimCheckedFor", -1) == version) return
        p.edit().putLong("bootAnimCheckedFor", version).apply()
        Thread({ runCatching { check() }.onFailure { AppLog.w("bootanim", "check failed: ${it.message}") } }, "carlink-bootanim").apply { isDaemon = true; start() }
    }

    private fun check() {
        val script = """
            for f in ${places.joinToString(" ")}; do [ -e "${'$'}f" ] && ls -l "${'$'}f"; done
            echo '--- find'
            find /system /vendor /oem /product /odm -maxdepth 4 -iname '*bootanim*' 2>/dev/null | head -n 20
            echo '--- props'
            getprop | grep -i -E 'bootanim|bootlogo|boot_logo|persist.sys.boot|ro.product.model|ro.build.version.release|ro.build.display' | head -n 20
            echo '--- mounts'
            grep -E ' / | /system | /vendor | /oem | /product ' /proc/mounts
            echo '--- program'
            ls -l /system/bin/bootanimation 2>/dev/null
            echo '--- logo partitions'
            ls -l /dev/block/bootdevice/by-name 2>/dev/null | grep -i -E 'splash|logo' | head -n 5
            echo '--- why read-only (13 Dec: remount refused)'
            ls -l /dev/root 2>/dev/null; ls -lL /dev/root 2>/dev/null
            p=$(readlink -f /dev/block/bootdevice/by-name/system); echo "system: ${'$'}p ro=$(blockdev --getro ${'$'}p 2>&1)"
            n=${'$'}{p##*/}; echo "sysfs ro: $(cat /sys/class/block/${'$'}n/ro 2>/dev/null) force_ro: $(cat /sys/block/mmcblk0/force_ro 2>/dev/null) boot0 force_ro: $(cat /sys/block/mmcblk0boot0/force_ro 2>/dev/null)"
            getprop ro.boot.veritymode; getprop ro.boot.verifiedbootstate; getprop ro.boot.flash.locked; getprop partition.system.verified
            tr ' ' '\n' < /proc/cmdline | grep -i -E 'verity|^ro$|^rw$|root=|skip_initramfs|androidboot.dm|veritykey' | head -n 10
            echo '--- root tools'
            ls -ld /data/adb /data/adb/modules /data/adb/magisk /sbin/.magisk 2>&1 | head -n 6
            for s in /system/xbin/su /system/bin/su /sbin/su /vendor/bin/su; do [ -e ${'$'}s ] && ls -l ${'$'}s; done
            su -v 2>&1 | head -n 1; su -V 2>&1 | head -n 1
            ls -ld /oem /product /system/product 2>&1
            grep -E ' /oem | /product ' /proc/mounts
        """.trimIndent()
        val out = Root.run(script, 15) ?: "(no answer from root)"
        out.lines().filter { it.isNotBlank() }.forEach { AppLog.i("bootanim", it.trim()) }
        // Innholdet i animasjonen: beskrivelsen (desc.txt) og hvor mange bilder hver del har
        for (path in places) {
            val f = File(path)
            if (!f.canRead()) continue
            runCatching {
                ZipFile(f).use { z ->
                    val entries = z.entries().toList()
                    z.getEntry("desc.txt")?.let { e -> z.getInputStream(e).bufferedReader().readText().lines().filter { it.isNotBlank() }
                        .forEach { AppLog.i("bootanim", "$path desc.txt: ${it.trim()}") } }
                    val parts = entries.filter { !it.isDirectory }.groupBy { it.name.substringBefore('/', "") }
                    for ((dir, list) in parts) if (dir.isNotEmpty()) {
                        val first = list.minByOrNull { it.name }
                        val size = first?.let { e -> runCatching { val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }; z.getInputStream(e).use { android.graphics.BitmapFactory.decodeStream(it, null, o) }; "${o.outWidth}×${o.outHeight}" }.getOrNull() } ?: "?"
                        AppLog.i("bootanim", "$path $dir: ${list.size} files, first ${first?.name} ($size, ${first?.size} bytes, ${if (first?.method == java.util.zip.ZipEntry.STORED) "stored" else "compressed"})")
                    }
                    val other = entries.filter { !it.name.contains('/') && it.name != "desc.txt" }.map { it.name }
                    if (other.isNotEmpty()) AppLog.i("bootanim", "$path other files: ${other.joinToString(", ")}")
                }
            }.onFailure { AppLog.w("bootanim", "$path could not be read as zip: ${it.message}") }
        }
        AppLog.i("bootanim", "check done (read only, nothing changed)")
    }
}
