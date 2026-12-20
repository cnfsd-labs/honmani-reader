package app.honmani.reader.platform

import android.util.Log

actual object HonmaniLog {
    actual fun d(tag: String, message: String, throwable: Throwable?) {
        safe { if (throwable == null) Log.d(tag, message) else Log.d(tag, message, throwable) }
    }

    actual fun i(tag: String, message: String, throwable: Throwable?) {
        safe { if (throwable == null) Log.i(tag, message) else Log.i(tag, message, throwable) }
    }

    actual fun w(tag: String, message: String, throwable: Throwable?) {
        safe { if (throwable == null) Log.w(tag, message) else Log.w(tag, message, throwable) }
    }

    actual fun e(tag: String, message: String, throwable: Throwable?) {
        safe { if (throwable == null) Log.e(tag, message) else Log.e(tag, message, throwable) }
    }

    private inline fun safe(block: () -> Unit) {
        try {
            block()
        } catch (_: RuntimeException) {
            // Plain JVM unit tests against android.jar throw when android.util.Log is not mocked.
        }
    }
}
