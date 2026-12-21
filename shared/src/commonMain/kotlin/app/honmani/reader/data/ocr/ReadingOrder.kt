package app.honmani.reader.data.ocr

import kotlinx.serialization.Serializable

/** Dominant writing direction detected for a document or page. */
@Serializable
enum class WritingDirection {
    /** Traditional Japanese vertical writing: columns progress right-to-left, top-to-bottom within a column. */
    VERTICAL_RL,

    /** Horizontal writing: lines progress top-to-bottom, left-to-right within a line. */
    HORIZONTAL_TB,
}

/** Axis-aligned bounding box with an original [index] used by [ReadingOrder]. */
data class ReadingBox(
    val index: Int,
    val x1: Int,
    val y1: Int,
    val x2: Int,
    val y2: Int,
) {
    val width: Int get() = (x2 - x1).coerceAtLeast(1)
    val height: Int get() = (y2 - y1).coerceAtLeast(1)
    val centerX: Float get() = (x1 + x2) * 0.5f
    val centerY: Float get() = (y1 + y2) * 0.5f
}

/**
 * Reading order of a page's text lines by recursive XY-cut, a long published method: split the page
 * at its widest empty strip, then each part again. Written for Honmani (NDLOCR-Lite uses the same
 * method on a pixel grid; none of its code is here), supporting vertical-RL, horizontal-TB, and multi-column / multi-tier layouts.
 */
object ReadingOrder {
    private const val MAX_RECURSION_DEPTH = 64
    private const val AXIS_PRIORITY_RATIO = 1.1f
    private const val SHRINK_FACTOR = 0.15f
    private const val OVERLAP_RATIO_THRESHOLD = 0.5f

    /**
     * Computes reading order via recursive block XY-cut plus post-pass local smoothing.
     * Returns the ordered list of [ReadingBox.index] values.
     */
    fun reorder(
        boxes: List<ReadingBox>,
        direction: WritingDirection = WritingDirection.VERTICAL_RL,
    ): List<Int> {
        if (boxes.size <= 1) return boxes.map { it.index }
        val rawOrder = blockXyCut(boxes, direction)
        return smoothOrder(rawOrder, boxes, direction)
    }

    /** Convenience overload returning [items] sorted in reading order. */
    fun <T> reorder(
        items: List<T>,
        direction: WritingDirection = WritingDirection.VERTICAL_RL,
        boundsOf: (index: Int, item: T) -> ReadingBox,
    ): List<T> {
        if (items.size <= 1) return items
        val boxes = items.mapIndexed { idx, item -> boundsOf(idx, item) }
        val order = reorder(boxes, direction)
        return order.map { items[it] }
    }

    /**
     * Recursive block XY-cut partitioning [boxes] along clean horizontal/vertical projection
     * valleys. For [WritingDirection.VERTICAL_RL], vertical cuts proceed right-to-left and
     * horizontal cuts top-to-bottom. For [WritingDirection.HORIZONTAL_TB], horizontal cuts proceed
     * top-to-bottom and vertical cuts left-to-right.
     */
    fun blockXyCut(
        boxes: List<ReadingBox>,
        direction: WritingDirection = WritingDirection.VERTICAL_RL,
    ): List<Int> {
        if (boxes.size <= 1) return boxes.map { it.index }
        val out = ArrayList<Int>(boxes.size)
        xyCutRecursive(boxes, direction, depth = 0, out = out)
        return out
    }

    /**
     * Post-pass smoothing over a reading order to fix minor local inversions caused by slightly
     * overlapping or jittered bounding boxes.
     */
    fun smoothOrder(
        order: List<Int>,
        boxes: List<ReadingBox>,
        direction: WritingDirection = WritingDirection.VERTICAL_RL,
    ): List<Int> {
        if (order.size <= 1) return order
        val byIndex = boxes.associateBy { it.index }
        val mutable = order.toMutableList()
        val maxPasses = minOf(mutable.size, 8)
        repeat(maxPasses) {
            var swapped = false
            for (i in 0 until mutable.size - 1) {
                val a = byIndex[mutable[i]] ?: continue
                val b = byIndex[mutable[i + 1]] ?: continue
                if (isLocallyInverted(a, b, direction)) {
                    val tmp = mutable[i]
                    mutable[i] = mutable[i + 1]
                    mutable[i + 1] = tmp
                    swapped = true
                }
            }
            if (!swapped) return mutable
        }
        return mutable
    }

    private fun xyCutRecursive(
        subset: List<ReadingBox>,
        direction: WritingDirection,
        depth: Int,
        out: MutableList<Int>,
    ) {
        if (subset.isEmpty()) return
        if (subset.size == 1) {
            out.add(subset[0].index)
            return
        }
        if (depth >= MAX_RECURSION_DEPTH) {
            for (box in fallbackSort(subset, direction)) out.add(box.index)
            return
        }

        // First look for exact zero-density gaps; if boxes touch/overlap slightly, retry on shrunk boxes.
        val xGap = findBestGap(subset, horizontalAxis = true, shrink = 0f)
            ?: findBestGap(subset, horizontalAxis = true, shrink = SHRINK_FACTOR)
        val yGap = findBestGap(subset, horizontalAxis = false, shrink = 0f)
            ?: findBestGap(subset, horizontalAxis = false, shrink = SHRINK_FACTOR)

        if (xGap == null && yGap == null) {
            for (box in fallbackSort(subset, direction)) out.add(box.index)
            return
        }

        val cutByY = chooseYCut(xGap, yGap, direction)
        val cutPos = if (cutByY) yGap!!.midpoint else xGap!!.midpoint

        val firstGroup = ArrayList<ReadingBox>(subset.size)
        val secondGroup = ArrayList<ReadingBox>(subset.size)
        for (box in subset) {
            val coord = if (cutByY) box.centerY else box.centerX
            if (coord < cutPos) {
                firstGroup.add(box)
            } else {
                secondGroup.add(box)
            }
        }

        if (firstGroup.isEmpty() || secondGroup.isEmpty()) {
            for (box in fallbackSort(subset, direction)) out.add(box.index)
            return
        }

        if (cutByY) {
            // Top region always comes before bottom region.
            xyCutRecursive(firstGroup, direction, depth + 1, out)
            xyCutRecursive(secondGroup, direction, depth + 1, out)
        } else if (direction == WritingDirection.VERTICAL_RL) {
            // Vertical-RL: right region (higher X) comes before left region (lower X).
            xyCutRecursive(secondGroup, direction, depth + 1, out)
            xyCutRecursive(firstGroup, direction, depth + 1, out)
        } else {
            // Horizontal-TB: left region (lower X) comes before right region (higher X).
            xyCutRecursive(firstGroup, direction, depth + 1, out)
            xyCutRecursive(secondGroup, direction, depth + 1, out)
        }
    }

    private fun chooseYCut(xGap: Gap?, yGap: Gap?, direction: WritingDirection): Boolean {
        if (xGap == null) return true
        if (yGap == null) return false
        return when (direction) {
            // In vertical Japanese books, a prominent Y gap divides upper/lower tiers (段組)
            // before splitting columns right-to-left.
            WritingDirection.VERTICAL_RL -> yGap.width >= xGap.width * AXIS_PRIORITY_RATIO
            // In horizontal books, a prominent X gap divides left/right columns before splitting
            // lines top-to-bottom.
            WritingDirection.HORIZONTAL_TB -> xGap.width < yGap.width * AXIS_PRIORITY_RATIO
        }
    }

    private data class Gap(val start: Float, val end: Float) {
        val width: Float get() = end - start
        val midpoint: Float get() = (start + end) * 0.5f
    }

    private fun findBestGap(
        subset: List<ReadingBox>,
        horizontalAxis: Boolean,
        shrink: Float,
    ): Gap? {
        val intervals = subset.map { box ->
            val lo = if (horizontalAxis) box.x1.toFloat() else box.y1.toFloat()
            val hi = if (horizontalAxis) box.x2.toFloat() else box.y2.toFloat()
            if (shrink > 0f && hi - lo > 2f) {
                val inset = (hi - lo) * shrink * 0.5f
                (lo + inset) to (hi - inset)
            } else {
                lo to hi
            }
        }.sortedBy { it.first }

        var mergedEnd = intervals[0].second
        var best: Gap? = null
        for (i in 1 until intervals.size) {
            val (start, end) = intervals[i]
            if (start > mergedEnd) {
                val gap = Gap(mergedEnd, start)
                if (best == null || gap.width > best.width) {
                    best = gap
                }
                mergedEnd = end
            } else if (end > mergedEnd) {
                mergedEnd = end
            }
        }
        return best
    }

    private fun fallbackSort(subset: List<ReadingBox>, direction: WritingDirection): List<ReadingBox> {
        return when (direction) {
            WritingDirection.VERTICAL_RL -> {
                // Cluster horizontally overlapping boxes into columns, sort columns right-to-left,
                // and within each column top-to-bottom.
                val sortedByRight = subset.sortedByDescending { it.centerX }
                val columns = ArrayList<MutableList<ReadingBox>>()
                for (box in sortedByRight) {
                    val targetCol = columns.firstOrNull { col ->
                        col.any { horizontalOverlapRatio(it, box) >= OVERLAP_RATIO_THRESHOLD }
                    }
                    if (targetCol != null) {
                        targetCol.add(box)
                    } else {
                        columns.add(mutableListOf(box))
                    }
                }
                columns.sortByDescending { col -> col.map { it.centerX }.average() }
                columns.flatMap { col -> col.sortedBy { it.centerY } }
            }
            WritingDirection.HORIZONTAL_TB -> {
                // Cluster vertically overlapping boxes into rows, sort rows top-to-bottom,
                // and within each row left-to-right.
                val sortedByTop = subset.sortedBy { it.centerY }
                val rows = ArrayList<MutableList<ReadingBox>>()
                for (box in sortedByTop) {
                    val targetRow = rows.firstOrNull { row ->
                        row.any { verticalOverlapRatio(it, box) >= OVERLAP_RATIO_THRESHOLD }
                    }
                    if (targetRow != null) {
                        targetRow.add(box)
                    } else {
                        rows.add(mutableListOf(box))
                    }
                }
                rows.sortBy { row -> row.map { it.centerY }.average() }
                rows.flatMap { row -> row.sortedBy { it.centerX } }
            }
        }
    }

    private fun isLocallyInverted(a: ReadingBox, b: ReadingBox, direction: WritingDirection): Boolean {
        val hOverlap = horizontalOverlapRatio(a, b)
        val vOverlap = verticalOverlapRatio(a, b)
        return when (direction) {
            WritingDirection.VERTICAL_RL -> {
                when {
                    // Same vertical column: must progress top-to-bottom.
                    hOverlap >= OVERLAP_RATIO_THRESHOLD && vOverlap < 0.2f -> a.centerY > b.centerY
                    // Same horizontal band (side-by-side columns): must progress right-to-left.
                    vOverlap >= OVERLAP_RATIO_THRESHOLD && hOverlap < 0.2f -> a.centerX < b.centerX
                    else -> false
                }
            }
            WritingDirection.HORIZONTAL_TB -> {
                when {
                    // Same horizontal row: must progress left-to-right.
                    vOverlap >= OVERLAP_RATIO_THRESHOLD && hOverlap < 0.2f -> a.centerX > b.centerX
                    // Same vertical column: must progress top-to-bottom.
                    hOverlap >= OVERLAP_RATIO_THRESHOLD && vOverlap < 0.2f -> a.centerY > b.centerY
                    else -> false
                }
            }
        }
    }

    private fun horizontalOverlapRatio(a: ReadingBox, b: ReadingBox): Float {
        val overlap = minOf(a.x2, b.x2) - maxOf(a.x1, b.x1)
        if (overlap <= 0) return 0f
        val minW = minOf(a.width, b.width).coerceAtLeast(1)
        return overlap.toFloat() / minW.toFloat()
    }

    private fun verticalOverlapRatio(a: ReadingBox, b: ReadingBox): Float {
        val overlap = minOf(a.y2, b.y2) - maxOf(a.y1, b.y1)
        if (overlap <= 0) return 0f
        val minH = minOf(a.height, b.height).coerceAtLeast(1)
        return overlap.toFloat() / minH.toFloat()
    }
}
