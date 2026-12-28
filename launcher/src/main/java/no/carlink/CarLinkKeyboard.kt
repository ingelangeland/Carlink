package no.carlink

import android.content.Context
import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * CarLinks eget skjermtastatur (eier, 12. desember): store taster for joysticken, samme mørke stil som varslene.
 * T9: ett trykk per bokstav, ordforslag over tastene. ABC: flere trykk per bokstav (2-2 = b). 123: tall.
 * Vises alltid – også når Android tror bilens knapper er et fysisk tastatur.
 */
class CarLinkKeyboard : InputMethodService() {
    /** Slutten på en setning (punktum, ?, ! og mellomrom): laget én gang, ikke ved hvert tastetrykk. */
    private val SENTENCE_END = Regex("[.?!]\\s$")
    private enum class Mode(val label: String) { T9("T9"), ABC("ABC"), NUM("123") }
    private enum class Caps { NONE, ONCE, ALL }

    private val main = Handler(Looper.getMainLooper())
    private lateinit var ctx: Context
    private var mode = Mode.T9
    private var caps = Caps.ONCE
    private var lang = "NO"
    private var info: EditorInfo? = null

    // T9: tastene for ordet du holder på med, og hvilket forslag som er valgt
    private var seq = ""
    private var pick = 0
    private var words: List<String> = emptyList()
    // ABC: siste tast og hvor mange ganger den er trykket
    private var abcKey = ' '
    private var abcCount = 0
    private val abcDone = Runnable { finishAbc() }

    private var suggestions: LinearLayout? = null
    /** Setter teksten på tasten. */
    private var modeKey: ((String) -> Unit)? = null
    private var actionKey: ((String) -> Unit)? = null
    private var capsKey: ((String) -> Unit)? = null
    /** Samme stil som telefon og Messages. Null i den originale Classic. */
    private var skin: KeySkin? = null

    companion object {
        private val letters = mapOf('1' to ".,?!'-", '2' to "abcæå", '3' to "def", '4' to "ghi", '5' to "jkl", '6' to "mnoø",
            '7' to "pqrs", '8' to "tuv", '9' to "wxyz", '0' to " ")
        private const val GREEN = 0xFF28AA50.toInt()
        private const val TILE = 0x1EFFFFFF
        private const val TILE_LIT = 0x42FFFFFF
        private const val GREEN_LIT = 0xFF3CC869.toInt()
        /** Er CarLink-tastaturet framme nå? Musepekeren tar da ikke tastefokuset (det lukket tastaturet, loggen 12. desember 22:08). */
        @Volatile var showing = false
        /** Når tastaturet sist ble skjult – musepekeren venter litt (appen kan vise det igjen med en gang). */
        @Volatile var hiddenAt = 0L
        /** Er dette tastaturet det som er valgt på skjermen? */
        var alive = false; private set
        /** Når du sist trykket Hide. */
        var hidAt = 0L; private set
        /** Feltet det skrives i (app og nummer, aldri innhold), og når det kom i gang. Leses bare fra skjermtråden, som resten her. */
        var app: String? = null; private set
        var field = ""; private set
        var startedAt = 0L; private set
        /** Er det et tekstfelt i den andre enden? */
        var inText = false; private set
        private var me = java.lang.ref.WeakReference<CarLinkKeyboard>(null)
        /** Bort med tastaturet, uten å skrive noe mer: en annen side er framme. */
        fun close() { me.get()?.leave() }
        private var face = java.lang.ref.WeakReference<View>(null)
        private val at = IntArray(2)
        /** Er dette stedet på tastaturet? Vinduet er like bredt som skjermen, også der feltet er tonet ut. */
        fun covers(y: Float): Boolean {
            val v = face.get()?.takeIf { showing && it.isAttachedToWindow } ?: return false
            v.getLocationOnScreen(at); return y >= at[1] + KeyGrid.TOP_DP.dp       // over dette går trykket til appen
        }
    }

    override fun onCreate() { super.onCreate(); alive = true; me = java.lang.ref.WeakReference(this); ctx = UiScale.wrap(this); lang = prefs().getString("kbLang", "NO") ?: "NO"
        // Ordlista lastes i bakgrunnen, så første tastetrykk ikke venter
        KeyboardWords.preload(this, lang) }

    /** Alltid vis tastaturet, også når Android tror et fysisk tastatur er koblet til (bilens knapper). */
    @android.annotation.SuppressLint("MissingSuperCall")   // med vilje: standarden (super) svarer nei når bilens knapper teller som tastatur
    override fun onEvaluateInputViewShown(): Boolean = true
    override fun onEvaluateFullscreenMode(): Boolean = false

    /**
     * Android spør tastaturet om det vil vises når en app ber om det. Med «fysisk tastatur» koblet til (bilens knapper) svarer
     * standarden nei – da kom tastaturet aldri (loggen 12. desember 21:42). Vi svarer alltid ja.
     */
    override fun onShowInputRequested(flags: Int, configChange: Boolean): Boolean = true

    private var lastLog = ""
    private fun log(what: String) {
        val pkg = info?.packageName ?: "?"
        val line = "$what in $pkg"
        if (line != lastLog) { lastLog = line; AppLog.i("keyboard", line) }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (PhoneSkin.on(ctx) != (skin != null)) setInputView(onCreateInputView())          // temaet er byttet
        skin?.shown()
        showing = true
        if (!restarting) startedAt = android.os.SystemClock.uptimeMillis()
        KeyLight.keyboard(area)
        JoyMouseService.instance?.keyboardUp()
        log("shown (${mode.label})")
    }

    override fun onFinishInputView(finishingInput: Boolean) { super.onFinishInputView(finishingInput); showing = false; hiddenAt = android.os.SystemClock.uptimeMillis(); log("hidden"); KeyLight.keyboard(null)
        JoyMouseService.instance?.keyboardGone(asked); asked = false; tellStopped() }
    override fun onDestroy() { super.onDestroy(); alive = false; KeyLight.keyboard(null); if (showing) { showing = false; hiddenAt = android.os.SystemClock.uptimeMillis(); JoyMouseService.instance?.keyboardGone(true) } }
    /** Hide er trykket. */
    private var asked = false

    // ---- Bilens Tab/Enter (se [TypingKeys]). Det tastaturet selv sender til feltet, går ikke denne veien
    private var stopped = 0
    private fun carKey(code: Int, e: KeyEvent): Boolean {
        if (!TypingKeys.stop(code, showing, if (currentInputStarted) info?.inputType ?: 0 else 0)) return false
        if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) stopped++
        return true
    }
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean = carKey(keyCode, event) || super.onKeyDown(keyCode, event)
    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean = carKey(keyCode, event) || super.onKeyUp(keyCode, event)
    /** Én samlet linje når tastaturet går bort. Aldri hva som ble skrevet. */
    private fun tellStopped() {
        val layer = JoyMouseService.typingStopped
        if (stopped + layer > 0) AppLog.i("keyboard", "Tab/Enter from the car stopped: $layer by the mouse layer, $stopped by the keyboard")
        stopped = 0; JoyMouseService.typingStopped = 0
    }

    override fun onCreateInputView(): View = runCatching { buildView() }.getOrElse {
        AppLog.w("keyboard", "could not draw the keyboard: ${it.javaClass.simpleName}: ${it.message?.take(120)}")
        View(ctx)
    }

    private fun buildView(): View {
        window.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        // Smalere og høyere taster (eier, 12. desember), og alt litt større (eier, 28. desember: «litt større og lettere å treffe tastene»)
        val h = (resources.displayMetrics.heightPixels * KeyGrid.HEIGHT).toInt()
        // Det mørke feltet toner bare ut oppover og til sidene – nederst går det helt ut, så nederste rad er like tydelig (eier, 12. desember)
        val s = if (PhoneSkin.on(ctx)) KeySkin(ctx) else null; skin = s
        val edge = 70.dp
        val soft = SoftPanel(edge.toFloat(), peak = 250, glowY = 0.6f, glow = 35)
        val root = KeyArea(ctx).apply {
            skin = s; tall = h
            if (s != null) s.behind(this) else background = object : android.graphics.drawable.Drawable() {
                // Like bred overgang på sidene som øverst, rundt tastene (eier, 12. desember)
                override fun draw(c: android.graphics.Canvas) {
                    val kw = (resources.displayMetrics.widthPixels * KeyGrid.WIDTH).toInt(); val l = bounds.centerX() - kw / 2 - edge
                    soft.setBounds(l, bounds.top, l + kw + edge * 2, bounds.bottom + edge * 2); soft.draw(c)
                }
                override fun setAlpha(a: Int) = soft.setAlpha(a)
                override fun setColorFilter(cf: android.graphics.ColorFilter?) = soft.setColorFilter(cf)
                @Deprecated("Deprecated in Java") override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
            }
        }
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(0, KeyGrid.TOP_DP.dp, 0, 6.dp) }
        root.addView(col, FrameLayout.LayoutParams((resources.displayMetrics.widthPixels * KeyGrid.WIDTH).toInt(), h, Gravity.CENTER_HORIZONTAL))
        // Forslag
        val sugg = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        suggestions = sugg; root.words = sugg
        col.addView(HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false; addView(sugg) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 41.dp).apply { bottomMargin = 6.dp })
        // Taster: 3 kolonner tall og en kolonne med funksjoner
        val grid = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        col.addView(grid, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val keys = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        grid.addView(keys, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 3f))
        listOf("123", "456", "789", "*0#").forEach { row ->
            keys.addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                row.forEachIndexed { i, d -> addView(key(d, root), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { if (i > 0) leftMargin = 6.dp }) }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply { bottomMargin = 6.dp })
        }
        val side = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        grid.addView(side, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { leftMargin = 12.dp })
        fun sideKey(text: String, bg: Int = TILE, icon: String? = null, click: () -> Unit, long: (() -> Unit)? = null): (String) -> Unit {
            val set: (String) -> Unit
            val v: View = if (s != null) { val t = s.Text(text); set = { t.now = it }; s.word(t, bg == GREEN, icon).also { root.add(it) } }
                else ctx.label(if (icon != null) "⌫  $text" else text, 18.5f, Color.WHITE, true).apply { gravity = Gravity.CENTER; lights(root, this, bg); set = { this.text = it } }
            v.setOnClickListener { click() }; long?.let { l -> v.setOnLongClickListener { l(); true } }
            side.addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply { bottomMargin = 6.dp })
            return set
        }
        sideKey("Delete", icon = PhoneSkin.ERASE, click = { delete() }, long = { clearWord() })
        modeKey = sideKey("", click = { nextMode() }, long = { switchLang() })
        sideKey(if (s != null) "Hide" else "⌄  Hide", click = { commitAll(); asked = true; hidAt = android.os.SystemClock.uptimeMillis(); requestHideSelf(0) })
        actionKey = sideKey("Enter", GREEN, click = { action() })
        showState()
        face = java.lang.ref.WeakReference(root); area = root
        return root
    }

    /** Bare tastene tar plass i appen – det tonede feltet over dem ligger over appen. */
    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        val top = outInsets.contentTopInsets + KeyGrid.TOP_DP.dp
        outInsets.contentTopInsets = top; outInsets.visibleTopInsets = top
    }

    private var area: KeyArea? = null
    /** Tasten lyser svakt når prikken er over eller nærmest den. */
    private fun lights(root: KeyArea, v: View, bg: Int) {
        val f = rounded(bg, 22); v.background = f
        root.add(v, f, bg, if (bg == GREEN) GREEN_LIT else TILE_LIT)
    }

    private fun key(d: Char, root: KeyArea): View {
        val sub = when (d) { '*' -> "⇧ Aa"; '0' -> "space"; '#' -> "123"; else -> letters[d] ?: "" }
        val s = skin
        if (s != null) { val t = s.Text(sub); if (d == '*') capsKey = { t.now = it }; return works(d, s.number(d, t).also { root.add(it) }) }
        return works(d, LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(18.dp, 0, 10.dp, 0)
            lights(root, this, TILE)
            addView(ctx.label(d.toString(), 23f, Color.WHITE, true).apply { includeFontPadding = false })
            val t = ctx.label(sub, 15.5f, Color.WHITE).apply { includeFontPadding = false; setPadding(12.dp, 0, 0, 0); maxLines = 1 }
            addView(t); if (d == '*') capsKey = { t.text = it }
        })
    }

    private fun works(d: Char, v: View) = v.apply {
        setOnClickListener { press(d) }
        setOnLongClickListener { if (d.isDigit()) { commitAll(); type(d.toString()) } else if (d == '0') { commitAll(); type("0") }; true }
    }

    // ------------------------------------------------------------------ oppstart

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        val samePkg = attribute?.packageName == info?.packageName
        info = attribute; app = attribute?.packageName; field = "$app/${attribute?.fieldId}/${attribute?.inputType}"; inText = (attribute?.inputType ?: 0) != 0
        // Appen kan starte feltet på nytt for hver bokstav (Maps gjør det for å oppdatere søkeforslag). Da beholdes ordet du holder
        // på med, så lenge teksten foran markøren fortsatt slutter med det vi skrev (loggen 12. desember 22:35).
        val keep = restarting && samePkg && shown.isNotEmpty() &&
            currentInputConnection?.getTextBeforeCursor(shown.length, 0)?.toString() == shown
        if (keep) { showState(); return }
        if ((attribute?.inputType ?: 0) != 0) log("text field")
        seq = ""; words = emptyList(); pick = 0; abcKey = ' '; abcCount = 0; shown = ""
        val cls = (attribute?.inputType ?: 0) and InputType.TYPE_MASK_CLASS
        mode = when (cls) {
            InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE, InputType.TYPE_CLASS_DATETIME -> Mode.NUM
            else -> if (prefs().getString("kbMode", "T9") == "ABC") Mode.ABC else Mode.T9
        }
        val variation = (attribute?.inputType ?: 0) and InputType.TYPE_MASK_VARIATION
        val noCaps = variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS || variation == InputType.TYPE_TEXT_VARIATION_URI ||
            variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
        caps = if (noCaps || cls != InputType.TYPE_CLASS_TEXT) Caps.NONE else Caps.ONCE
        showState()
    }

    override fun onFinishInput() { inText = false; commitAll(); super.onFinishInput() }

    // ------------------------------------------------------------------ taster

    private fun press(d: Char) {
        when (d) {
            '*' -> { caps = when (caps) { Caps.NONE -> Caps.ONCE; Caps.ONCE -> Caps.ALL; Caps.ALL -> Caps.NONE }; showState(); refreshWord() }
            '#' -> { commitAll(); mode = if (mode == Mode.NUM) (if (prefs().getString("kbMode", "T9") == "ABC") Mode.ABC else Mode.T9) else Mode.NUM; showState() }
            else -> when (mode) {
                Mode.NUM -> type(d.toString())
                Mode.ABC -> abc(d)
                Mode.T9 -> t9(d)
            }
        }
    }

    private fun applyCaps(s: String): String = when (caps) {
        Caps.ALL -> s.uppercase()
        Caps.ONCE -> s.replaceFirstChar { it.uppercase() }
        Caps.NONE -> s
    }

    private fun afterLetter() { if (caps == Caps.ONCE) { caps = Caps.NONE; showState() } }

    private fun type(s: String) { currentInputConnection?.commitText(s, 1) }

    /**
     * Teksten for ordet (T9) eller bokstaven (ABC) du holder på med. Skrives som vanlig tekst og byttes ut ved å slette det vi
     * skrev sist – ikke som «midlertidig» tekst, som apper kan nullstille når de starter feltet på nytt.
     */
    private var shown = ""
    /** Kom ordforslagene fra ordboka (ikke bare første bokstav på hver tast)? */
    private var fromDict = false

    /** ABC: ordet foran markøren er ferdig – husk det, så det kommer som forslag i T9 senere. */
    private var abcTyped = false
    private fun learnLastWord() {
        if (!abcTyped) return
        abcTyped = false
        val before = currentInputConnection?.getTextBeforeCursor(40, 0)?.toString() ?: return
        val w = before.takeLastWhile { it.isLetter() }
        if (w.length > 1) KeyboardWords.learn(this, w, lang)
    }

    private fun replaceShown(text: String) {
        val ic = currentInputConnection ?: return
        ic.beginBatchEdit()
        if (shown.isNotEmpty() && ic.getTextBeforeCursor(shown.length, 0)?.toString() == shown) ic.deleteSurroundingText(shown.length, 0)
        if (text.isNotEmpty()) ic.commitText(text, 1)
        ic.endBatchEdit()
        shown = text
    }

    // ---- T9

    private fun t9(d: Char) {
        if (d == '0') { commitWord(); type(" "); autoCaps(); return }
        if (d == '1') { commitWord(); abcKey = ' '; abc('1'); return }
        // Et tegn fra 1-tasten kan stå «åpent» (flere trykk): lukk det først, ellers ble det slettet av ordet som kom etter
        finishAbc()
        seq += d; pick = 0
        refreshWord()
    }

    private fun refreshWord() {
        if (seq.isEmpty()) { showSuggestions(emptyList()); return }
        val found = KeyboardWords.lookup(this, seq, lang)
        fromDict = found.isNotEmpty()
        words = found.ifEmpty { listOf(fallback(seq)) }
        if (pick >= words.size) pick = 0
        replaceShown(capsFor(words[pick]))
        showSuggestions(words)
    }

    /** Ingen ord passer: vis første bokstav på hver tast (så du ser hva du har tastet). */
    private fun fallback(s: String) = s.map { letters[it]?.first() ?: it }.joinToString("")

    private fun capsFor(w: String) = if (caps == Caps.NONE) w else applyCaps(w)

    private fun commitWord() {
        if (seq.isEmpty()) return
        val w = capsFor(words.getOrElse(pick) { fallback(seq) })
        if (w != shown) replaceShown(w)
        // Bare ekte ord huskes – ikke «rotord» (første bokstav på hver tast) når ingenting passet
        if (fromDict) KeyboardWords.learn(this, w, lang)
        seq = ""; words = emptyList(); pick = 0; shown = ""; showSuggestions(emptyList()); afterLetter()
    }

    private fun chooseSuggestion(i: Int) {
        if (mode == Mode.T9 && seq.isNotEmpty()) { pick = i; commitWord(); type(" "); autoCaps() }
    }

    // ---- ABC (flere trykk)

    private fun abc(d: Char) {
        val set = letters[d] ?: return
        main.removeCallbacks(abcDone)
        if (d == abcKey) abcCount++ else {
            finishAbc()
            if (mode == Mode.ABC && (d == '0' || d == '1')) learnLastWord()     // mellomrom eller tegn: ordet er ferdig
            abcKey = d; abcCount = 0
        }
        val c = set[abcCount % set.length].toString()
        if (d in '2'..'9') abcTyped = true
        replaceShown(if (d == '0') c else capsFor(c))
        main.postDelayed(abcDone, 900)
    }

    private fun finishAbc() {
        main.removeCallbacks(abcDone)
        if (abcKey == ' ') return
        shown = ""
        if (abcKey in '2'..'9') afterLetter()
        abcKey = ' '; abcCount = 0
    }

    /** Ordet du holdt på med, står som det er i feltet. Det glemmes her, så ingenting skrives idet feltet lukkes. */
    private fun leave() {
        main.removeCallbacks(abcDone); seq = ""; words = emptyList(); pick = 0; shown = ""; abcKey = ' '; abcCount = 0; abcTyped = false
        showSuggestions(emptyList())
        asked = true; requestHideSelf(0)
    }

    private fun commitAll() { finishAbc(); if (mode == Mode.ABC) learnLastWord(); commitWord() }

    /** Stor forbokstav etter punktum, spørsmålstegn og utropstegn. */
    private fun autoCaps() {
        if (caps != Caps.NONE) return
        val before = currentInputConnection?.getTextBeforeCursor(3, 0)?.toString() ?: return
        if (before.isEmpty() || SENTENCE_END.containsMatchIn(before)) { caps = Caps.ONCE; showState() }
    }

    /** Ett tegn, etter regelen i [DeleteKey]. */
    private fun delete() {
        val word = mode == Mode.T9 && seq.isNotEmpty(); val letter = abcKey != ' '
        val ic = currentInputConnection
        when (DeleteKey.what(word, letter, !word && !letter && !ic?.getSelectedText(0).isNullOrEmpty(), info?.inputType ?: 0)) {
            DeleteKey.Do.WORD -> { seq = seq.dropLast(1); pick = 0; if (seq.isEmpty()) { replaceShown(""); showSuggestions(emptyList()) } else refreshWord() }
            DeleteKey.Do.LETTER -> { main.removeCallbacks(abcDone); replaceShown(""); abcKey = ' '; abcCount = 0 }
            DeleteKey.Do.MARKED -> ic?.commitText("", 1)
            DeleteKey.Do.TEXT -> if (ic != null) DeleteKey.text({ ic.deleteSurroundingTextInCodePoints(1, 0) }) { deleteByKey(ic) }
            DeleteKey.Do.KEY -> if (ic != null) deleteByKey(ic)
        }
    }
    private fun deleteByKey(ic: android.view.inputmethod.InputConnection) {
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL)); ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
    }

    /** Langt trykk på Delete: hele ordet du holder på med (eller ordet foran markøren). */
    private fun clearWord() {
        if (seq.isNotEmpty()) { seq = ""; words = emptyList(); replaceShown(""); showSuggestions(emptyList()); return }
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(40, 0)?.toString() ?: return
        val n = before.length - before.trimEnd().length + before.trimEnd().takeLastWhile { !it.isWhitespace() }.length
        if (n > 0) ic.deleteSurroundingText(n, 0)
    }

    private fun nextMode() {
        commitAll()
        mode = when (mode) { Mode.T9 -> Mode.ABC; Mode.ABC -> Mode.NUM; Mode.NUM -> Mode.T9 }
        if (mode != Mode.NUM) prefs().edit().putString("kbMode", mode.name).apply()
        showState()
    }

    private fun switchLang() {
        commitAll()
        lang = if (lang == "NO") "EN" else "NO"
        KeyboardWords.preload(this, lang)
        prefs().edit().putString("kbLang", lang).apply(); showState()
    }

    /** Den grønne knappen: det appen ber om (Search, Go, Send, Next, Done) – ellers ny linje. */
    private fun action() {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - actionAt < 200) return            // forrige trykk er på vei
        actionAt = now
        commitAll()
        // Har musas lag tastene, slipper det dem først, så appen kan gå til neste felt
        if (JoyMouseService.instance?.typingPress({ ms, go -> main.postDelayed(go, ms) }) { perform() } != true) perform()
    }
    private var actionAt = 0L
    private fun perform() {
        val ic = currentInputConnection ?: return
        val a = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val noEnter = (info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
        if (a != EditorInfo.IME_ACTION_NONE && a != EditorInfo.IME_ACTION_UNSPECIFIED && !noEnter) ic.performEditorAction(a)
        else { ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)); ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER)) }
    }

    // ------------------------------------------------------------------ visning

    private fun showState() {
        modeKey?.invoke("$lang  ·  ${mode.label}")
        capsKey?.invoke(when (caps) { Caps.NONE -> "⇧ aa"; Caps.ONCE -> "⇧ Aa"; Caps.ALL -> "⇧ AA" })
        val a = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        actionKey?.invoke(when (a) {
            EditorInfo.IME_ACTION_SEARCH -> "Search"; EditorInfo.IME_ACTION_GO -> "Go"; EditorInfo.IME_ACTION_SEND -> "Send"
            EditorInfo.IME_ACTION_NEXT -> "Next"; EditorInfo.IME_ACTION_DONE -> "Done"; else -> "Enter"
        })
    }

    private fun showSuggestions(list: List<String>) {
        val row = suggestions ?: return
        row.removeAllViews()
        val s = skin
        if (s != null) { list.forEachIndexed { i, w -> row.addView(s.suggestion(capsFor(w), i == pick) { chooseSuggestion(i) }) }; return }
        list.forEachIndexed { i, w ->
            row.addView(ctx.label(capsFor(w), 18.5f, Color.WHITE, true).apply {
                gravity = Gravity.CENTER; setPadding(18.dp, 0, 18.dp, 0)
                background = rounded(if (i == pick) GREEN else TILE, 19)
                setOnClickListener { chooseSuggestion(i) }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT).apply { rightMargin = 8.dp })
        }
    }
}
