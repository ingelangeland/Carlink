package no.carlink

/**
 * Telefonappen (PLAN 2.63): hva som vises for hver tilstand. Bare det som vises; ingenting her lagrer eller starter noe.
 */
object PhoneAppRules {
    enum class Link { OFF, LOOKING, CONNECTED }
    data class Device(val name: String, val address: String)

    /** [running] kommer fra tjenesten selv ([LinkService.senderOn]), aldri fra teksten i [Hub.status]. */
    fun link(running: Boolean, connected: Boolean) = if (connected) Link.CONNECTED else if (running) Link.LOOKING else Link.OFF

    private val IDLE = setOf("", "Not started", "Stopped")

    /** Linja under tilstanden. Teksten fra tjenesten vises når den sier noe mer (feil, «stops in 2 minutes»), men styrer ingenting. */
    fun line(link: Link, status: String, took: String?, startsItself: Boolean): String = when (link) {
        Link.CONNECTED -> if (status in IDLE || status.startsWith("Connected")) took?.let { "Last connection took $it" } ?: status.ifBlank { "Connected to the screen" } else status
        Link.LOOKING -> if (status in IDLE) "Waiting for the screen over Wi-Fi" else status
        Link.OFF -> if (status !in IDLE) status else if (startsItself) "Starts by itself in the car" else "Tap Connect when you are in the car"
    }

    /** De valgte først, ellers i samme rekkefølge. */
    fun chosenFirst(devices: List<Device>, chosen: Set<String>) = devices.sortedBy { it.address !in chosen }

    /** Raden «Automatic start» i Settings. */
    fun startLine(auto: Boolean, chosen: Set<String>, devices: List<Device>): String {
        if (!auto) return "Off"
        if (chosen.isEmpty()) return "On · no device chosen"
        val names = devices.filter { it.address in chosen }.map { it.name }
        if (names.isEmpty()) return "On · ${chosen.size} device" + if (chosen.size == 1) "" else "s"
        return "On · ${names[0]}" + if (chosen.size > 1) " +${chosen.size - 1}" else ""
    }

    const val NONE = "None – the screen finds the phone"
    /** Raden «Connection» i Settings. */
    fun connectionLine(car: Device?, direct: Boolean) = listOfNotNull(car?.name, "Direct Wi-Fi".takeIf { direct }).joinToString(" · ").ifEmpty { "Automatic" }
}
