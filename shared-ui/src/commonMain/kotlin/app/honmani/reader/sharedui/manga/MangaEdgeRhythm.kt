/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.sharedui.manga

import kotlin.math.abs

/** What a tap on a page's edge means, told by the ones before it. */
internal enum class EdgeTap {
    TURN,

    /** The second of a double tap: the page turned by the first one comes back and is zoomed. */
    ZOOM,

    /** Yet another one right after: it was no double tap, the reader is leafing on. */
    LEAF_ON,
}

/**
 * An edge turns the page at the first tap, without waiting for a second one. So a double tap is only known after its
 * first tap has turned the page. Two taps count as one if they are quick, at the same place, and nothing was turned
 * just before them: who leafs on quickly goes on turning.
 */
internal class MangaEdgeRhythm {
    private var last = Long.MIN_VALUE / 2
    private var rested = true
    private var zoomed = false
    private var x = 0f
    private var y = 0f

    /** A tap that ended at [now] (milliseconds), at these shares of the window. */
    fun tap(now: Long, x: Float, y: Float): EdgeTap {
        val gap = now - last
        val quick = gap < DOUBLE_MS
        val tap = when {
            quick && zoomed -> EdgeTap.LEAF_ON
            quick && rested && abs(x - this.x) < NEAR_X && abs(y - this.y) < NEAR_Y -> EdgeTap.ZOOM
            else -> EdgeTap.TURN
        }
        rested = gap > REST_MS
        zoomed = tap == EdgeTap.ZOOM
        last = now
        this.x = x
        this.y = y
        return tap
    }

    /** Whether a tap now may still belong to the one before. */
    fun isOpen(now: Long): Boolean = now - last < DOUBLE_MS

    private companion object {
        const val DOUBLE_MS = 300L
        const val REST_MS = 1_000L
        const val NEAR_X = 0.12f
        const val NEAR_Y = 0.07f
    }
}
