package no.carlink

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import org.json.JSONObject

/**
 * Mottar «Del» fra Google Maps (eller geo:-lenker) og sender stedet/ruten til bilskjermen,
 * som åpner det i Google Maps der.
 */
class ShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Bilde av bilen til dørvarselet på bilskjermen («bak» i navnet = bakfra, ellers fra siden)
        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("image/") == true) {
            @Suppress("DEPRECATION") val u = intent.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM)
            Toast.makeText(this, sendPicture(u), Toast.LENGTH_LONG).show(); finish(); return
        }
        // Flere bilder på én gang (f.eks. alle bildene i en mappe i Google Drive)
        if (intent?.action == Intent.ACTION_SEND_MULTIPLE && intent.type?.startsWith("image/") == true) {
            @Suppress("DEPRECATION") val list = intent.getParcelableArrayListExtra<android.net.Uri>(Intent.EXTRA_STREAM).orEmpty()
            val sent = list.count { sendPicture(it).startsWith("Sending") }
            Toast.makeText(this, if (sent == list.size) "Sending $sent car pictures …" else "Sent $sent of ${list.size} car pictures", Toast.LENGTH_LONG).show()
            finish(); return
        }
        val text = when (intent?.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            Intent.ACTION_VIEW -> intent.dataString.orEmpty()
            else -> ""
        }
        val url = Regex("""(https?://\S+|geo:\S+)""").find(text)?.value
        // En spilleliste går samme vei som et sted (skjermen ser forskjellen), med navnet i tillegg
        val list = url?.let { PlaylistLink.id(it) }
        val msg = if (list != null) JSONObject().put("t", "mapsurl").put("url", url).put("name", PlaylistLink.name(intent.getStringExtra(Intent.EXTRA_SUBJECT) ?: intent.getStringExtra(Intent.EXTRA_TITLE), text))
        else if (url != null) JSONObject().put("t", "mapsurl").put("url", url)
        else JSONObject().put("t", "nav").put("q", text.trim())
        val ok = text.isNotBlank() && Hub.send(msg)
        Toast.makeText(
            this,
            if (ok && list != null) "Added to Favorites on the car screen" else if (ok) "Sent to the car screen" else "Not connected to the car – open CarLink Sender and tap \"Connect\"",
            Toast.LENGTH_LONG
        ).show()
        finish()
    }

    private fun sendPicture(uri: android.net.Uri?): String {
        val bytes = runCatching { uri?.let { u -> contentResolver.openInputStream(u)?.use { it.readBytes() } } }.getOrNull()
        val name = runCatching { uri?.let { u -> contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } } }.getOrNull()
            ?: uri?.lastPathSegment.orEmpty()
        val msg = when {
            bytes == null -> "Could not read the picture"
            bytes.size > 6_000_000 -> "The picture is too big (max 6 MB)"
            !Hub.connected.value -> "Not connected to the car – open CarLink Sender and tap \"Connect\""
            Hub.send(JSONObject().put("t", "carimg").put("which", CarViews.which(name)).put("data", android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP))) ->
                "Sending the car picture (${CarViews.label(CarViews.which(name))}) …"
            else -> "Could not send the picture"
        }
        return msg
    }
}
