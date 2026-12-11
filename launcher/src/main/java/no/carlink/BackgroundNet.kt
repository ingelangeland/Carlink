package no.carlink

import android.content.Context

/**
 * Telefonens nettdeling er merket «begrenset data». Da kan Android nekte nett til apper som ikke vises: YouTube Music fikk
 * ERR_CONNECTION_REFUSED ved hvert forsøk i bakgrunnen, men spilte med en gang den ble åpnet (loggen 11. desember 14:28).
 * Musikkappen som skal starte, får derfor lov. Bare vanlige Android-innstillinger; unntaket fra strømsparing varer i 3 minutter.
 */
object BackgroundNet {
    private val done = HashSet<String>()

    private fun uid(ctx: Context, pkg: String): Int? =
        if (!Regex("[A-Za-z0-9_.]+").matches(pkg)) null else runCatching { ctx.packageManager.getApplicationInfo(pkg, 0).uid }.getOrNull()

    fun allow(ctx: Context, pkg: String) {
        val app = ctx.applicationContext
        Thread({
            val uid = uid(app, pkg) ?: return@Thread
            val first = synchronized(done) { done.add(pkg) }
            if (first) report(app, pkg, "before")
            val out = Root.run("""
                cmd netpolicy remove restrict-background-blacklist $uid
                cmd netpolicy add restrict-background-whitelist $uid
                cmd deviceidle tempwhitelist -d 180000 $pkg
                am set-inactive $pkg false
                am set-standby-bucket $pkg active
                cmd appops set $pkg RUN_IN_BACKGROUND allow
                cmd appops set $pkg RUN_ANY_IN_BACKGROUND allow
                echo DONE
            """.trimIndent(), 12)
            if (out?.contains("DONE") != true) AppLog.w("music", "could not let $pkg use the internet in the background")
            else if (first) AppLog.i("music", "$pkg may use the internet in the background" +
                (out.lines().filter { "rror" in it || "xception" in it || "nknown" in it }.takeIf { it.isNotEmpty() }?.joinToString(" | ", " (", ")") { it.trim().take(90) } ?: ""))
        }, "carlink-net").apply { isDaemon = true; start() }
    }

    /** Fortsatt stille: skriv i loggen hva Android sperrer, så årsaken kan ses. */
    fun reportLater(ctx: Context, pkg: String) {
        val app = ctx.applicationContext
        Thread({ report(app, pkg, "silent") }, "carlink-net").apply { isDaemon = true; start() }
    }

    private fun report(ctx: Context, pkg: String, why: String) {
        val uid = uid(ctx, pkg) ?: return
        val out = Root.run("""
            echo "saver: ${'$'}(cmd netpolicy get restrict-background 2>&1) low_power: ${'$'}(settings get global low_power)"
            dumpsys netpolicy | grep -E "UID=$uid |(Restrict background|Device idle|Restrict power):" | head -n 8
            for t in iptables ip6tables; do ${'$'}t -w -v -S | grep -E "REJECT|DROP|uid-owner $uid " | grep -v -e "-c 0 0 -j" | sed "s|^|${'$'}t |"; done | head -n 14
        """.trimIndent(), 8) ?: return
        for (l in out.lines().map { it.trim().replace(Regex("\\s+"), " ") }.filter { it.isNotBlank() }) AppLog.i("music", "net ($why): ${l.take(170)}")
    }
}
