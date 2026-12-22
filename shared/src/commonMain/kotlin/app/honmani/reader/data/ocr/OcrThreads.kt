package app.honmani.reader.data.ocr

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * How the recognition models share the processor's [cores]. Half of them at most, so on a phone the slow half stays
 * free: a model that waits for a slow core is slower than with fewer threads. Measured on a OnePlus 7 Pro (4 fast,
 * 4 slow cores).
 */
class OcrThreads(cores: Int = Runtime.getRuntime().availableProcessors()) {
    /** Finding bubbles or lines: one big model at a time. */
    val finding: Int = (cores / 2).coerceIn(1, 4)

    /** Threads for one bubble, and how many bubbles are read at once. */
    val perBubble: Int = if (cores >= 4) 2 else 1
    val bubblesAtOnce: Int = (cores / 4).coerceIn(1, 4)

    /** Lines of a book are small: one thread each. */
    val perLine: Int = 1
    val linesAtOnce: Int = finding
}

/** [block] for every item, [atOnce] at a time; the results keep the order of the list. Stops when cancelled. */
internal suspend fun <T, R> List<T>.mapParallel(
    atOnce: Int,
    dispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(atOnce.coerceAtLeast(1)),
    block: (T) -> R,
): List<R> = coroutineScope { map { item -> async(dispatcher) { block(item) } }.awaitAll() }
