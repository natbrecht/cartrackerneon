package com.nathan.cartracker.neon.domain.model

/**
 * The selectable live-page layouts (letters match the original design drafts).
 */
enum class LiveLayout(
    val wireName: String,
    val letter: String,
    val title: String,
    val description: String,
) {
    A("a", "A", "Your sketch", "Load horseshoe with needle, RPM bar underneath."),
    B("b", "B", "Twin horseshoes", "The same needle gauge twice: both needles up = on target."),
    C("c", "C", "Gold rings", "App-icon style gold progress rings, zones on an outer rail."),
    D("d", "D", "Tape meters", "Two tall tapes; both markers in the green slot at a glance."),
    G("g", "G", "Sweet-spot map", "Load vs RPM on one plot with a 3 s trail; glows inside the box."),
    J("j", "J", "Dual dial", "One dial: load on the outer ring, RPM on the inner."),
    K("k", "K", "Twin bars", "Big number and a wide bar for each."),
    L("l", "L", "Spirit level", "The sweet-spot map as a bubble level."),
    M("m", "M", "Mirrored halves", "Load on the left half-circle, RPM on the right."),
    I("i", "I", "Landscape dash", "Twin horseshoes side by side for a horizontal mount.");

    val landscape: Boolean
        get() = this == I

    companion object {
        fun fromWire(value: String?): LiveLayout =
            entries.firstOrNull { it.wireName.equals(value, ignoreCase = true) } ?: G
    }
}
