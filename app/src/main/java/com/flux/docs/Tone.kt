package com.flux.docs

import kotlin.math.roundToInt

// Flux Phone Base.tone blends integer sRGB channels, rounding each result.
internal fun tone(from: Int, to: Int, weight: Float): Int {
    fun channel(shift: Int): Int {
        val a = (from ushr shift) and 255
        val b = (to ushr shift) and 255
        return (a * (1f - weight) + b * weight).roundToInt()
    }
    return (0xff shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}

