package no.carlink

import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.net.Uri
import android.widget.Toast

/** Åpne andre apper: fullskjerm, ved siden av (Androids delte skjerm) eller som flytende vindu. */
object Launch {
    /** Merke på åpninger du har bedt om selv, så vakten (StartGuard) ikke stopper dem. */
    const val BY_USER = "no.carlink.category.BY_USER"

    /** Skal denne appen åpnes fordi du valgte den? Bilskjermens telefonapp merkes, så den ikke stoppes. */
    fun byUser(i: Intent): Intent = i.apply {
        if ((component?.packageName ?: getPackage()) == JoyMouseService.PHONE_APP) { addCategory(BY_USER); JoyMouseService.phoneOpenedByUser() }
    }

    const val MAPS = "com.google.android.apps.maps"

    /** FULL = hele skjermen, RIGHT_THIRD = vindu i høyre tredjedel, ADJACENT = Androids delte skjerm, WINDOW = flytende vindu. */
    enum class Mode(val label: String) { FULL("Full screen"), RIGHT_THIRD("Right ⅓"), ADJACENT("Split screen"), WINDOW("Window") }

    /** Valgt standard for hvordan apper åpnes (velges øverst i app-oversikten). */
    fun defaultMode(ctx: Context): Mode =
        runCatching { Mode.valueOf(ctx.prefs().getString("openMode", "FULL")!!) }.getOrDefault(Mode.FULL)

    fun setDefaultMode(ctx: Context, m: Mode) = ctx.prefs().edit().putString("openMode", m.name).apply()

    /**
     * Om skjermen støtter frie vinduer (desktop-/vindusmodus). Uten dette ignorerer Android
     * vindusstørrelsen, og «Høyre ⅓» faller tilbake til delt skjerm.
     */
    fun windowsSupported(ctx: Context): Boolean =
        ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT) ||
            runCatching { android.provider.Settings.Global.getInt(ctx.contentResolver, "enable_freeform_support", 0) != 0 }.getOrDefault(false)

    private fun prepare(ctx: Context, i: Intent, mode: Mode): android.os.Bundle? {
        byUser(i)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (mode == Mode.ADJACENT) i.addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        if (mode == Mode.RIGHT_THIRD) {
            val dm = ctx.resources.displayMetrics
            if (!windowsSupported(ctx)) {
                // Ingen vindusmodus: bruk Androids delte skjerm (skillelinjen kan dras til ⅓)
                i.addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
                return null
            }
            i.addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            val left = dm.widthPixels * 2 / 3
            return ActivityOptions.makeBasic().setLaunchBounds(Rect(left, 0, dm.widthPixels, dm.heightPixels)).toBundle()
        }
        if (mode == Mode.WINDOW) {
            i.addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            val dm = ctx.resources.displayMetrics
            val w = (dm.widthPixels * 0.45f).toInt(); val h = (dm.heightPixels * 0.7f).toInt()
            val left = dm.widthPixels - w - 24.dp; val top = 60.dp
            return ActivityOptions.makeBasic().setLaunchBounds(Rect(left, top, left + w, top + h)).toBundle()
        }
        return null
    }

    fun start(ctx: Context, i: Intent, mode: Mode = Mode.FULL, quiet: Boolean = false, normal: Boolean = false): Boolean {
    try {
        if ((i.component?.packageName ?: i.`package`) == MAPS) {
            if (i.resolveActivity(ctx.packageManager) == null) throw ActivityNotFoundException()
            if (!normal && mapPage(ctx, "opened", i.data?.toString())) return true
            if (i.component != null) i.addCategory(BY_USER)       // vakten stopper bare bilskjermens egen start (MapsAtStart)
            MapLink.openingMaps()     // står Maps i feltet på kartsiden, gir det slipp først
        }
        val opts = prepare(ctx, i, mode)
        ctx.startActivity(i, opts)
        return true
    } catch (e: ActivityNotFoundException) {
        if (!quiet) Toast.makeText(ctx, "No app found that can open this", Toast.LENGTH_SHORT).show()
    } catch (e: SecurityException) {
        if (!quiet) Toast.makeText(ctx, "Not allowed: ${e.message}", Toast.LENGTH_SHORT).show()
    }
    return false
    }

    /**
     * CarLinks kartside i stedet for Google Maps ([MapDoor]). false = kartet kan ikke vises der, og vanlig Maps må åpnes. [link]: sted eller rute.
     * [from] kommer i loggen, [link] aldri.
     */
    fun mapPage(ctx: Context, from: String, link: String? = null): Boolean {
        val failed = MapLink.failedAt?.let { android.os.SystemClock.elapsedRealtime() - it }
        if (!MapDoor.page(MapFieldView.supported(ctx), failed)) {
            AppLog.i("map", "$from: normal Google Maps (${if (failed != null) "the map page did not work ${failed / 1000} s ago" else "the map page is not possible here"})")
            return false
        }
        AppLog.i("map", "$from: the map page${if (link != null) ", with a place from the phone" else ""}")
        MapLink.linkForField = link
        if (ReceiverActivity.front?.openMap(link != null) == true) return true
        ctx.startActivity(ReceiverActivity.intent(ctx).putExtra("show", if (link != null) "maplink" else "map")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NO_ANIMATION))
        return true
    }
    /** Åpner [pkg] er Google Maps? Da kartsiden. For steder som selv starter appen som sto der før. */
    fun mapPageFor(ctx: Context, pkg: String?, from: String): Boolean = pkg == MAPS && runCatching { mapPage(ctx, from) }.getOrDefault(false)

    /** Vanlig Google Maps, bare når kartsiden ikke får det til. */
    fun normal(ctx: Context, link: String?) {
        val i = if (link == null) ctx.packageManager.getLaunchIntentForPackage(MAPS) ?: return else Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(MAPS)
        start(ctx, i, Mode.FULL, normal = true)
    }

    fun app(ctx: Context, cn: ComponentName, mode: Mode) {
        start(ctx, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(cn), mode)
    }

    fun installed(ctx: Context, pkg: String) = try {
        ctx.packageManager.getPackageInfo(pkg, 0); true
    } catch (_: PackageManager.NameNotFoundException) { false }

    /** Google Maps i full skjerm. Navigerer den alt, kommer den samme turen fram. [from] = hvor du trykket (til loggen). */
    fun maps(ctx: Context, from: String) { AppLog.i("ui", "opening Google Maps ($from)"); openMaps(ctx, null, Mode.FULL) }

    fun openMaps(ctx: Context, query: String?, mode: Mode) {
        val i = if (query.isNullOrBlank()) {
            ctx.packageManager.getLaunchIntentForPackage(MAPS) ?: Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0"))
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(query))).apply {
                if (installed(ctx, MAPS)) setPackage(MAPS)
            }
        }
        start(ctx, i, mode)
    }

    /** Åpner et sted/en rute som er delt fra Google Maps på telefonen. */
    fun openMapsUrl(ctx: Context, url: String) {
        if (url.isBlank()) return
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        if (installed(ctx, MAPS)) i.setPackage(MAPS)
        // Uten pakke åpner Googles tjenester en kort lenke i vanlig Maps: den skal være fulgt før den kommer hit (ShareLinkResolver)
        if (!start(ctx, i, Mode.FULL, quiet = true) && !MapShareLink.short(url)) start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    /** Starter sving-for-sving-navigasjon i Google Maps (faller tilbake til søk). */
    fun navigate(ctx: Context, q: String) {
        if (q.isBlank()) return
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(q))).setPackage(MAPS)
        if (!start(ctx, i, Mode.FULL, quiet = true)) openMaps(ctx, q, Mode.FULL)
    }
}
