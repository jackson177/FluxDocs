package com.flux.docs

import kotlin.math.abs
import kotlin.math.sin

// Standard fixed non-floating bar height used by Flux Phone and Calendar.
// System navigation insets are applied outside this height.
internal const val FLUX_DOCK_HEIGHT_DP = 74
internal const val FLUX_DOCK_TOP_DP = 11

// Flux Weather Dock's geometry: 64dp at rest, up to 80dp while sliding.
internal fun fluxPillWidth(position: Float) = 64f + 16f * abs(sin(position * Math.PI)).toFloat()
internal fun fluxCoversTab(position: Float, index: Int, slot: Float): Boolean {
    val distance = abs(position-index)
    return distance < .5f && distance * slot <= fluxPillWidth(position)/2
}
