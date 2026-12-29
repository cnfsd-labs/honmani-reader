package app.honmani.reader.ui.reader

/** Collapsed and expanded height of the lookup panel, in the unit of the available height (pixels). */
data class PanelHeights(val collapsed: Float, val expanded: Float) {
    /** How far the panel grows from collapsed to expanded. */
    val extra: Float get() = expanded - collapsed
}

/** The lookup panel's heights and snapping: fixed, so its top edge stays put from word to word. */
object PanelSizing {
    const val COLLAPSED_FRACTION = 0.5f
    const val LOW_FRACTION = 0.33f
    const val EXPANDED_FRACTION = 0.88f

    /**
     * Collapsed is [COLLAPSED_FRACTION] of [available] ([LOW_FRACTION] when [low]), but in a short (landscape) area at least
     * [minCollapsed], never more than 60% of it; expanded is [EXPANDED_FRACTION], leaving at least
     * [roomAbove] free for what floats above the panel (see [SelectionBubble]).
     */
    fun heights(available: Float, minCollapsed: Float, roomAbove: Float = 0f, low: Boolean = false): PanelHeights {
        val collapsed = maxOf(available * (if (low) LOW_FRACTION else COLLAPSED_FRACTION), minOf(available * 0.6f, minCollapsed))
        return PanelHeights(collapsed, maxOf(collapsed, minOf(available * EXPANDED_FRACTION, available - roomAbove)))
    }

    /** Distance past which a downward drag closes the panel when released slowly. */
    fun closesAt(height: Float, closeDistance: Float, closeFraction: Float): Float =
        if (height > 0f) minOf(closeDistance, height * closeFraction) else closeDistance

    /**
     * Whether a released drag settles expanded: a fling upward (negative [velocity]) faster than
     * [flingVelocity] opens, downward closes, otherwise the nearer end of [maxExtra] wins.
     */
    fun settlesExpanded(extra: Float, maxExtra: Float, velocity: Float, flingVelocity: Float): Boolean = when {
        velocity < -flingVelocity -> true
        velocity > flingVelocity -> false
        else -> extra > maxExtra / 2f
    }
}
