package no.carlink

import android.app.Application

class CarLinkApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLog.trips = TripLog(java.io.File(filesDir, "trip.txt"),
            runCatching { android.provider.Settings.Global.getInt(contentResolver, android.provider.Settings.Global.BOOT_COUNT) }.getOrDefault(-1))
        AppLog.init(this)
        StartPicture.noteProcessStart(this)   // før noe skriver at CarLink lever
        Perf.startup("app process ready")
        Perf.startWatchdog()
        Perf.watchSlowTasks()
        // Bilskjermen tvangsavslutter CarLink når bilen slås av; Android starter den igjen kort etter
        // (musikk-lytteren). Få musestyringen og oppstartsvakten i gang med en gang, før bilen slås på.
        MouseRescue.atStart(this)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ SystemFix.healJoystick(this) }, 500)
        // Musikk-lytteren (ser hva som spilles på skjermen) kan mangle etter en full omstart:
        // da tror CarLink at bare telefonen spiller og viser telefonens cover. Koble den til igjen.
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ SystemFix.healMediaListener(this) }, 8000)
        showAtCarStart()
        VendorBlock.apply(this)   // før nettet er oppe
        // Rydd bort vinduene til bilskjermens egne hjemmeskjermer, så de ikke kommer fram neste gang bilen slås på
        for (ms in longArrayOf(12_000, 40_000)) android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ SystemFix.clearOtherHomes(this) }, ms)
        Hub.startLocalMusic = { LocalResume.playLast(this) }
        Hub.frontApp = { JoyMouseService.instance?.frontPackage() }
        Hub.backgroundNet = { pkg, silent -> if (silent) BackgroundNet.reportLater(this, pkg) else BackgroundNet.allow(this, pkg) }
        Hub.onPlaylist = { id, name, video -> Playlists.add(this, id, name, video) }
        Hub.reversing = { if (JoyMouseService.instance == null) null else Reversing.backing.now(Reversing.known) }
        PlayingList.init(this)
        Hub.emptyQueueList = { Playlists.whenEmpty(this) }
        Hub.openHidden = { pkg, open -> JoyMouseService.instance?.openHidden(pkg, open) ?: open() }
        AppCatalog.start(this)
        // Oppstartsanimasjonen kan ikke byttes (dm-verity, 13. desember): rydd bort sikkerhetskopien fra forsøket
        java.io.File(filesDir, "bootanim").deleteRecursively()
        OldMap.clean(this)
        RoadWatch.start(this)   // fartsgrense og tunnel (står stille når bilen er av)
        StartLines.start(this)  // systemlinjene som forklarer tilkoblingen, 20 s etter at telefonen er tilkoblet
        CodeCompile.start(this)   // én gang per installert versjon, tidligst etter fem minutters kjøring
        Updater.apkName = "CarLink-bilskjerm.apk"
        Perf.startup("app setup done")
    }

    /**
     * Bilskjermen startet CarLink som hjemskjerm idet bilen ble slått på, og Google Maps 50 ms etter: Maps la seg over før CarLinks skjerm rakk å bli laget
     * (27. desember 18:18:09). Be derfor om skjermen med en gang. Maps bruker 2,4 s på å tegne seg.
     */
    private fun showAtCarStart() {
        val p = prefs()
        val pending = p.getBoolean(JoyMouseService.START_PENDING, p.getBoolean("carIsOff", false))
        if (!pending) return
        val lit = getSystemService(android.os.PowerManager::class.java).isInteractive
        val asked = runCatching { getSystemService(android.app.ActivityManager::class.java).appTasks.isNotEmpty() }.getOrDefault(false)
        val show = HomeAtStart.showAtProcessStart(pending, lit, asked, p.getBoolean("replaceFactoryHome", true))
        AppLog.i("app", "process started after the car was off: screen ${if (lit) "on" else "dark"}, home screen ${if (asked) "asked for" else "not asked for"}${if (show) " – asking for CarLink's screen" else ""}")
        if (!show) return
        val still = { ReceiverActivity.front == null && Hub.userActiveAt == 0L && getSystemService(android.os.PowerManager::class.java).isInteractive }
        Reversing.whenNot("CarLink at the car start", still) {
            runCatching { startActivity(ReceiverActivity.intent(this).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or android.content.Intent.FLAG_ACTIVITY_NO_ANIMATION)) }
                .onSuccess { AppLog.i("app", "CarLink's screen asked for ${android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()} ms after the process started") }
        }
    }
}
