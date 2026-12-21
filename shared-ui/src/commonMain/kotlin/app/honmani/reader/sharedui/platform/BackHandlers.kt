package app.honmani.reader.sharedui.platform

/**
 * What Escape does on a computer, as Android's back button does it: the handler added last that is
 * enabled gets it, so a panel closes before the screen below it. Used on the UI thread only.
 */
object BackHandlers {
    class Handler(var enabled: Boolean, var onBack: () -> Unit)

    private val handlers = ArrayList<Handler>()

    fun add(handler: Handler) {
        handlers += handler
    }

    fun remove(handler: Handler) {
        handlers -= handler
    }

    /** Runs the topmost enabled handler; false if there is none. */
    fun back(): Boolean {
        val top = handlers.lastOrNull { it.enabled } ?: return false
        top.onBack()
        return true
    }
}
