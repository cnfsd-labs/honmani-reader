package app.honmani.reader.ui.theme

import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.core.view.HapticFeedbackConstantsCompat
import androidx.core.view.ViewCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.Flow
import java.util.WeakHashMap

/**
 * Tactile cues named by meaning. Predefined platform constants only: they follow Android's
 * Touch feedback setting (including intensity on API 33+), need no VIBRATE permission, and stay
 * active in E-ink mode where visual refreshes are slow.
 *
 * Restraint rules: never fire on page turns, tap lookups, reveal, navigation, switches, or bulk
 * loops; at most one semantic pulse per user action.
 */
enum class Haptic {
    /** A deliberate action succeeded (Got it, Mark as learned, Added to Anki, milestone, quiz estimate). */
    Confirm,

    /** A negative outcome or failure (Forgot, Anki add failed/refused). */
    Reject,

    /** A long press engaged (selection mark in a book). */
    LongPress,

    /** A drag crossed its commit point (review swipe, panel swipe-to-close). */
    ThresholdOn,

    /** A drag retreated back inside its commit point. */
    ThresholdOff,

    /** A fine stepped adjustment (chart scrub, match stepper, slider detent). */
    Tick,

    /** Drag-extending a text selection mark across characters. */
    HandleMove,
}

/** Pure platform constant mapping and rate-limit rules, JVM-testable without a View. */
object HapticRule {
    /**
     * Platform constant for [haptic] on [sdk]. Below API 30, `REJECT` falls back to `LONG_PRESS`
     * (a heavy click) while `CONFIRM` falls back to `VIRTUAL_KEY`, so map `Reject` to
     * `CONTEXT_CLICK` below 30 to keep Forgot from thumping harder than Got it.
     */
    fun constant(haptic: Haptic, sdk: Int): Int = when (haptic) {
        Haptic.Confirm -> HapticFeedbackConstantsCompat.CONFIRM
        Haptic.Reject -> if (sdk < 30) HapticFeedbackConstantsCompat.CONTEXT_CLICK else HapticFeedbackConstantsCompat.REJECT
        Haptic.LongPress -> HapticFeedbackConstantsCompat.LONG_PRESS
        Haptic.ThresholdOn -> HapticFeedbackConstantsCompat.GESTURE_THRESHOLD_ACTIVATE
        Haptic.ThresholdOff -> HapticFeedbackConstantsCompat.GESTURE_THRESHOLD_DEACTIVATE
        Haptic.Tick -> HapticFeedbackConstantsCompat.SEGMENT_FREQUENT_TICK
        Haptic.HandleMove -> HapticFeedbackConstantsCompat.TEXT_HANDLE_MOVE
    }

    /** Whether [haptic] is rate-limited against back-to-back double firing. */
    fun isDiscrete(haptic: Haptic): Boolean = when (haptic) {
        Haptic.Confirm, Haptic.Reject, Haptic.LongPress -> true
        Haptic.ThresholdOn, Haptic.ThresholdOff, Haptic.Tick, Haptic.HandleMove -> false
    }

    /** Minimum gap between two discrete cues, preventing accidental double buzzes. */
    const val MIN_GAP_MS = 80L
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

class Haptics(
    private val view: View,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val sdk: Int = Build.VERSION.SDK_INT,
) {
    private var lastDiscreteAt = Long.MIN_VALUE

    fun perform(haptic: Haptic) {
        if (HapticRule.isDiscrete(haptic)) {
            val now = clock()
            if (lastDiscreteAt != Long.MIN_VALUE && now - lastDiscreteAt < HapticRule.MIN_GAP_MS) return
            lastDiscreteAt = now
        }
        Log.d("Honmani.haptic", haptic.name)
        ViewCompat.performHapticFeedback(view, HapticRule.constant(haptic, sdk))
    }

    companion object {
        private val perView = WeakHashMap<View, Haptics>()

        /** Shared instance per [View] so discrete rate-limiting deduplicates across composables and WebView callbacks. */
        fun forView(view: View): Haptics = synchronized(perView) {
            perView.getOrPut(view) { Haptics(view) }
        }
    }
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { Haptics.forView(view) }
}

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
