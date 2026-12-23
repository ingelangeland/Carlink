package no.carlink

/** Bare til laboratoriet: en lang liste med klikkbare rader som forteller hvor langt den har rullet, og om noe ble trykket eller åpnet. */
class LabList : android.app.Activity() {
    override fun onCreate(b: android.os.Bundle?) {
        super.onCreate(b)
        val v = android.widget.ScrollView(this)
        val c = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.VERTICAL }
        for (i in 0 until 700) c.addView(object : android.widget.TextView(this) {
            override fun setPressed(p: Boolean) { if (p && !isPressed) android.util.Log.i("LAB", "PRESSED $i"); super.setPressed(p) }
        }.apply { text = "row $i"; height = 80; setBackgroundResource(android.R.drawable.list_selector_background)
            setOnClickListener { android.util.Log.i("LAB", "CLICK $i") } })
        v.addView(c); setContentView(v)
        v.setOnScrollChangeListener { _, _, y, _, _ -> android.util.Log.i("LAB", "Y $y") }
        v.post { v.scrollTo(0, 25_000) }
    }
}
