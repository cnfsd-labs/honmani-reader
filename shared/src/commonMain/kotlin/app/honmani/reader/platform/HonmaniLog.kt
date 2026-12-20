package app.honmani.reader.platform

/** Platform logger (`android.util.Log` on Android, `java.util.logging.Logger` on JVM). */
expect object HonmaniLog {
    fun d(tag: String, message: String, throwable: Throwable? = null)
    fun i(tag: String, message: String, throwable: Throwable? = null)
    fun w(tag: String, message: String, throwable: Throwable? = null)
    fun e(tag: String, message: String, throwable: Throwable? = null)
}
