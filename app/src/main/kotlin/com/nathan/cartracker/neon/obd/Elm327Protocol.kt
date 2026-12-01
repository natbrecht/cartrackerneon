package com.nathan.cartracker.neon.obd

/** Calculated engine load (%) and RPM decoded from a mode 01 reply. */
data class LoadRpm(
    val load: Double?,
    val rpm: Double?,
) {
    val isComplete: Boolean
        get() = load != null && rpm != null
}

object Elm327Protocol {

    private val errorReplies: Map<String, String> = linkedMapOf(
        "NO DATA" to "No data (is the ignition on?)",
        "UNABLE TO CONNECT" to "Adapter cannot reach the car",
        "CAN ERROR" to "CAN bus error",
        "BUS ERROR" to "Bus error",
        "BUS INIT" to "Bus init error",
        "STOPPED" to "Request interrupted",
        "BUFFER FULL" to "Adapter buffer full",
        "FB ERROR" to "Adapter wiring error",
        "DATA ERROR" to "Garbled reply",
    )

    private val lineSplitRegex = Regex("[\r\n]+")
    private val framePrefixRegex = Regex("^[0-9A-F]:")
    private val byteCountLineRegex = Regex("^[0-9A-F]{3}$")
    private val pureHexRegex = Regex("^[0-9A-F]+$")
    private val canHeaderMode01Regex = Regex("^(?:7E[8-9A-F]|18DAF1[0-9A-F]{2})[0-9A-F]{2}(41[0-9A-F]+)$")

    /** Returns a readable error if an ELM327 reply reports one, otherwise null. */
    fun replyError(reply: String): String? {
        val upper = reply.uppercase()
        for ((token, message) in errorReplies) {
            if (upper.contains(token)) return message
        }
        if (upper.trim() == "?") return "Adapter did not understand the command"
        return null
    }

    /**
     * Turns an ELM327 reply into the hex data of the mode 01 response: drops the
     * prompt, "SEARCHING...", spaces, an echoed command, ISO-TP framing
     * ("008" byte count, "0:", "1:" line prefixes), and any stray CAN ECU headers
     * if a clone adapter ignored ATH0. Empty if there is no response.
     */
    fun normalizeReply(reply: String): String {
        val lines = reply
            .uppercase()
            .replace("SEARCHING...", "")
            .replace(">", "")
            .split(lineSplitRegex)
            .map { it.replace(" ", "").trim() }
            .filter { it.isNotEmpty() }

        val framed = lines.any { framePrefixRegex.containsMatchIn(it) }
        val data = lines.mapNotNull { line ->
            if (framed && byteCountLineRegex.matches(line)) {
                null // total byte count header in ISO-TP multi-frame
            } else {
                line.replaceFirst(framePrefixRegex, "")
            }
        }.filter { pureHexRegex.matches(it) }

        val first = data.indexOfFirst { it.startsWith("41") }
        if (first >= 0) {
            return data.subList(first, data.size).joinToString("")
        }

        // Fallback when a budget clone ignored ATH0 and prefixed CAN ECU headers (e.g. 7E8064104...)
        val stripped = data.mapNotNull { line ->
            canHeaderMode01Regex.matchEntire(line)?.groupValues?.getOrNull(1)
        }
        return if (stripped.isEmpty()) "" else stripped.joinToString("")
    }

    /**
     * Decodes PIDs 0x04 (calculated load) and 0x0C (RPM) from a mode 01 reply,
     * in whatever order and combination the ECU returns them.
     */
    fun parseLoadRpm(reply: String): LoadRpm? {
        if (replyError(reply) != null) return null
        val hex = normalizeReply(reply)
        if (hex.length < 4) return null

        val bytes = IntArray(hex.length / 2) { idx ->
            hex.substring(idx * 2, idx * 2 + 2).toInt(16)
        }

        var load: Double? = null
        var rpm: Double? = null
        var i = 1
        while (i < bytes.size) {
            val pid = bytes[i]
            when {
                pid == 0x04 && i + 1 < bytes.size -> {
                    load = bytes[i + 1] * 100.0 / 255.0
                    i += 2
                }
                pid == 0x0C && i + 2 < bytes.size -> {
                    rpm = (bytes[i + 1] * 256 + bytes[i + 2]) / 4.0
                    i += 3
                }
                pid == 0x41 -> {
                    i += 1 // next response line from the same ECU
                }
                else -> break
            }
        }
        return if (load == null && rpm == null) null else LoadRpm(load = load, rpm = rpm)
    }
}
