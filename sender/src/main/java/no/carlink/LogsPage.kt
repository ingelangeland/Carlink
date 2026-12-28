package no.carlink

/** Logs: rapporten fra bilen og telefonens egen logg. */
class LogsPage(act: PhoneActivity) : Page(act) {
    override val sky = Accent.TURQUOISE
    private val info = act.sub("")
    private val share = LitButton(act, "Share the car’s log", Accent.TURQUOISE) { runCatching { act.startActivity(JoyLog.shareIntent(act)) } }

    init {
        view.addView(act.h1("Logs"), lp(top = 6, bottom = 16))
        view.title("From the car"); view.addView(info, lp(top = 3))
        view.addView(share, lp(top = 12))
        view.addView(act.sub(strong("To get a new one, in the car: Settings → Updates → Send log to Claude, or the report in CarLink Diagnose.", "Send log to Claude")), lp(top = 12))
        view.title("From the phone", "Only needed if you are asked for it.", top = 30)
        view.addView(LitButton(act, "Share the phone’s log", Ink.GREY) {
            // Flere dagers logg leses fra fil i bakgrunnen, så knappen ikke henger
            Thread {
                runCatching { JoyLog.received(act, "CarLink-phone-log.txt", AppLog.dumpAll(2_500_000)) }
                act.runOnUiThread { runCatching { act.startActivity(JoyLog.sharePhone(act)) } }
            }.start()
        }, lp(top = 12))
        refresh()
    }

    override fun refresh() { val i = JoyLog.latestInfo(act); info.put(i ?: "No report from the car yet"); share.shown(i != null) }
    override fun tint(accent: Int) = share.tint(accent)
}
