package app.honmani.reader.ui.reader

/** Decision for [ParkedBookState.openAction] when the user opens a book from the library. */
internal enum class ParkedOpenAction {
    /** The parked book is already rendered at the current viewport size and clean: uncover it. */
    REUSE,

    /** The parked book is currently loading (background pre-open): adopt it and wait for BookShown. */
    CLAIM_PENDING,

    /** Same /b?id= URL is loaded but dirty or resized: force a full reload. */
    RELOAD_SAME_URL,

    /** Navigate inside ttu's SPA router to the requested book. */
    NAVIGATE,
}

/**
 * Pure state machine tracking a parked or background pre-opened book inside [ReaderWebView].
 *
 * Separates user-left parked books (`leftBookId`) from background pre-opened books (`preopening`)
 * so late async bookmark saves and end-of-book events from a book the user just left are never
 * lost, while background pre-opens stay completely quiet.
 */
internal class ParkedBookState {
    var bookId: Long? = null
    var shownId: Long? = null
    var width: Int = 0
    var height: Int = 0
    var dirty: Boolean = false
    var pendingOpenId: Long? = null
    var lastShownId: Long? = null
    var leftBookId: Long? = null
    var preopening: Boolean = false

    fun parkOnLeave(id: Long, viewWidth: Int, viewHeight: Int) {
        bookId = id
        shownId = if (lastShownId == id) id else null
        width = viewWidth
        height = viewHeight
        dirty = false
        pendingOpenId = null
        leftBookId = id
        preopening = false
    }

    fun startPreopen(id: Long) {
        bookId = id
        shownId = null
        dirty = false
        leftBookId = null
        preopening = true
    }

    /**
     * Records a [BridgeMessage.BookShown] event. Returns true if it belongs to an active (non-library)
     * book that should trigger uncover/callbacks.
     */
    fun onBookShown(id: Long, atLibrary: Boolean, viewWidth: Int, viewHeight: Int): Boolean {
        lastShownId = id
        if (atLibrary) {
            if (id == bookId) {
                shownId = id
                width = viewWidth
                height = viewHeight
            }
            return false
        }
        return true
    }

    /**
     * Whether a `library.finished` message for [id] should be forwarded to [TtuLibrary].
     * Accepted when the book is open, or when flushed while leaving it; never for a pre-open.
     */
    fun acceptsFinished(id: Long, atLibrary: Boolean): Boolean =
        !atLibrary || (!preopening && id == leftBookId)

    /**
     * Whether a `reader.position` message for [id] should be forwarded to stats/sync.
     * Accepted when the book is open, or for a late async save of the book just left; never for a pre-open.
     */
    fun acceptsPosition(id: Long, atLibrary: Boolean): Boolean =
        !atLibrary || (!preopening && id == leftBookId)

    fun openAction(
        ttuId: Long,
        atLibrary: Boolean,
        viewWidth: Int,
        viewHeight: Int,
        sameUrl: Boolean,
    ): ParkedOpenAction {
        val canReuse = atLibrary && !dirty &&
            bookId == ttuId && shownId == ttuId &&
            viewWidth > 0 && viewHeight > 0 &&
            width == viewWidth && height == viewHeight
        if (canReuse) {
            bookId = null
            shownId = null
            pendingOpenId = null
            leftBookId = null
            preopening = false
            return ParkedOpenAction.REUSE
        }
        if (atLibrary && !dirty && bookId == ttuId && shownId == null) {
            bookId = null
            shownId = null
            pendingOpenId = ttuId
            leftBookId = null
            preopening = false
            return ParkedOpenAction.CLAIM_PENDING
        }
        bookId = null
        shownId = null
        dirty = false
        pendingOpenId = ttuId
        lastShownId = null
        leftBookId = null
        preopening = false
        return if (sameUrl) ParkedOpenAction.RELOAD_SAME_URL else ParkedOpenAction.NAVIGATE
    }

    /**
     * Marks a parked book dirty when settings, bookmarks, or book contents change.
     * Returns true when the parked page should be navigated back to `/manage` immediately (book removed).
     */
    fun invalidate(ttuId: Long?, unload: Boolean, atLibrary: Boolean): Boolean {
        if (ttuId != null && bookId != ttuId) return false
        dirty = true
        shownId = null
        if (unload && atLibrary && bookId != null) {
            bookId = null
            dirty = false
            leftBookId = null
            preopening = false
            return true
        }
        return false
    }

    fun onPageReloaded() {
        if (pendingOpenId == null) {
            bookId = null
            shownId = null
            dirty = false
            lastShownId = null
            leftBookId = null
            preopening = false
        }
    }

    /** Returns true if this route change is a quiet background pre-open that should not leave the library. */
    fun isBackgroundPreopenRoute(atLibrary: Boolean, routeBookId: Long?): Boolean =
        atLibrary && routeBookId != null && routeBookId == bookId && pendingOpenId == null

    fun onRouteEntered(atLibrary: Boolean, path: String, routeBookId: Long?, settingsPath: String) {
        if (routeBookId != null && routeBookId == pendingOpenId) {
            pendingOpenId = null
            bookId = null
            shownId = null
            leftBookId = null
            preopening = false
        } else if (atLibrary || path == settingsPath) {
            bookId = null
            shownId = null
            pendingOpenId = null
            dirty = false
            leftBookId = null
            preopening = false
        }
    }
}

/**
 * Decides when `MARKS_RESET_MESSAGE` must be sent to `word-marks.js`.
 *
 * Handles both normal changes across library visits (`old -> null -> new`, including accent colour
 * changes while parked) and pre-opened books whose marks were fetched while `marksKey` was null.
 */
internal class MarksResetTracker {
    private var lastKey: Any? = null
    private var requestedWhileUnobserved = false

    fun onMarksRequest(currentKey: Any?) {
        if (currentKey == null) requestedWhileUnobserved = true
    }

    /** Records [currentKey] and returns true if the page's word marks must be reset. */
    fun onKeyChanged(currentKey: Any?): Boolean {
        if (currentKey == null) return false
        val changed = (lastKey != null && currentKey != lastKey) || requestedWhileUnobserved
        lastKey = currentKey
        requestedWhileUnobserved = false
        return changed
    }
}
