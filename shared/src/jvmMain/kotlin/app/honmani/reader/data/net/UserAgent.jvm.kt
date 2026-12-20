package app.honmani.reader.data.net

actual val USER_AGENT: String = when {
    System.getProperty("os.name", "").contains("Windows", ignoreCase = true) -> "Honmani (Windows)"
    else -> "Honmani (Desktop)"
}
