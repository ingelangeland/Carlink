package no.carlink

import android.content.Context
import android.graphics.Canvas
import android.widget.FrameLayout

/**
 * Alt som ligger bak menyene. Mens en meny dekker hele skjermen med sitt ferdige, uskarpe bilde, tegnes ikke
 * innholdet bak (det synes jo ikke). Knapper, data og klikk virker som før – bare selve tegningen hviler.
 */
class CoverableFrame(ctx: Context) : FrameLayout(ctx) {
    var covered = false
        set(v) { if (field != v) { field = v; invalidate() } }

    override fun dispatchDraw(canvas: Canvas) { if (!covered) super.dispatchDraw(canvas) }
}
