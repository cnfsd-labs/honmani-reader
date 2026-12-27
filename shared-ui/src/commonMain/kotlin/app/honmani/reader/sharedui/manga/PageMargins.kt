/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.sharedui.manga

import androidx.compose.ui.graphics.ImageBitmap
import app.honmani.reader.data.manga.MangaBox

/** Finds the empty white or black edge around a manga page, to show the drawing larger. */
internal object PageMargins {
    /** At most this share of each side is taken for an edge: a page with one small drawing stays a page. */
    private const val MAX_EDGE = 0.2f

    /** Room left around the drawing. */
    private const val ROOM = 0.01f

    /** Pixels looked at along a line, and how many of them (in a thousand) may be specks of a scan. */
    private const val SAMPLES = 500
    private const val SPECKS = 6
    private const val DIFFERENT = 60

    /** The part of the page with something on it; null if there is no edge worth cutting. */
    fun contentOf(page: ImageBitmap): MangaBox? {
        val width = page.width
        val height = page.height
        if (width < 100 || height < 100) return null
        val across = IntArray(width)
        val down = IntArray(height)
        return content(
            width, height,
            row = { y -> across.also { page.readPixels(it, 0, y, width, 1) } },
            column = { x -> down.also { page.readPixels(it, x, 0, 1, height) } },
        )
    }

    internal fun content(width: Int, height: Int, row: (Int) -> IntArray, column: (Int) -> IntArray): MangaBox? {
        val top = edge(height, row)
        val bottom = edge(height) { row(height - 1 - it) }
        val left = edge(width, column)
        val right = edge(width) { column(width - 1 - it) }
        fun keepRoom(edge: Int, size: Int) = (edge.toFloat() / size - ROOM).coerceAtLeast(0f)
        val box = MangaBox(
            x = keepRoom(left, width), y = keepRoom(top, height),
            width = 1f - keepRoom(left, width) - keepRoom(right, width),
            height = 1f - keepRoom(top, height) - keepRoom(bottom, height),
        )
        return box.takeIf { it.width < 0.985f || it.height < 0.985f }
    }

    /** How many lines from the outside are empty, in the colour of the outermost one. */
    private fun edge(size: Int, line: (Int) -> IntArray): Int {
        val limit = (size * MAX_EDGE).toInt()
        val paper = paper(line(0)) ?: return 0
        // Every second line is enough, and twice as fast.
        for (i in 0 until limit step 2) if (!isEmpty(line(i), paper)) return i
        // Nothing until the limit: an empty page or a small drawing, better shown as it is.
        return 0
    }

    /** The brightness of the outermost line if it is plain white or black. */
    private fun paper(line: IntArray): Int? {
        val middle = brightness(line[line.size / 2])
        return middle.takeIf { (it > 200 || it < 40) && isEmpty(line, it) }
    }

    private fun isEmpty(line: IntArray, paper: Int): Boolean {
        val step = maxOf(1, line.size / SAMPLES)
        var different = 0
        var seen = 0
        for (i in line.indices step step) {
            val off = brightness(line[i]) - paper
            if (off > DIFFERENT || off < -DIFFERENT) different++
            seen++
        }
        return different * 1000 <= seen * SPECKS
    }

    private fun brightness(color: Int) = ((color shr 16 and 0xFF) * 3 + (color shr 8 and 0xFF) * 6 + (color and 0xFF)) / 10
}
