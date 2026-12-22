package no.carlink

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/** «Del» i YouTube Music på bilskjermen: legger spillelista i favorittene i musikkvinduet. */
class PlaylistShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val id = PlaylistLink.id(text)
        if (intent?.action == Intent.ACTION_SEND && id != null)
            Playlists.add(applicationContext, id, PlaylistLink.name(intent.getStringExtra(Intent.EXTRA_SUBJECT) ?: intent.getStringExtra(Intent.EXTRA_TITLE), text), PlaylistLink.video(text))
        else Toast.makeText(this, "This is not a playlist or an album", Toast.LENGTH_LONG).show()
        finish()
    }
}
