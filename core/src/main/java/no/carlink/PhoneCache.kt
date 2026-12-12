package no.carlink

import android.content.Context
import android.util.Base64
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Kontakter, samtaler og meldinger lagret på bilskjermen, så telefonmenyen er klar med en gang (eier, 12. desember).
 * Kryptert (AES-GCM) med en nøkkel som bare telefonen har og sender når den kobler til: uten telefonen kan ingen lese den,
 * heller ikke om bilen blir solgt eller stjålet. Innholdet skrives aldri i loggen.
 */
object PhoneCache {
    private const val FILE = "phone.cache"

    private fun file(ctx: Context) = File(ctx.filesDir, FILE)

    fun exists(ctx: Context) = file(ctx).exists()

    fun clear(ctx: Context) { file(ctx).delete(); AppLog.i("phone", "saved contacts and messages deleted") }

    /** Ny tilfeldig nøkkel (telefonen lager én per skjerm). */
    fun newKey(): String = ByteArray(32).also { SecureRandom().nextBytes(it) }.let { Base64.encodeToString(it, Base64.NO_WRAP) }

    private fun key(b64: String) = SecretKeySpec(Base64.decode(b64, Base64.NO_WRAP), "AES")

    fun save(ctx: Context, keyB64: String, text: String) {
        runCatching {
            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key(keyB64), GCMParameterSpec(128, iv)) }
            val out = iv + c.doFinal(text.toByteArray(Charsets.UTF_8))
            val tmp = File(ctx.filesDir, "$FILE.tmp")
            tmp.writeBytes(out)
            if (!tmp.renameTo(file(ctx))) { file(ctx).delete(); tmp.renameTo(file(ctx)) }
        }.onFailure { AppLog.w("phone", "could not save contacts and messages: ${it.javaClass.simpleName}") }
    }

    /** Innholdet, eller null (ingen fil, eller en annen nøkkel – f.eks. en annen telefon). */
    fun load(ctx: Context, keyB64: String): String? {
        val f = file(ctx); if (!f.exists()) return null
        return runCatching {
            val all = f.readBytes()
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(keyB64), GCMParameterSpec(128, all, 0, 12)) }
            String(c.doFinal(all, 12, all.size - 12), Charsets.UTF_8)
        }.getOrNull()
    }
}
