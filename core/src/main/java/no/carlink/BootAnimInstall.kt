package no.carlink

import android.content.Context
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * Skjermens oppstartsanimasjon (eier, 13. desember): en egen bootanimation.zip delt fra telefonen («Send to car») legges inn
 * i stedet for leverandørens. Leverandørens original tas vare på først, og kan legges tilbake fra innstillingene.
 *
 * Trygt: fila sjekkes før noe endres (desc.txt, delene, ukomprimert), systemdelen låses opp bare mens fila byttes, og kopien
 * sjekkes etterpå. Går noe galt, endres ingenting – og selv en ødelagt fil gir bare Androids vanlige animasjon.
 * Logoen før Android (splash) røres aldri.
 */
object BootAnimInstall {
    const val TARGET = "/system/media/bootanimation.zip"
    private fun dir(ctx: Context) = File(ctx.filesDir, "bootanim").apply { mkdirs() }
    private fun original(ctx: Context) = File(dir(ctx), "original.zip")

    /** Finnes leverandørens original i sikkerhetskopi (da kan den legges tilbake)? */
    fun hasBackup(ctx: Context) = original(ctx).let { it.exists() && it.length() > 1000 }

    /** Er fila en ordentlig oppstartsanimasjon? Gir null når den er i orden, ellers hva som er galt. */
    fun problem(f: File): String? = runCatching {
        ZipFile(f).use { z ->
            val desc = z.getEntry("desc.txt") ?: return "no desc.txt"
            val lines = z.getInputStream(desc).bufferedReader().readText().lines().filter { it.isNotBlank() }
            val head = lines.firstOrNull()?.trim()?.split(Regex("\\s+")) ?: return "empty desc.txt"
            if (head.size < 3 || head[0].toIntOrNull() == null || head[1].toIntOrNull() == null || head[2].toIntOrNull() == null) return "bad first line in desc.txt"
            val parts = lines.drop(1).mapNotNull { l -> l.trim().split(Regex("\\s+")).takeIf { it.size >= 4 && it[0] in listOf("p", "c") }?.get(3) }
            if (parts.isEmpty()) return "no parts in desc.txt"
            val entries = z.entries().toList()
            for (p in parts) if (entries.none { it.name.startsWith("$p/") && !it.isDirectory }) return "part $p has no pictures"
            if (entries.any { !it.isDirectory && it.method != ZipEntry.STORED }) return "the zip is compressed (Android needs it stored)"
            null
        }
    }.getOrElse { "not a zip (${it.message})" }

    /** Legg inn [bytes] som ny oppstartsanimasjon. [root] kjører et skript som root og gir svaret. */
    fun install(ctx: Context, bytes: ByteArray, root: (String) -> String?): Boolean {
        val d = dir(ctx)
        val new = File(d, "new.zip")
        runCatching { File(d, "new.tmp").also { it.writeBytes(bytes) }.renameTo(new) }
        problem(new)?.let { AppLog.w("bootanim", "new boot animation not used: $it"); new.delete(); return false }
        // Leverandørens original først (bare første gang, så den aldri blir overskrevet av vår egen)
        if (!hasBackup(ctx)) {
            val o = original(ctx)
            root("cp $TARGET ${o.path} && chmod 644 ${o.path} && chown ${android.os.Process.myUid()} ${o.path}")
            if (!hasBackup(ctx) || problem(o) != null) {
                AppLog.w("bootanim", "could not back up the original – nothing changed"); o.delete(); return false
            }
            AppLog.i("bootanim", "original backed up (${o.length() / 1024} kB)")
        }
        return put(new, "new boot animation", root, fallback = original(ctx))
    }

    /** Legg leverandørens original tilbake. */
    fun restore(ctx: Context, root: (String) -> String?): Boolean {
        val o = original(ctx)
        if (!hasBackup(ctx)) { AppLog.w("bootanim", "no backup of the original"); return false }
        return put(o, "original boot animation", root)
    }

    private fun put(src: File, what: String, root: (String) -> String?, fallback: File? = null): Boolean {
        val script = """
            want=${'$'}(md5sum ${src.path} | cut -d' ' -f1)
            isrw() { grep -E ' / ' /proc/mounts | grep -q ' rw,'; }
            echo "mount: ${'$'}(mount -o rw,remount / 2>&1)"
            # Skjermen 13. desember: remount alene holdt ikke (lesebeskyttet blokkenhet) – lås opp blokkenheten og prøv igjen
            if ! isrw; then
              dev=${'$'}(readlink -f /dev/block/bootdevice/by-name/system 2>/dev/null); [ -e "${'$'}dev" ] || dev=${'$'}(readlink -f /dev/block/bootdevice/by-name/system_a 2>/dev/null)
              echo "device: ${'$'}dev"
              [ -e "${'$'}dev" ] && blockdev --setrw "${'$'}dev" 2>&1
              echo "mount again: ${'$'}(mount -o rw,remount / 2>&1)"
            fi
            isrw || { echo NOREMOUNT; grep -E ' / ' /proc/mounts; exit 0; }
            echo "space: ${'$'}(df / 2>/dev/null | tail -n 1)"
            cp ${src.path} $TARGET.new && chmod 644 $TARGET.new && chown root:root $TARGET.new && mv $TARGET.new $TARGET
            restorecon $TARGET 2>/dev/null || chcon u:object_r:system_file:s0 $TARGET 2>/dev/null
            rm -f $TARGET.new
            sync
            have=${'$'}(md5sum $TARGET | cut -d' ' -f1)
            mount -o ro,remount / 2>/dev/null || mount -o ro,remount /system 2>/dev/null
            [ "${'$'}want" = "${'$'}have" ] && echo SAME || echo DIFFERENT
        """.trimIndent()
        val out = root(script).orEmpty()
        val ok = "SAME" in out
        when {
            "NOREMOUNT" in out -> AppLog.w("bootanim", "$what not put in: the system part could not be unlocked – nothing changed (${out.lines().filter { it.isNotBlank() }.joinToString(" | ").take(300)})")
            ok -> AppLog.i("bootanim", "$what put in (${src.length() / 1024} kB) – shown the next time the screen starts from scratch")
            else -> AppLog.w("bootanim", "$what: the copy did not match (${out.lines().filter { it.isNotBlank() }.joinToString(" | ").take(200)})")
        }
        // Ble kopien feil, legges originalen tilbake med en gang
        if (!ok && "NOREMOUNT" !in out && "Read-only" !in out && fallback != null && fallback.exists()) put(fallback, "original boot animation (after a failed copy)", root)
        return ok
    }
}
