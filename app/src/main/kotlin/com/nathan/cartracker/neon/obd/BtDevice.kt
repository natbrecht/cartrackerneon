package com.nathan.cartracker.neon.obd

/** A paired Bluetooth Classic device. */
data class BtDevice(
    val name: String,
    val address: String,
) {
    /** Names cheap ELM327 OBD adapters usually advertise. */
    val looksLikeObd: Boolean
        get() = OBD_NAME_REGEX.containsMatchIn(name)

    companion object {
        private val OBD_NAME_REGEX = Regex("obd|elm|icar|vgate|v-link|327", RegexOption.IGNORE_CASE)
    }
}
