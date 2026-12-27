package no.carlink

/**
 * Bilens meldinger («XCarBusLexusCar rxData: 57 12 …») gjort om til hva de betyr – uten Android, testet i CarFramesTest på
 * ekte meldinger fra bilen. Flyttet ut av JoyMouseService i 3.1.2 (oppdeling R2a): nøyaktig samme tolkning som før.
 * Hva CarLink *gjør* med meldingene (og om musa er på) bestemmes fortsatt i JoyMouseService.
 */
object CarFrames {
    /** Meldinger som er kjent og ikke skal noteres som nye. */
    val KNOWN_FRAMES = hashSetOf(0x57, 0x11, 0x30, 0x22, 0x0a)
    /** Rattknapper (21 02 XX): volum opp/ned, svar, legg på, forrige/neste. */
    val KNOWN_WHEEL = hashSetOf(0x01, 0x02, 0x04, 0x05, 0x10, 0x11)
    /** Knappene ved joysticken (22 02 XX): trykk, meny, rull opp/ned, hjem … */
    val KNOWN_STICK = hashSetOf(0x10, 0x2a, 0x32, 0x33, 0x34, 0x81, 0x82)

    /** Teksten etter «rxData:» fram til komma (tallene), eller null når linja ikke er en melding fra bilen. */
    fun payload(line: String): String? {
        val i = line.indexOf("rxData:")
        if (i < 0) return null
        val end = line.indexOf(',', i).let { if (it < 0) line.length else it }
        return line.substring(i + 7, end).trim()
    }

    /** Når bilens program skrev linja (logcat -v epoch: sekunder først), i ms. null = uten tid. */
    fun lineTime(line: String): Long? = line.trimStart().substringBefore(' ').toDoubleOrNull()?.takeIf { it > 0 }?.let { Math.round(it * 1000) }

    /** Tallene (heksadesimale); et tall som ikke kan leses blir -1. */
    fun bytes(parts: List<String>): IntArray = IntArray(parts.size) { parts[it].toIntOrNull(16) ?: -1 }

    // Hva meldingen gjelder for musa og knappene – én av disse per melding (krever minst 4 tall)
    const val OTHER = 0
    /** 57 … byte 8 = 0: stikka trykkes (CarLink tar fokus før bilens Enter kommer). [stickDown] sier om den er nede. */
    const val STICK_TOUCH = 1
    /** 57 … byte 8 = 0x10: stikkas posisjon, x i byte 12, y i byte 13. */
    const val POSITION = 2
    /** 22 02 XX YY: en knapp ved joysticken (ikke selve trykket): kode XX, 1 = ned, 0 = opp. */
    const val CAR_BUTTON = 3
    /** 22 02 10 YY: trykk på stikka, 1 = ned, 0 = opp. */
    const val STICK_PRESS = 4

    fun kind(b: IntArray): Int = when {
        b[0] == 0x57 && b.size >= 14 && b[8] == 0 -> STICK_TOUCH
        b[0] == 0x57 && b.size >= 14 && b[8] == 0x10 -> POSITION
        b[0] == 0x22 && b.size >= 4 && b[2] != 0x10 && b[2] != 0x81 && b[2] != 0x82 -> CAR_BUTTON
        b[0] == 0x22 && b.size >= 4 && b[2] == 0x10 -> STICK_PRESS
        else -> OTHER
    }

    /** For [STICK_TOUCH]: er stikka trykket ned? */
    fun stickDown(b: IntArray) = b[12] != 0 || b[13] != 0

    /** En knapp på rattet eller ved joysticken som CarLink ikke kjenner (skrives i loggen, så den kan tas i bruk). */
    fun unknownButton(b: IntArray) = b.size >= 4 && (b[0] == 0x21 && b[2] !in KNOWN_WHEEL || b[0] == 0x22 && b[2] !in KNOWN_STICK)

    /** Legg på (21 02 05 XX): 1 = ned, 0 = sluppet. Hva XX er mens knappen holdes, er ikke kjent ennå. null = en annen melding. */
    fun hangUpValue(b: IntArray): Int? = if (b[0] == 0x21 && b[2] == 0x05) b[3] else null
    /** Legg på trykket ned (21 02 05 01). */
    fun hangUp(b: IntArray) = hangUpValue(b) == 1
    /** Svar (21 02 04 01). */
    fun answer(b: IntArray) = b[0] == 0x21 && b[2] == 0x04 && b[3] == 1

    /** 2a 0a …: samtale i bilen (0b) eller ikke (07 …). null = ikke en slik melding. */
    fun inCall(b: IntArray): Boolean? = if (b[0] == 0x2a && b[1] == 0x0a) b[2] == 0x0b else null

    /** 2a 0a 07 00 XX: XX er volumet, pluss 0x80 når lyden er slått av (play/pause i midtkonsollen). null = ikke en slik melding. */
    fun muted(b: IntArray): Boolean? =
        if (b[0] == 0x2a && b[1] == 0x0a && b[2] == 0x07 && b.size >= 5 && b[4] >= 0) b[4] and 0x80 != 0 else null

    /** 0a 04 ?? XX: dørene, XX = bit per dør (se Doors). -1 = ikke en slik melding. */
    fun doors(b: IntArray): Int = if (b[0] == 0x0a && b[1] == 4 && b[3] >= 0) b[3] else -1

    // Gir og revers, funnet 23. desember 2026 i alle opptakene (8000 meldinger): 51 følger farten (P aldri i fart), og biten i 0a går av
    // 0,4–1,1 s før kameraprogrammet. Meldingen «12» er IKKE revers: «12 08 XX 40» er fri (N) og er borte mens bilen rygger.
    const val GEAR_P = 0x10
    const val GEAR_R = 0x20
    const val GEAR_N = 0x30
    const val GEAR_D = 0x40
    /** 51 08 ?? XX: girspaken. 0 = ikke en slik melding (eller en ukjent stilling). */
    fun gear(b: IntArray): Int = if (b[0] == 0x51 && b[1] == 8 && (b[3] == GEAR_P || b[3] == GEAR_R || b[3] == GEAR_N || b[3] == GEAR_D)) b[3] else 0
    fun gearName(g: Int): String = when (g) { GEAR_P -> "P"; GEAR_R -> "R"; GEAR_N -> "N"; GEAR_D -> "D"; else -> "?" }
    /** 51 08 ?? ?? ?? ?? XX: bit 0 er bremsepedalen (bekreftet i bilen 27. desember 2026). null = ikke en slik melding. */
    fun brake(b: IntArray): Boolean? = if (b[0] == 0x51 && b[1] == 8 && b.size >= 7 && b[6] >= 0) b[6] and 1 != 0 else null
    /** 24 02 XX: rattvinkelen til ryggelinjene. Kommer når rattet flyttes, og i R uansett minst hvert 2,14 s (45 av 45 rygginger 20.–27. desember 2026). */
    fun steering(b: IntArray): Boolean = b[0] == 0x24 && b[1] == 2
    /** 0a 04 XX: bilens eget reverssignal er 0x40 i XX (e0 = revers, a0 = ikke). null = ikke en slik melding. */
    fun reverseSignal(b: IntArray): Boolean? = if (b[0] == 0x0a && b[1] == 4 && b[2] >= 0) b[2] and 0x40 != 0 else null
}
