package app.honmani.reader.diagnostics

import app.honmani.reader.platform.HonmaniLog

/**
 * A warning in the platform log for a failure that is handled (a fallback is used) but should not
 * pass unseen.
 */
fun logWarning(tag: String, message: String, error: Throwable? = null) {
    HonmaniLog.w(tag, message, error)
}
