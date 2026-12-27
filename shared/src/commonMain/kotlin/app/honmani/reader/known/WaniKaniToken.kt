package app.honmani.reader.known

import app.honmani.reader.data.opds.CredentialCipher
import app.honmani.reader.data.opds.CredentialException
import app.honmani.reader.platform.KeyValueStore

/**
 * The WaniKani token, if the reader asked Honmani to remember it: in the `device` preferences,
 * encrypted, never backed up. Reading WaniKani again still happens only when they start it.
 */
class WaniKaniToken(private val preferences: KeyValueStore, private val cipher: CredentialCipher) {
    /** The remembered token; null if there is none or this device can no longer decrypt it. */
    fun remembered(): String? = preferences.getString(KEY_TOKEN, null)?.let(cipher::decrypt)

    /** False if this device can't encrypt it: then it is not kept. */
    fun remember(token: String): Boolean {
        val encrypted = try {
            cipher.encrypt(token.trim())
        } catch (_: CredentialException) {
            forget()
            return false
        }
        preferences.edit { putString(KEY_TOKEN, encrypted) }
        return true
    }

    fun forget() = preferences.edit { remove(KEY_TOKEN) }

    private companion object {
        const val KEY_TOKEN = "wanikani_token"
    }
}
