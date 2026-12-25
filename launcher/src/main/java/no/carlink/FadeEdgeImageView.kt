package no.carlink

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import androidx.appcompat.widget.AppCompatImageView

/** Bilde der venstre kant (og litt av bunnen) tones gradvis ut, så det glir inn i bakgrunnen. */
class FadeEdgeImageView(ctx: Context) : AppCompatImageView(ctx) {

    var fadeLeft = 0.38f
    var fadeBottom = 0.18f

    private var shown: Bitmap? = null
    private var old: Bitmap? = null
    private val oldPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val oldMatrix = Matrix()

    /** Så mye svart over bildet (Album cover dimming i Showroom), 0–1. Følger de tonede kantene. */
    var dim = 0f
        set(v) { if (field != v) { field = v; invalidate() } }

    /** Slipp bildet. */
    fun clear() { shown = null; old = null; imageAlpha = 255; setImageDrawable(null) }

    /** Bytt bilde uten overgang (samme motiv i bedre oppløsning). */
    fun replace(b: Bitmap) { shown = b; setImageBitmap(b) }

    /** Nytt bilde: det gamle ligger helt dekkende under mens det nye tones inn, så ingenting bak skinner gjennom. Følg opp med [cross]. */
    fun next(b: Bitmap) { old = shown; replace(b); cross(0f) }

    /** Hvor langt overgangen er kommet (0–1). */
    fun cross(p: Float) {
        if (p >= 1f) old = null
        imageAlpha = if (old == null) 255 else (p * 255).toInt().coerceIn(0, 255)
        invalidate()
    }

    /** Samme utsnitt som CENTER_CROP. */
    private fun drawOld(canvas: Canvas, b: Bitmap) {
        val s = maxOf(width / b.width.toFloat(), height / b.height.toFloat())
        oldMatrix.setScale(s, s)
        oldMatrix.postTranslate((width - b.width * s) / 2, (height - b.height * s) / 2)
        canvas.drawBitmap(b, oldMatrix, oldPaint)
    }

    private val mask = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private var leftShader: Shader? = null
    private var bottomShader: Shader? = null

    init {
        // Eget grafikklag: kantene tones ut én gang per bilde; etterpå koster det nesten ingenting
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        val fw = w * fadeLeft; val fh = h * fadeBottom
        leftShader = LinearGradient(0f, 0f, fw, 0f, 0x00000000, 0xFF000000.toInt(), Shader.TileMode.CLAMP)
        bottomShader = LinearGradient(0f, h - fh, 0f, h.toFloat(), 0xFF000000.toInt(), 0x33000000, Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        if (width == 0 || height == 0) return
        old?.let { drawOld(canvas, it) }
        super.onDraw(canvas)
        if (dim > 0f) canvas.drawColor((dim * 255).toInt() shl 24, PorterDuff.Mode.SRC_ATOP)
        mask.shader = leftShader
        canvas.drawRect(0f, 0f, width * fadeLeft, height.toFloat(), mask)
        val fh = height * fadeBottom
        mask.shader = bottomShader
        canvas.drawRect(0f, height - fh, width.toFloat(), height.toFloat(), mask)
    }
}
