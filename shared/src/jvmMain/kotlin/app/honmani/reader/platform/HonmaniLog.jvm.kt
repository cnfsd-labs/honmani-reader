package app.honmani.reader.platform

import java.util.logging.Level
import java.util.logging.Logger

actual object HonmaniLog {
    actual fun d(tag: String, message: String, throwable: Throwable?) {
        log(tag, Level.FINE, message, throwable)
    }

    actual fun i(tag: String, message: String, throwable: Throwable?) {
        log(tag, Level.INFO, message, throwable)
    }

    actual fun w(tag: String, message: String, throwable: Throwable?) {
        log(tag, Level.WARNING, message, throwable)
    }

    actual fun e(tag: String, message: String, throwable: Throwable?) {
        log(tag, Level.SEVERE, message, throwable)
    }

    private fun log(tag: String, level: Level, message: String, throwable: Throwable?) {
        val logger = Logger.getLogger(tag)
        if (throwable == null) {
            logger.log(level, message)
        } else {
            logger.log(level, message, throwable)
        }
    }
}
