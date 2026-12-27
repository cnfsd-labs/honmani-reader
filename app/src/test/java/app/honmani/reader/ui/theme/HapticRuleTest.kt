package app.honmani.reader.ui.theme

import androidx.core.view.HapticFeedbackConstantsCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HapticRuleTest {
    @Test
    fun rejectUsesContextClickBelowApi30AndRejectFromApi30() {
        assertEquals(HapticFeedbackConstantsCompat.CONTEXT_CLICK, HapticRule.constant(Haptic.Reject, 29))
        assertEquals(HapticFeedbackConstantsCompat.REJECT, HapticRule.constant(Haptic.Reject, 30))
        assertEquals(HapticFeedbackConstantsCompat.CONFIRM, HapticRule.constant(Haptic.Confirm, 26))
        assertEquals(HapticFeedbackConstantsCompat.GESTURE_THRESHOLD_ACTIVATE, HapticRule.constant(Haptic.ThresholdOn, 34))
        assertEquals(HapticFeedbackConstantsCompat.GESTURE_THRESHOLD_DEACTIVATE, HapticRule.constant(Haptic.ThresholdOff, 34))
        assertEquals(HapticFeedbackConstantsCompat.SEGMENT_FREQUENT_TICK, HapticRule.constant(Haptic.Tick, 34))
        assertEquals(HapticFeedbackConstantsCompat.TEXT_HANDLE_MOVE, HapticRule.constant(Haptic.HandleMove, 34))
    }

    @Test
    fun thresholdEmitsOnlyOnCrossingsAndResetsCleanly() {
        val threshold = HapticThreshold()
        assertNull(threshold.update(false))
        assertEquals(Haptic.ThresholdOn, threshold.update(true))
        assertNull(threshold.update(true))
        assertEquals(Haptic.ThresholdOff, threshold.update(false))
        assertNull(threshold.update(false))
        assertEquals(Haptic.ThresholdOn, threshold.update(true))
        threshold.reset()
        assertEquals(Haptic.ThresholdOn, threshold.update(true))
        assertTrue(HapticRule.isDiscrete(Haptic.Confirm))
        assertTrue(!HapticRule.isDiscrete(Haptic.Tick))
    }

    @Test
    fun aFillingRingTicksOncePerStepAndLeavesTheEndToTheConfirm() {
        val ticks = HapticSteps(from = 0.7f, steps = 20)
        val felt = (0..100).map { 0.7f + 0.3f * it / 100 }.filter { ticks.update(it) != null }
        assertEquals(5, felt.size)
        assertTrue(felt.last() < 0.97f)
        assertNull(ticks.update(1f))
        // A slow frame jumps over steps: one tick, not a burst.
        val slow = HapticSteps(from = 0.7f, steps = 20)
        assertNull(slow.update(0.7f))
        assertEquals(Haptic.Tick, slow.update(0.9f))
        assertNull(slow.update(0.9f))
    }
}
