package app.honmani.reader.ui.theme

import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.core.view.HapticFeedbackConstantsCompat
import androidx.core.view.ViewCompat
import java.util.WeakHashMap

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

/** [Haptics] on a [View], following the system's touch feedback setting. */
class ViewHaptics(
    private val view: View,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val sdk: Int = Build.VERSION.SDK_INT,
) : Haptics {
    private var lastDiscreteAt = Long.MIN_VALUE

    override fun perform(haptic: Haptic) {
        if (HapticRule.isDiscrete(haptic)) {
            val now = clock()
            if (lastDiscreteAt != Long.MIN_VALUE && now - lastDiscreteAt < HapticRule.MIN_GAP_MS) return
            lastDiscreteAt = now
        }
        Log.d("Honmani.haptic", haptic.name)
        ViewCompat.performHapticFeedback(view, HapticRule.constant(haptic, sdk))
    }

    companion object {
        private val perView = WeakHashMap<View, ViewHaptics>()

        /** Shared instance per [View] so discrete rate-limiting deduplicates across composables and WebView callbacks. */
        fun forView(view: View): ViewHaptics = synchronized(perView) {
            perView.getOrPut(view) { ViewHaptics(view) }
        }
    }
}

@Composable
actual fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { ViewHaptics.forView(view) }
}
