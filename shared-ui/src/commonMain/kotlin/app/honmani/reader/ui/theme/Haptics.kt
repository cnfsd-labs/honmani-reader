package app.honmani.reader.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.Flow

/**
 * Tactile cues named by meaning. Predefined platform constants only: they follow Android's
 * Touch feedback setting (including intensity on API 33+), need no VIBRATE permission, and stay
 * active in E-ink mode where visual refreshes are slow.
 *
 * Restraint rules: never fire on page turns, tap lookups, reveal, navigation, switches, or bulk
 * loops; at most one semantic pulse per user action. A celebration has one [Confirm] at its height,
 * and a level ring that fills up ticks towards it ([HapticSteps]).
 */
enum class Haptic {
    /** A deliberate action succeeded (Got it, Mark as learned, Added to Anki, manga chapter marked read, milestone, quiz estimate), or a level or the end of a book was reached. */
    Confirm,

    /** A negative outcome or failure (Forgot, Anki add failed/refused). */
    Reject,

    /** A long press engaged (selection mark in a book, a box on a manga page). */
    LongPress,

    /** A drag crossed its commit point (review swipe, panel swipe-to-close, past the last manga page). */
    ThresholdOn,

    /** A drag retreated back inside its commit point. */
    ThresholdOff,

    /** A fine stepped adjustment (chart scrub, match stepper, slider detent, each page on the manga slider, the level ring filling up). */
    Tick,

    /** Drag-extending a text selection mark across characters. */
    HandleMove,
}

/** Crossing detector for drags: emits [Haptic.ThresholdOn] / [Haptic.ThresholdOff] only on state flips. */
class HapticThreshold {
    private var armed = false

    fun update(past: Boolean): Haptic? {
        if (past == armed) return null
        armed = past
        return if (past) Haptic.ThresholdOn else Haptic.ThresholdOff
    }

    fun reset() {
        armed = false
    }
}

/** A tick for each of [steps] parts of a whole that fills up beyond [from]; none at 1, which has its own cue. */
class HapticSteps(from: Float, private val steps: Int) {
    private var last = (from * steps + ROUNDING).toInt()

    fun update(value: Float): Haptic? {
        val step = (value * steps + ROUNDING).toInt()
        if (step <= last || step >= steps) return null
        last = step
        return Haptic.Tick
    }

    private companion object {
        const val ROUNDING = 0.001f
    }
}

/** Plays [Haptic] cues; nothing on a desktop. */
fun interface Haptics {
    fun perform(haptic: Haptic)
}

@Composable
expect fun rememberHaptics(): Haptics

/** Collects [flow] only while the screen is resumed, so backgrounded or returning screens never buzz. */
@Composable
fun CollectHaptics(flow: Flow<Haptic>) {
    val haptics = rememberHaptics()
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(flow, lifecycle, haptics) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            flow.collect(haptics::perform)
        }
    }
}
