package no.carlink

import android.app.Application
import org.osmdroid.config.Configuration

class CarLinkApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
        Perf.startup("app process ready")
        Perf.startWatchdog()
        Configuration.getInstance().load(this, prefs())
        Configuration.getInstance().userAgentValue = packageName
        // Bilskjermen tvangsavslutter CarLink når bilen slås av; Android starter den igjen kort etter
        // (musikk-lytteren). Få musestyringen og oppstartsvakten i gang med en gang, før bilen slås på.
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ SystemFix.healJoystick(this) }, 500)
        // Musikk-lytteren (ser hva som spilles på skjermen) kan mangle etter en full omstart:
        // da tror CarLink at bare telefonen spiller og viser telefonens cover. Koble den til igjen.
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ SystemFix.healMediaListener(this) }, 8000)
        VendorBlock.apply(this)   // før nettet er oppe
        // Rydd bort vinduene til bilskjermens egne hjemmeskjermer, så de ikke kommer fram neste gang bilen slås på
        for (ms in longArrayOf(12_000, 40_000)) android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ SystemFix.clearOtherHomes(this) }, ms)
        Hub.startLocalMusic = { LocalResume.playLast(this) }
        Hub.frontApp = { JoyMouseService.instance?.frontPackage() }
        Hub.stopApp = { pkg -> Regex("[A-Za-z0-9_.]+").matches(pkg) && Root.run("am force-stop $pkg && echo STOPPED", 6)?.contains("STOPPED") == true }
        Hub.openHidden = { pkg, open -> JoyMouseService.instance?.openHidden(pkg, open) ?: open() }
        AppCatalog.start(this)
        RoadWatch.start(this)   // fartsgrense og tunnel (står stille når bilen er av)
        Updater.apkName = "CarLink-bilskjerm.apk"
        Perf.startup("app setup done")
    }
}
