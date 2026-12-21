package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Dempingen av støy i systemloggen (3.3.2) må aldri ramme en tag CarLink selv leser – da ville musa, knappene eller lyset stoppe. */
class LogQuietTest {
    @Test fun neverATagCarLinkReads() {
        for (t in LogQuiet.TAGS) assertFalse("$t is read by CarLink", t in LogQuiet.NEVER)
        // Også alle tagger som står i en logcat-lesing (-s TAG) i koden
        val read = listOf("launcher", "core", "sender", "diagnose").flatMap { File("../$it/src/main").walkTopDown().toList() }
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { f -> Regex("""-s[",\s]+([A-Za-z][A-Za-z0-9_-]+)(?::[A-Z])?""").findAll(f.readText()).map { it.groupValues[1] } }.toSet()
        assertTrue("found the tags CarLink reads: $read", "XCarBusLexusCar" in read)
        for (t in LogQuiet.TAGS) assertFalse("$t is read in the code", t in read)
    }

    @Test fun theScriptOnlySetsTheQuietTag() {
        assertEquals("[ \"\$(getprop log.tag.RaiseGeneralHandle)\" = S ] || setprop log.tag.RaiseGeneralHandle S; echo \"RaiseGeneralHandle=\$(getprop log.tag.RaiseGeneralHandle)\"",
            LogQuiet.script())
        assertFalse("persist" in LogQuiet.script())          // aldri lagret varig
    }
}
