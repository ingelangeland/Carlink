package no.carlink

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import androidx.palette.graphics.Palette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Albumcoveret som bakgrunn, laget for bred skjerm (16:9):
 *  - Hele skjermen: uskarp versjon av coveret (fyller alt, ingen svarte felt).
 *  - Høyre side: hele coveret skarpt i full høyde – på 16:9 er det nøyaktig 56 % av bredden,
 *    så ingenting kuttes bort. Venstre kant tones mykt ut i bakgrunnen.
 *  - Toning i coverets egen mørke farge der det ligger tekst og knapper.
 * Fargene fra coveret deles ut via Ambient.theme.
 */
@SuppressLint("ViewConstructor")
class ArtBackground(ctx: Context) : ScopedFrame(ctx) {

    // To uskarpe lag (hele skjermen) for myk overgang, og ett skarpt (kvadrat til høyre) som gjør overgangen selv
    private val a = ImageView(ctx)
    private val b = ImageView(ctx)
    private var front = a
    private val sharp = FadeEdgeImageView(ctx)
    private var lastId = Int.MIN_VALUE
    private val drifts = mutableListOf<ObjectAnimator>()
    private var themeAnim: ValueAnimator? = null

    /** Showroom: gulvet ligger over alt det andre når det ikke er noe cover, og coveret kan dempes. Classic har ikke noe av dette. */
    private val floor: View? = if (CarLook.showroom(ctx)) View(ctx).apply { background = Showroom.menuFloor() } else null
    /** De frittstående ikonene på hjemmeskjermen trenger et mørkt felt der coveret er lyst, også i Classic. */
    private val measure = floor != null || CarLook.floatingIcons(ctx)
    private val dimmer = View(ctx)
    private val dimPrefs = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, k -> if (k == CarLook.COVER_DIM) applyDim() }

    // Toning: fra venstre (kort og apper) og nedenfra (musikklinjen) + litt øverst
    private val scrimSide = GradientDrawable().apply { orientation = GradientDrawable.Orientation.LEFT_RIGHT }
    private val scrimVert = GradientDrawable().apply { orientation = GradientDrawable.Orientation.TOP_BOTTOM }

    init {
        background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF1B2440.toInt(), 0xFF0B0E14.toInt(), 0xFF2A1638.toInt())
        )
        for (iv in listOf(a, b)) {
            iv.scaleType = ImageView.ScaleType.CENTER_CROP
            iv.alpha = 0f
            if (Build.VERSION.SDK_INT >= 31) {
                iv.setRenderEffect(RenderEffect.createBlurEffect(36f.px(), 36f.px(), Shader.TileMode.CLAMP))
            }
            // Statisk forstørrelse (ingen animasjon) så uskarpe kanter ikke synes
            iv.scaleX = 1.15f; iv.scaleY = 1.15f
            addView(iv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
        // Mørkner det uskarpe laget litt, så det skarpe coveret skiller seg ut
        addView(dimmer.apply { setBackgroundColor(0x40000000) }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        sharp.scaleType = ImageView.ScaleType.CENTER_CROP
        sharp.alpha = 0f
        addView(sharp, LayoutParams(0, 0, Gravity.END or Gravity.CENTER_VERTICAL))
        addView(View(ctx).apply { background = scrimSide }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(View(ctx).apply { background = scrimVert }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        if (floor != null) {
            addView(floor, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            showFloor(1f); applyDim()
        }
        Ambient.coverLight.value = null
        applyScrim(Ambient.theme.value)
    }

    /** Album cover dimming (Settings → Screen → Look). */
    private fun applyDim() {
        val v = CarLook.coverDim(context)
        dimmer.setBackgroundColor((CoverRules.overBack(v) * 256).toInt() shl 24)
        sharp.dim = CoverRules.overCover(v)
    }

    override fun onStart(scope: CoroutineScope) {
        scope.launch { Ambient.media.collect { (m, _) -> Perf.part("cover") { setArt(m?.art, m?.artId ?: 0, m != null) } } }
        scope.launch { Ambient.theme.collect { applyScrim(it) } }
        if (floor != null) {
            applyDim()
            context.prefs().registerOnSharedPreferenceChangeListener(dimPrefs)
            scope.launch { try { kotlinx.coroutines.awaitCancellation() } finally { context.prefs().unregisterOnSharedPreferenceChangeListener(dimPrefs) } }
        }
        // Ingen kontinuerlig bevegelse: bakgrunnen tegnes bare når coveret byttes (sparer strøm)
        for (iv in emptyList<View>()) {
            drifts += ObjectAnimator.ofPropertyValuesHolder(
                iv,
                PropertyValuesHolder.ofFloat(View.SCALE_X, if (iv is FadeEdgeImageView) 1f else 1.12f, if (iv is FadeEdgeImageView) 1.04f else 1.25f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, if (iv is FadeEdgeImageView) 1f else 1.12f, if (iv is FadeEdgeImageView) 1.04f else 1.25f),
            ).apply {
                duration = 45_000
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                start()
            }
        }
    }

    override fun onStop() {
        drifts.forEach { it.cancel() }; drifts.clear()
        if (floor != null) themeAnim?.end() else themeAnim?.cancel()
        // Ventet vi på et cover? Glem sangen, så den vises riktig neste gang
        if (waiting) { removeCallbacks(noCover); waiting = false; lastId = Int.MIN_VALUE }
        // Midt i en overgang: gjør den ferdig med en gang, og ta med det siste coveret
        fade?.end(); fade?.end()
        floorAnim?.end()
    }

    /** Skarpt cover: kvadrat i full høyde (maks 62 % av bredden), helt til høyre. */
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (measure) post { shareLight() }
        val size = minOf(h, (w * 0.62f).toInt())
        post {
            val lp = sharp.layoutParams as LayoutParams
            // Litt bredere enn høyt, så overgangen fra coveret starter ca. 1 cm nærmere appene
            lp.width = (size + SHIFT_DP.dp).coerceAtMost(w); lp.height = size
            sharp.layoutParams = lp
        }
    }

    private fun applyScrim(t: Ambient.Theme) {
        val d = t.dark
        scrimSide.setColorsAt(
            intArrayOf(Ambient.alpha(d, 0xB3), Ambient.alpha(d, 0x80), Ambient.alpha(d, 0x1A), Ambient.alpha(d, 0x00)),
            floatArrayOf(0f, 0.36f, 0.5f, 1f)
        )
        scrimVert.setColorsAt(
            intArrayOf(Ambient.alpha(d, 0x99), Ambient.alpha(d, 0x00), Ambient.alpha(d, 0x00), Ambient.alpha(d, 0xF2)),
            floatArrayOf(0f, 0.22f, 0.62f, 1f)
        )
    }

    private fun setArt(bmp: Bitmap?, id: Int, song: Boolean) {
        if (DebugFlags.noArt) return
        if (id == lastId) return
        lastId = id
        removeCallbacks(noCover); waiting = false
        // Musikkappen sender ofte den nye tittelen litt før coveret: behold det gamle så lenge, ellers blir det to overganger på rad
        if (CoverRules.back(bmp != null, song, blurShown, waited = false) == CoverRules.Back.KEEP) { waiting = true; postDelayed(noCover, COVER_WAIT_MS); return }
        change(bmp)
    }

    private var waiting = false
    private val noCover = Runnable { waiting = false; change(null) }

    private fun change(bmp: Bitmap?) {
        if (bmp == null && floor != null) { toFloor(); return }
        if (bmp == null) {
            // Ingen musikk: vis et stemningsbilde (fiktiv fjord med nordlys) i stedet for tom skjerm
            val ph = placeholder ?: runCatching {
                Perf.part("spare picture") { android.graphics.BitmapFactory.decodeResource(resources, no.carlink.launcher.R.drawable.placeholder_cover) }
            }.getOrNull().also { placeholder = it }
            if (ph != null) { showArt(ph); return }
            pending = null; stopFade()
            for (iv in listOf(a, b)) iv.animate().alpha(0f).setDuration(800).start()
            blurShown = false; shownThumb = null; light = null; Ambient.coverLight.value = null; Ambient.blurred.value = null
            sharp.animate().alpha(0f).setDuration(800).start()
            animateTheme(Ambient.DEFAULT)
            Ambient.topRightNeed.value = 0f
            return
        }
        showArt(bmp)
    }

    private var placeholder: Bitmap? = null

    // ---- Showroom uten cover: gulvet (logoen på det tegnes av HomeView)

    private var floorAt = 0f
    private var toFloor = false
    private var floorAnim: ValueAnimator? = null

    private fun showFloor(p: Float) {
        val f = floor ?: return
        floorAt = p; f.alpha = p
        f.visibility = if (p > 0f) VISIBLE else INVISIBLE
        // Under et helt tett gulv trengs ingenting tegnet
        for (i in 0 until childCount) getChildAt(i).let { if (it !== f) it.visibility = if (p < 1f) VISIBLE else INVISIBLE }
        Ambient.floor.value = p
    }

    private fun toFloor() {
        pending = null; toFloor = true
        fade?.let { fade = null; it.cancel(); fadeStep(1f) }
        Ambient.coverLight.value = null; Ambient.topRightNeed.value = 0f; Ambient.blurred.value = null
        if (floorAt >= 1f) { themeAnim?.cancel(); Ambient.theme.value = Showroom.FLOOR; Ambient.accent.value = Showroom.FLOOR.accent; Ambient.accentTo.value = Showroom.FLOOR.accent }
        else { animateTheme(Showroom.FLOOR); floorTo(1f) }
    }

    private fun floorTo(to: Float) {
        if (floor == null) return
        val running = floorAnim; floorAnim = null; running?.cancel()
        if (floorAt == to) return
        val anim = ValueAnimator.ofFloat(floorAt, to).setDuration(FADE_MS)
        floorAnim = anim
        anim.addUpdateListener { if (floorAnim === anim) showFloor(it.animatedValue as Float) }
        anim.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                if (floorAnim !== anim) return
                floorAnim = null; showFloor(to)
                if (to == 1f) {          // coveret er helt dekket: slipp bildene
                    for (iv in listOf(a, b)) { iv.alpha = 0f; iv.setImageDrawable(null) }
                    sharp.alpha = 0f; sharp.clear()
                    blurShown = false; shownThumb = null; shownWidth = 0
                }
            }
        })
        anim.start()
    }

    /** Er det et uskarpt bilde på skjermen nå? */
    private var blurShown = false
    private var shownThumb: IntArray? = null
    private var shownWidth = 0

    /**
     * Uskarpt lag: det ene bildet står helt synlig under hele overgangen, og det øverste ([b]) tones inn eller ut over det. Før ble begge
     * tonet samtidig, og midtveis skinte den mørke bunnen gjennom – bakgrunnen dimmet ved hvert sangbytte (eier, 22. desember 2026).
     */
    private fun startFade(blurred: Bitmap, cover: Bitmap) {
        for (iv in listOf(a, b, sharp)) iv.animate().cancel()
        val next = if (front === a) b else a
        next.setImageBitmap(blurred); share(blurred)
        val first = !blurShown
        if (first) front.alpha = 0f else a.alpha = 1f
        front = next; blurShown = true
        // Skarpt lag: det nye coveret tones inn over det gamle (første gang: laget tones inn)
        if (first) sharp.replace(cover) else { sharp.alpha = 1f; sharp.next(cover) }
        // Showroom, fra gulvet: coveret står ferdig under, og det er gulvet som toner bort ([floorTo])
        if (first && floor != null) { next.alpha = 1f; sharp.alpha = 1f; fadeStep = {} } else fadeStep = { p ->
            if (first) next.alpha = p else b.alpha = if (next === b) p else 1f - p
            if (first) sharp.alpha = p else sharp.cross(p)
            if (p >= 1f && next === b) a.alpha = 0f
        }
        fadeStep(0f)
        runFade(0f, FADE_MS)
    }

    /**
     * Pågående overgang, og et cover som kom mens den gikk. Det nye venter til overgangen er ferdig: før overtok det laget der det forrige
     * coveret fortsatt var på vei ut, og det forsvant brått (eier, 22. desember 2026). Resten av overgangen går da fort, så ventetiden blir
     * kort; kommer det flere, gjelder bare det siste.
     */
    private var fade: ValueAnimator? = null
    private var fadeAt = 0f
    private var fadeStep: (Float) -> Unit = {}
    private var pending: Bitmap? = null
    private var hurried = false

    private fun runFade(from: Float, ms: Long) {
        hurried = from > 0f
        val anim = ValueAnimator.ofFloat(from, 1f).setDuration(ms)
        fade = anim
        anim.addUpdateListener { if (fade === anim) { fadeAt = it.animatedValue as Float; fadeStep(fadeAt) } }
        anim.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                if (fade !== anim) return          // avbrutt: en ny har overtatt
                fade = null; fadeStep(1f)
                pending?.let { pending = null; showArt(it) }
            }
        })
        anim.start()
    }

    /** Telefonvinduene og kortene har det samme uskarpe bildet bak seg (den originale Classic bruker det ikke). */
    private fun share(b: Bitmap) { if (PhoneSkin.on(context)) Ambient.blurred.value = if (b.width <= 32) b else Bitmap.createScaledBitmap(b, 32, 32, true) }

    private fun stopFade() { val f = fade; fade = null; f?.cancel() }

    private fun showArt(bmp: Bitmap) {
        toFloor = false; floorTo(0f)
        // Uskarpt lag: liten versjon holder (og blir ekstra myk på eldre Android uten RenderEffect)
        val bw = if (Build.VERSION.SDK_INT >= 31) 256 else 32
        val blurSrc = Bitmap.createScaledBitmap(bmp, bw, (bw * bmp.height / bmp.width.coerceAtLeast(1)).coerceAtLeast(1), true)
        // Samme bilde på nytt (bedre oppløsning, eller neste sang på samme album): bytt det uten overgang
        val thumb = IntArray(16 * 16).also { Bitmap.createScaledBitmap(blurSrc, 16, 16, true).getPixels(it, 0, 16, 0, 0, 16, 16) }
        if (blurShown && SamePicture.same(shownThumb, thumb)) {
            pending = null
            if (bmp.width > shownWidth) { shownWidth = bmp.width; front.setImageBitmap(blurSrc); share(blurSrc); sharp.replace(bmp) }
            return
        }
        if (fade != null) {
            pending = bmp
            if (!hurried) { val at = fadeAt; stopFade(); runFade(at.coerceAtLeast(0.01f), HURRY_MS) }
            return
        }
        shownThumb = thumb; shownWidth = bmp.width
        startFade(blurSrc, bmp)

        val small = Bitmap.createScaledBitmap(bmp, 96, (96 * bmp.height / bmp.width.coerceAtLeast(1)).coerceAtLeast(1), true)
        Ambient.topRightNeed.value = measureTopRight(small)
        if (measure) measureLight(small)
        Palette.from(small).generate { p ->
            if (toFloor) return@generate          // musikken stoppet imens: gulvet har sine egne farger
            val dominant = p?.getDominantColor(C.ACCENT) ?: C.ACCENT
            val accent = p?.getVibrantColor(p.getLightVibrantColor(p.getLightMutedColor(dominant))) ?: dominant
            val dark = p?.getDarkMutedColor(p.getDarkVibrantColor(dominant)) ?: dominant
            val base = Ambient.Theme(Ambient.readable(accent), Ambient.deep(dark))
            val more = Ambient.others(base.accent, p?.swatches.orEmpty().sortedByDescending { it.population * (0.3f + it.hsl[1]) }.map { it.rgb })
            animateTheme(base.copy(second = more.getOrElse(0) { base.second }, third = more.getOrElse(1) { base.third }))
        }
    }

    /** Showroom og de frittstående ikonene: lysheten i hele coveret (24 × 24 ruter), så hjemmeskjermen vet hvor det trengs et mørkt felt. */
    private fun measureLight(b: Bitmap) {
        val n = 24; val px = IntArray(n * n)
        Bitmap.createScaledBitmap(b, n, n, true).getPixels(px, 0, n, 0, 0, n, n)
        light = FloatArray(n * n) { i ->
            val c = px[i]; (0.2126f * android.graphics.Color.red(c) + 0.7152f * android.graphics.Color.green(c) + 0.0722f * android.graphics.Color.blue(c)) / 255f
        }
        shareLight()
    }
    private var light: FloatArray? = null

    private fun shareLight() {
        val l = light ?: return
        if (toFloor || width == 0 || height == 0) return
        val n = 24; val sharpW = minOf(height, (width * 0.62f).toInt()) + SHIFT_DP.dp
        Ambient.coverLight.value = CoverLight(height / width.toFloat(), sharpW / width.toFloat()) { x, y -> l[(y * (n - 1)).toInt() * n + (x * (n - 1)).toInt()] }
    }

    /**
     * Måler øverste høyre hjørne av coveret (der fart og vær står): gjennomsnittlig lyshet
     * og hvor urolig det er. Mørkt og rolig → 0 (ingen hjelp trengs), lyst/urolig → opptil 1.
     */
    private fun measureTopRight(b: Bitmap): Float {
        val x0 = (b.width * 0.72f).toInt(); val y1 = (b.height * 0.16f).toInt().coerceAtLeast(1)
        var sum = 0.0; var sumSq = 0.0; var n = 0
        for (yy in 0 until y1) for (xx in x0 until b.width) {
            val c = b.getPixel(xx, yy)
            val l = (0.2126 * android.graphics.Color.red(c) + 0.7152 * android.graphics.Color.green(c) + 0.0722 * android.graphics.Color.blue(c)) / 255.0
            sum += l; sumSq += l * l; n++
        }
        if (n == 0) return 0f
        val mean = sum / n
        val std = kotlin.math.sqrt((sumSq / n - mean * mean).coerceAtLeast(0.0))
        // Toppen er allerede litt tonet, så bare lyse/urolige partier krever hjelp
        return (((mean - 0.28) / 0.35) + std * 1.8).toFloat().coerceIn(0f, 1f)
    }

    /** Glir over til nye farger i stedet for å hoppe. */
    private fun animateTheme(target: Ambient.Theme) {
        themeAnim?.cancel(); Ambient.accentTo.value = target.accent
        val from = Ambient.theme.value
        themeAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = FADE_MS
            addUpdateListener {
                val t = Ambient.blend(from, target, it.animatedValue as Float)
                Ambient.theme.value = t
                Ambient.accent.value = t.accent
            }
            start()
        }
    }

    private fun Float.px() = this * resources.displayMetrics.density

    private companion object {
        /** Bytte av cover. Kortet ned fra 1,1 s (eier, 23. desember 2026), til samme tid som fargene bruker. */
        const val FADE_MS = 800L
        /** Så fort gjøres en overgang ferdig når neste cover alt venter. */
        const val HURRY_MS = 350L
        /** Så lenge beholdes det gamle coveret når den nye sangen kommer uten (MediaListener prøver igjen etter 2,5 s). */
        const val COVER_WAIT_MS = 3000L
    }
}
