package no.carlink

import android.content.Context
import java.net.InetAddress

/**
 * Sperre mot bilskjermens produsent: programmet com.spd.iot sender GPS-posisjon og IMEI ukryptert til sz-spdtech.com
 * når bilen slås på (sett i nettsjekken 24. november). Programmet får kjøre som før, men når ikke serveren.
 * Reglene ligger i Androids brannmur (egen kjede) og er borte etter en omstart – CarLink legger dem inn igjen ved hver start.
 */
object VendorBlock {
    private const val HOST = "sz-spdtech.com"
    private const val WORD = "sz-spdtech"           // står i både navneoppslaget og selve meldingen, som er ukryptert
    private const val CHAIN = "carlink_out"
    @Volatile private var summary = ""

    fun on(ctx: Context) = ctx.prefs().getBoolean("blockVendor", true)

    /** Til Settings. */
    fun status(ctx: Context) = if (!on(ctx)) "Off" else summary.ifBlank { "Starting …" }

    fun set(ctx: Context, on: Boolean) {
        ctx.prefs().edit().putBoolean("blockVendor", on).apply()
        apply(ctx)
    }

    fun apply(ctx: Context) {
        val app = ctx.applicationContext
        Thread({ if (on(app)) install(app) else remove() }, "carlink-block").apply { isDaemon = true; start() }
    }

    private val lock = Any()

    private fun install(ctx: Context) {
        // Slått av igjen imens? Da skal ikke reglene legges inn.
        val out = synchronized(lock) { if (on(ctx)) rules(emptyList()) else return }
        if (out == null) { summary = "Not possible – no root access"; AppLog.w("privacy", "block of the maker's server: no answer from root"); return }
        val byName = "WEB iptables" in out
        if (byName) {
            summary = "On"
            AppLog.i("privacy", "block of the maker's server active (by name${if ("DNS iptables" in out) " and address lookup" else ""})")
        } else {
            // Skjermen kan ikke filtrere på navn: finn adressen til serveren og sperr den i stedet (trenger nett)
            AppLog.i("privacy", "block by name not supported – using the address: ${out.lines().firstOrNull { "rror" in it || "such" in it || "nvalid" in it }?.trim()?.take(120) ?: ""}")
            summary = "Waiting for the internet"
            for (i in 0 until 40) {
                if (!on(ctx)) return
                val ips = runCatching { InetAddress.getAllByName(HOST).mapNotNull { it.hostAddress } }.getOrDefault(emptyList())
                if (ips.isNotEmpty()) {
                    val ok = synchronized(lock) { if (on(ctx)) rules(ips) else return }?.contains("IP ") == true
                    summary = if (ok) "On (by address)" else "Could not be set"
                    AppLog.i("privacy", "block of the maker's server by address: ${if (ok) "active" else "failed"}")
                    break
                }
                Thread.sleep(8_000)
            }
        }
        // Har den prøvd? Skriv i loggen hvor mye som ble stoppet
        Thread.sleep(90_000)
        if (!on(ctx)) return
        val n = count() ?: return
        AppLog.i("privacy", "block of the maker's server: $n packets stopped since CarLink started")
        if (n > 0) summary += " · stopped $n attempts"
    }

    /** Legg inn reglene. Skriver «DNS»/«WEB»/«IP» for hver som ble godtatt. */
    private fun rules(ips: List<String>): String? = Root.run(buildString {
        append("for t in iptables ip6tables; do\n")
        append("\$t -w -N $CHAIN 2>/dev/null; \$t -w -F $CHAIN\n")
        append("\$t -w -C OUTPUT -j $CHAIN 2>/dev/null || \$t -w -I OUTPUT 1 -j $CHAIN\n")
        append("\$t -w -A $CHAIN -p udp --dport 53 -m string --string $WORD --algo bm -j DROP && echo DNS \$t\n")
        // Bare nettsideportene: ellers stoppes også CarLinks egen logg på vei til telefonen, fordi navnet står i den
        for (port in intArrayOf(80, 443, 8080)) append("\$t -w -A $CHAIN -p tcp --dport $port -m string --string $WORD --algo bm -j REJECT --reject-with tcp-reset && echo WEB \$t\n")
        append("done\n")
        for (ip in ips) append("${if (':' in ip) "ip6tables" else "iptables"} -w -A $CHAIN -d $ip -j REJECT && echo IP $ip\n")
    }, 15)

    private fun count(): Long? {
        val out = Root.run("iptables -w -nvxL $CHAIN; ip6tables -w -nvxL $CHAIN", 8) ?: return null
        return out.lines().mapNotNull { Regex("""^\s*(\d+)\s+\d+\s+(DROP|REJECT)""").find(it)?.groupValues?.get(1)?.toLongOrNull() }.sum()
    }

    private fun remove() {
        synchronized(lock) { Root.run("for t in iptables ip6tables; do \$t -w -D OUTPUT -j $CHAIN; \$t -w -F $CHAIN; \$t -w -X $CHAIN; done 2>/dev/null", 10) }
        summary = ""
        AppLog.i("privacy", "block of the maker's server switched off")
    }
}
