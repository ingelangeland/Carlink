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
        VendorBlock.apply(this)   // før nettet er oppe
        // Rydd bort vinduene til bilskjermens egne hjemmeskjermer, så de ikke kommer fram neste gang bilen slås på
        for (ms in longArrayOf(12_000, 40_000)) android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ SystemFix.clearOtherHomes(this) }, ms)
        Hub.startLocalMusic = { LocalResume.playLast(this) }
        Hub.frontApp = { JoyMouseService.instance?.frontPackage() }
        Hub.backgroundNet = { pkg, silent -> if (silent) BackgroundNet.reportLater(this, pkg) else BackgroundNet.allow(this, pkg) }
        Hub.onPlaylist = { id, name, video -> Playlists.add(this, id, name, video) }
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
}
