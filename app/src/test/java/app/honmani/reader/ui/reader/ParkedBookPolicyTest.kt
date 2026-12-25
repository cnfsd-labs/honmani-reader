package app.honmani.reader.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParkedBookPolicyTest {
    @Test
    fun finishedAndPosition_areIgnoredDuringPreopen_butAcceptedForBookJustLeft() {
        val state = ParkedBookState()

        // Background pre-open: both Finished and Position must be ignored while at library.
        state.startPreopen(7L)
        assertFalse(state.acceptsFinished(7L, atLibrary = true))
        assertFalse(state.acceptsPosition(7L, atLibrary = true))

        // Active book: accepted.
        assertTrue(state.acceptsFinished(7L, atLibrary = false))
        assertTrue(state.acceptsPosition(7L, atLibrary = false))

        // User leaves book 7: late async bookmark save and quick-leave Finished for book 7 are accepted,
        // while messages for any other book id remain rejected.
        state.onBookShown(7L, atLibrary = false, viewWidth = 1080, viewHeight = 2400)
        state.parkOnLeave(7L, viewWidth = 1080, viewHeight = 2400)
        assertTrue(state.acceptsFinished(7L, atLibrary = true))
        assertTrue(state.acceptsPosition(7L, atLibrary = true))
        assertFalse(state.acceptsFinished(8L, atLibrary = true))
        assertFalse(state.acceptsPosition(8L, atLibrary = true))
    }

    @Test
    fun openAction_reusesCleanParkedBook_reloadsWhenDirtyOrResized_andClaimsPreopen() {
        val state = ParkedBookState()

        // Pre-open in progress (not shown yet) -> CLAIM_PENDING.
        state.startPreopen(5L)
        assertEquals(
            ParkedOpenAction.CLAIM_PENDING,
            state.openAction(5L, atLibrary = true, viewWidth = 1080, viewHeight = 2400, sameUrl = true),
        )

        // Pre-open finished showing at same viewport -> REUSE.
        state.startPreopen(5L)
        assertFalse(state.onBookShown(5L, atLibrary = true, viewWidth = 1080, viewHeight = 2400))
        assertEquals(
            ParkedOpenAction.REUSE,
            state.openAction(5L, atLibrary = true, viewWidth = 1080, viewHeight = 2400, sameUrl = true),
        )

        // Resized while parked (e.g. rotated at library) -> RELOAD_SAME_URL.
        state.parkOnLeave(5L, viewWidth = 1080, viewHeight = 2400)
        assertEquals(
            ParkedOpenAction.RELOAD_SAME_URL,
            state.openAction(5L, atLibrary = true, viewWidth = 2400, viewHeight = 1080, sameUrl = true),
        )

        // Invalidated while parked (settings/bookmark/sync/re-import) -> RELOAD_SAME_URL.
        state.parkOnLeave(5L, viewWidth = 1080, viewHeight = 2400)
        assertFalse(state.invalidate(5L, unload = false, atLibrary = true))
        assertEquals(
            ParkedOpenAction.RELOAD_SAME_URL,
            state.openAction(5L, atLibrary = true, viewWidth = 1080, viewHeight = 2400, sameUrl = true),
        )

        // Removed while parked -> unloads back to /manage.
        state.parkOnLeave(5L, viewWidth = 1080, viewHeight = 2400)
        assertTrue(state.invalidate(5L, unload = true, atLibrary = true))
        assertEquals(
            ParkedOpenAction.NAVIGATE,
            state.openAction(6L, atLibrary = true, viewWidth = 1080, viewHeight = 2400, sameUrl = false),
        )
    }

    @Test
    fun marksResetTracker_detectsChangesWhileParked_accentChanges_andPreopenRequests() {
        val tracker = MarksResetTracker()

        // First open (not pre-opened): initial key does not trigger spurious reset.
        assertFalse(tracker.onKeyChanged("words1" to "#111111"))

        // Leave to library (key becomes null), change word knowledge, reopen: MUST reset.
        assertFalse(tracker.onKeyChanged(null))
        assertTrue(tracker.onKeyChanged("words2" to "#111111"))

        // Leave to library, change accent colour only, reopen: MUST reset.
        assertFalse(tracker.onKeyChanged(null))
        assertTrue(tracker.onKeyChanged("words2" to "#222222"))

        // Leave to library, nothing changed, reopen: no reset needed.
        assertFalse(tracker.onKeyChanged(null))
        assertFalse(tracker.onKeyChanged("words2" to "#222222"))

        // Fresh session with background pre-open: marks requested while key was null,
        // then user opens book -> MUST reset so any Known/Learning/due/accent change shows.
        val preopenTracker = MarksResetTracker()
        preopenTracker.onMarksRequest(currentKey = null)
        assertTrue(preopenTracker.onKeyChanged("words1" to "#111111"))
        assertFalse(preopenTracker.onKeyChanged("words1" to "#111111"))
    }
}
