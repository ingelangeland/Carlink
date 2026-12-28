package no.carlink

import android.app.Activity
import android.app.Dialog
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

/** Spørsmålene fra oppsettet og valglista. Begge kan rulles når skriften er stor, og lukkes med Tilbake eller et trykk ved siden av. */
object Ask {
    /** Et spørsmål: hovedknappen, og «Cancel» under. Rekkefølgen og vilkårene bestemmes av [SetupGuide]. */
    fun question(act: Activity, s: SetupGuide.Step, yes: () -> Unit, no: () -> Unit): Dialog = show(act, Gravity.CENTER) { d ->
        d.setOnCancelListener { no() }
        GlowBox(act, Accent.TURQUOISE).apply {
            setPadding(22.dp, 24.dp, 22.dp, 12.dp)
            addView(act.h2(s.title).apply { textSize = 23f })
            s.text.orEmpty().split("\n\n").forEachIndexed { i, t ->
                val name = Regex("\"(.+?)\"").find(t)?.groupValues?.get(1)       // navnet i anførsel vises uthevet i stedet
                addView(act.say(if (name == null) t else strong(t.replace("\"$name\"", name), name), 16f, Ink.WHITE, Ink.plain, 1.13f), lp(top = if (i == 0) 12 else 8))
            }
            addView(LitButton(act, s.button, Accent.TURQUOISE) { d.dismiss(); yes() }, lp(top = 18))
            addView(WordButton(act, "Cancel", Ink.GREY) { d.dismiss(); no() }, lp(w = WRAP, top = 6).apply { gravity = Gravity.CENTER_HORIZONTAL })
        }
    }

    /** En liste å velge fra, nederst på skjermen. [at] = det som er valgt nå. */
    fun pick(act: Activity, title: String, names: List<String>, at: Int, done: (Int) -> Unit): Dialog = show(act, Gravity.BOTTOM) { d ->
        GlowBox(act, Ink.BLUE, bottom = true).apply {
            setPadding(20.dp, 20.dp, 20.dp, 14.dp)
            addView(act.h2(title).apply { textSize = 23f }, lp(bottom = 6))
            names.forEachIndexed { i, n ->
                addView(Row(act, n, least = 58, tail = if (i != at) null else android.widget.ImageView(act).apply { setImageDrawable(GlyphIcon(Glyph.CHECK, 26, Ink.BLUE)) }).apply {
                    if (i == at) { this.title.setTextColor(0xFF9FD0FF.toInt()); contentDescription = "$n, chosen" }
                    press(10.dp.toFloat()); setOnClickListener { d.dismiss(); done(i) }
                })
            }
        }
    }

    private fun show(act: Activity, side: Int, box: (Dialog) -> GlowBox): Dialog {
        val d = Dialog(act, android.R.style.Theme_Translucent_NoTitleBar)
        val low = side == Gravity.BOTTOM
        val inner = box(d).apply { isClickable = true }                          // et trykk i boksen lukker den ikke
        val lane = Lane(act).apply { gravity = side; if (!low) setPadding(22.dp, 24.dp, 22.dp, 24.dp) else setPadding(0, 48.dp, 0, 0); addView(inner, LinearLayout.LayoutParams(MATCH, WRAP)) }
        lane.setOnClickListener { d.cancel() }
        val scroll = ScrollView(act).apply { isFillViewport = true; isVerticalScrollBarEnabled = false; overScrollMode = android.view.View.OVER_SCROLL_NEVER; addView(lane) }
        val all = FrameLayout(act).apply { setBackgroundColor(0xBB000000.toInt()); addView(scroll) }
        d.setContentView(all, ViewGroup.LayoutParams(MATCH, MATCH))
        val bottom = inner.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(all) { _, i ->
            val b = i.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            scroll.setPadding(b.left, b.top, b.right, if (low) 0 else b.bottom)
            if (low) inner.setPadding(inner.paddingLeft, inner.paddingTop, inner.paddingRight, bottom + b.bottom)
            WindowInsetsCompat.CONSUMED
        }
        d.window?.run {
            WindowCompat.setDecorFitsSystemWindows(this, false)
            @Suppress("DEPRECATION") run { statusBarColor = 0; navigationBarColor = 0 }
            addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            setLayout(MATCH, MATCH); setWindowAnimations(android.R.style.Animation_Dialog)
        }
        d.show()
        return d
    }
}
