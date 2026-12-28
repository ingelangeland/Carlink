package no.carlink

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.hypot

/**
 * Felles «glass»-lag for app-oversikten og innstillingene, så de ser og oppfører seg likt:
 *  - skjermen bak blir uskarp og røykfarget i coverets mørke farge (lysere i midten, mørkere mot kanten)
 *    (eller, med [dimOnly], bare mørkere – slik som bak samtalevinduet og dørvarselet)
 *  - innholdet toner inn med en liten zoom
 *  - trykk utenfor innholdet lukker
 * Med [floor] (utseendet Showroom) dekker et tett gulv skjermen bak: da lages ikke noe uskarpt bilde, og innholdet bare toner inn.
 */
abstract class GlassOverlay(ctx: Context, private val blurTarget: View, private val dimOnly: Boolean = false,
                            private val floor: android.graphics.drawable.Drawable? = null,
                            /** Hvor mye skjermen bak dempes med [dimOnly]. 0 = den som arver, tegner dempingen selv. */ shade: Int = SoftPanel.DIM) : ScopedFrame(ctx) {

    companion object {
        private var openCount = 0
        /** De åpne flatene (se [hideBehind]). */
        private val hiding = ArrayList<GlassOverlay>(2)
        private val opened = ArrayList<GlassOverlay>(2)
        /** Den som er åpnet sist, eller null. */
        internal fun top(): View? = opened.lastOrNull()
        /** Dekker en meny hjemmeskjermen nå? (Da skal skiltet på den heller ikke tegnes oppå dempingen, se [SignOver].) */
        fun covering() = opened.any { !it.dimOnly || it.coversAll }
    }

    var isOpen = false
        private set
    /** Dekker hele skjermen selv om den bare demper (Phone menu size: Full screen). */
    protected open val coversAll get() = false

    /** Selve innholdet (panelet) som toner inn/ut. Settes av subklassen. */
    protected abstract val body: View

    private val smoke = View(ctx)
    /** Android 9–11 har ikke innebygd uskarphet: der brukes et lite, uskarpt bilde av skjermen bak. */
    private val frost = android.widget.ImageView(ctx).apply {
        scaleType = android.widget.ImageView.ScaleType.FIT_XY
        alpha = 0f
    }
    private val oldAndroid = Build.VERSION.SDK_INT < 31
    private val smokeBg = GradientDrawable().apply { gradientType = GradientDrawable.RADIAL_GRADIENT }
    private var anim: ValueAnimator? = null
    private var progress = 0f
    private var blurStep = -1

    init {
        visibility = INVISIBLE
        isClickable = true                      // fanger trykk så de ikke går til skjermen bak
        setOnClickListener { close() }          // trykk utenfor innholdet lukker
        if (floor != null) smoke.background = floor else if (dimOnly) smoke.setBackgroundColor(shade) else smoke.background = smokeBg
        if (oldAndroid && floor == null) addView(frost, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(smoke, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    override fun onStart(scope: CoroutineScope) {
        scope.launch { Ambient.theme.collect { applySmoke(it); onTheme(it) } }
    }

    protected open fun onTheme(t: Ambient.Theme) {}
    protected open fun onOpening() {}
    protected open fun onClosing() {}
    /** Helt borte (etter at den har tonet ut). */
    protected open fun onClosed() {}
    /** Hvor langt den har kommet med å åpne seg (0–1), for det som skal tone sammen med innholdet. */
    protected open fun onProgress(p: Float) {}

    fun open() {
        if (isOpen) return
        isOpen = true; opened += this; Hover.forget()
        cover(false)                           // en annen meny kan ha satt bakgrunnen på pause
        if (oldAndroid && !dimOnly && floor == null) snapshotBehind()
        visibility = VISIBLE
        hideBehind(true)
        onOpening()
        openCount++; Ambient.overlayOpen = true
        animateTo(1f, 160)
    }

    fun close(immediate: Boolean = false) {
        if (!isOpen) return
        isOpen = false; opened -= this; Hover.forget()
        onClosing()
        openCount = (openCount - 1).coerceAtLeast(0); Ambient.overlayOpen = openCount > 0
        cover(false); hideBehind(false)
        if (immediate) { anim?.cancel(); setProgress(0f); visibility = INVISIBLE; frost.setImageDrawable(null); onClosed(); return }
        animateTo(0f, 130)
    }

    /** Tatt av skjermen mens den er åpen (utseendet eller tekststørrelsen byttes i menyen): regn den som lukket, ellers sto lydbølgen stille etterpå. */
    override fun onDetachedFromWindow() {
        close(immediate = true)
        super.onDetachedFromWindow()
    }

    private fun animateTo(target: Float, ms: Long) {
        anim?.cancel()
        // Innholdet animeres som ett ferdig bilde (grafikklag) i stedet for å tegnes på nytt hvert bilde
        body.setLayerType(LAYER_TYPE_HARDWARE, null)
        anim = ValueAnimator.ofFloat(progress, target).apply {
            duration = ms
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { setProgress(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: Animator) {
                    body.setLayerType(LAYER_TYPE_NONE, null)
                    // Menyen er helt åpen over et ferdig bilde: hvil tegningen av alt bak
                    if (isOpen && progress >= 0.999f && (floor != null || oldAndroid && frost.drawable != null)) cover(true)
                    if (!isOpen && progress <= 0.001f) { visibility = INVISIBLE; frost.setImageDrawable(null); onClosed() }
                }
            })
            start()
        }
    }

    /**
     * Den åpne flaten tar alle trykk: det som ligger bak, skal ikke stå i knappelisten musa henter. Ellers lyste den opp knapper på hjemmeskjermen bak
     * menyen (simuleringen 25. desember), og i Messages lyste ikke chattene som lå foran flisene for Maps og YouTube (bil-økten 28. desember).
     */
    private fun hideBehind(on: Boolean) {
        hiding.remove(this); if (on) hiding.add(this)
        // Ligger det en annen åpen flate der ennå, er alt bak fortsatt skjult
        blurTarget.importantForAccessibility =
            if (hiding.any { it.blurTarget === blurTarget }) IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else IMPORTANT_FOR_ACCESSIBILITY_AUTO
    }

    private fun cover(on: Boolean) { (blurTarget as? CoverableFrame)?.covered = on }

    /** p = 0 (skjult) … 1 (helt åpen): uskarphet, røyk og innhold følger hverandre. */
    private fun setProgress(p: Float) {
        progress = p
        smoke.alpha = p
        frost.alpha = p
        body.alpha = p
        val s = if (floor != null) 1f else 0.94f + 0.06f * p
        body.scaleX = s; body.scaleY = s
        onProgress(p)
        if (Build.VERSION.SDK_INT >= 31 && !dimOnly && floor == null) {
            // Uskarpheten oppdateres i 5 trinn: bakgrunnen står stille mellom trinnene → jevn animasjon
            val step = ceil(p * 5f).toInt().coerceIn(0, 5)
            if (step != blurStep) {
                blurStep = step
                val r = 26f * resources.displayMetrics.density * step / 5f
                blurTarget.setRenderEffect(if (step == 0) null else RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP))
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        smokeBg.gradientRadius = hypot(w.toFloat(), h.toFloat()) / 2f
    }

    /** Tegner skjermen bak i 1/8 størrelse og gjør den uskarp (raskt: ca. 240×90 punkter). */
    private fun snapshotBehind() {
        val w = blurTarget.width; val h = blurTarget.height
        if (w <= 0 || h <= 0) return
        val f = 8
        val bw = (w / f).coerceAtLeast(1); val bh = (h / f).coerceAtLeast(1)
        val bmp = runCatching { android.graphics.Bitmap.createBitmap(bw, bh, android.graphics.Bitmap.Config.ARGB_8888) }.getOrNull() ?: return
        runCatching {
            val c = android.graphics.Canvas(bmp)
            c.scale(bw.toFloat() / w, bh.toFloat() / h)
            blurTarget.draw(c)
            Blur.box(bmp, 3, 3)
            frost.setImageBitmap(bmp)
        }
    }

    private fun applySmoke(t: Ambient.Theme) {
        if (dimOnly || floor != null) return
        val d = Ambient.deep(t.dark)
        if (oldAndroid) {
            // Uten ekte uskarphet trengs litt tettere røyk for at teksten skal være lett å lese
            smokeBg.setColorsAt(
                intArrayOf(Ambient.alpha(d, 0x5C), Ambient.alpha(d, 0x6C), Ambient.alpha(d, 0xA8), Ambient.alpha(d, 0xD8)),
                floatArrayOf(0f, 0.38f, 0.72f, 1f),
            )
            return
        }
        // Nesten klart i midten, gradvis mørkere mot kanten («røykfarget», ikke svart)
        smokeBg.setColorsAt(
            intArrayOf(Ambient.alpha(d, 0x2E), Ambient.alpha(d, 0x38), Ambient.alpha(d, 0x8C), Ambient.alpha(d, 0xC4)),
            floatArrayOf(0f, 0.38f, 0.72f, 1f),
        )
    }
}
