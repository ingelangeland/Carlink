package no.carlink

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** App-ikonene (3.2.0) lagres med pakkenavnet som filnavn: bare ekte pakkenavn slipper gjennom, aldri en vei ut av mappa. */
class AppIconsTest {
    @Test fun realPackageNamesAreAccepted() {
        for (p in listOf("no.finn.android", "com.facebook.orca", "com.google.android.apps.youtube.music", "no.nrk.radio", "a_b.c1"))
            assertTrue(p, AppIcons.validPkg(p))
    }

    @Test fun anythingElseIsRefused() {
        for (p in listOf("", "finn", "../../shared_prefs/carlink", "no/finn", "no.finn/../x", "no..finn", ".no.finn", "no.finn.",
            "no.finn android", "no.finn\u0000", "x".repeat(200) + ".a"))
            assertFalse(p, AppIcons.validPkg(p))
    }
}
