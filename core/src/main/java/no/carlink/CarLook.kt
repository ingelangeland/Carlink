package no.carlink

import android.content.Context

/**
 * Utseendet på bilskjermen (Settings → Screen → Look, PLAN 2.27). Én lagret verdi, og bare dette stedet svarer på hvilket som gjelder.
 * En skjerm bygges med det utseendet som gjelder da; byttes det, bygges CarLink på nytt (ReceiverActivity), så bare det valgte ligger i minnet.
 */
enum class CarLook(val label: String) {
    CLASSIC("Classic"), SHOWROOM("Showroom");

    companion object {
        const val KEY = "look"
        /** Hvor mye coveret dempes på hjemmeskjermen, 0–100 %. Gjelder bare Showroom, som de to under. */
        const val COVER_DIM = "coverDim"
        const val COVER_DIM_DEFAULT = 30
        const val COVER_DIM_STEP = 5
        const val COVER_DIM_MAX = 100
        /** 0 = Colour, 1 = White. */
        const val ICON_COLOURS = "iconColours"
        val iconColours = listOf("Colour", "White")
        /** 0 = Soft dark, 1 = Outline. */
        const val ICON_BACKGROUND = "iconBackground"
        val iconBackgrounds = listOf("Soft dark", "Outline")

        /** Hvilken innstillingsmeny Classic har: 0 = den originale, 1 = den nye (den samme som i Showroom, men mot høyre). */
        const val MENU_STYLE = "menuStyle"

        /** Theme er ett valg for eieren (26. desember 2026), men lagres som før i [KEY] og [MENU_STYLE], så dagens valg overlever oppdateringen. */
        val themes = listOf("Classic", "Classic with new menu", "Showroom")
        fun theme(look: CarLook, menuStyle: Int) = if (look == SHOWROOM) 2 else if (menuStyle == 1) 1 else 0
        /** Det som skal lagres for et valg. null = menyvalget blir som det er (det betyr ingenting i Showroom). */
        fun stored(theme: Int): Pair<CarLook, Int?> = if (theme == 2) SHOWROOM to null else CLASSIC to theme
        fun theme(ctx: Context) = theme(of(ctx), ctx.prefs().getInt(MENU_STYLE, 0))
        fun choose(ctx: Context, theme: Int) = stored(theme).let { (look, menu) ->
            ctx.prefs().edit().putString(KEY, look.name).apply { if (menu != null) putInt(MENU_STYLE, menu) }.apply() }

        /** Ukjent eller ingenting lagret = Classic. */
        fun read(stored: String?) = entries.firstOrNull { it.name == stored } ?: CLASSIC
        fun of(ctx: Context) = read(ctx.prefs().getString(KEY, null))
        fun showroom(ctx: Context) = of(ctx) == SHOWROOM

        /** Classic med den nye menyen. */
        fun newMenu(ctx: Context) = !showroom(ctx) && ctx.prefs().getInt(MENU_STYLE, 0) == 1

        /** Nærmeste hele steg innenfor 0–100. */
        fun dimStep(value: Int) = (value.coerceIn(0, COVER_DIM_MAX) + COVER_DIM_STEP / 2) / COVER_DIM_STEP * COVER_DIM_STEP
        fun coverDim(ctx: Context) = dimStep(ctx.prefs().getInt(COVER_DIM, COVER_DIM_DEFAULT))
        fun whiteIcons(ctx: Context) = ctx.prefs().getInt(ICON_COLOURS, 0) == 1
        fun outlineIcons(ctx: Context) = ctx.prefs().getInt(ICON_BACKGROUND, 0) == 1
    }
}
