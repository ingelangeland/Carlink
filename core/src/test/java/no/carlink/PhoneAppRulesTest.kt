package no.carlink

import no.carlink.PhoneAppRules.Device
import no.carlink.PhoneAppRules.Link
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneAppRulesTest {
    private val car = Device("Lexus Bluetooth", "A"); private val watch = Device("Watch", "B"); private val both = listOf(car, watch)

    @Test fun lookingOnlyWhileTheServiceRunsWithoutTheCar() {
        assertEquals(Link.OFF, PhoneAppRules.link(running = false, connected = false))
        assertEquals(Link.LOOKING, PhoneAppRules.link(running = true, connected = false))
        assertEquals(Link.CONNECTED, PhoneAppRules.link(running = true, connected = true))
    }

    @Test fun theLineUnderTheState() {
        assertEquals("Last connection took 8,3 s", PhoneAppRules.line(Link.CONNECTED, "Connected to screen 10.0.0.2", "8,3 s", true))
        assertEquals("Connected to screen 10.0.0.2", PhoneAppRules.line(Link.CONNECTED, "Connected to screen 10.0.0.2", null, true))
        assertEquals("Audio streaming stopped: x", PhoneAppRules.line(Link.CONNECTED, "Audio streaming stopped: x", "8,3 s", true))
        assertEquals("Waiting for the screen over Wi-Fi", PhoneAppRules.line(Link.LOOKING, "Not started", null, true))
        assertEquals("Couldn't open port 1: y", PhoneAppRules.line(Link.LOOKING, "Couldn't open port 1: y", null, true))
        assertEquals("Starts by itself in the car", PhoneAppRules.line(Link.OFF, "Stopped", "8,3 s", true))
        assertEquals("Tap Connect when you are in the car", PhoneAppRules.line(Link.OFF, "Not started", null, false))
        assertEquals("Missing permissions: z", PhoneAppRules.line(Link.OFF, "Missing permissions: z", null, true))
    }

    @Test fun settingsLines() {
        assertEquals("Off", PhoneAppRules.startLine(false, setOf("A"), both))
        assertEquals("On · no device chosen", PhoneAppRules.startLine(true, emptySet(), both))
        assertEquals("On · Lexus Bluetooth", PhoneAppRules.startLine(true, setOf("A"), both))
        assertEquals("On · Lexus Bluetooth +1", PhoneAppRules.startLine(true, setOf("A", "B"), both))
        assertEquals("On · 1 device", PhoneAppRules.startLine(true, setOf("A"), emptyList()))
        assertEquals("On · 2 devices", PhoneAppRules.startLine(true, setOf("A", "B"), emptyList()))
        assertEquals("Automatic", PhoneAppRules.connectionLine(null, false))
        assertEquals("Watch · Direct Wi-Fi", PhoneAppRules.connectionLine(watch, true))
        assertEquals(listOf(watch, car), PhoneAppRules.chosenFirst(both, setOf("B")))
    }
}
