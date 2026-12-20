package app.honmani.reader.data.opds

import java.io.IOException

/** The secure store could not encrypt a secret, so it was not stored. */
class CredentialException(cause: Throwable) : IOException("Could not store the password securely", cause)

/** Encrypts secrets (catalogue passwords, API keys) for storage. */
interface CredentialCipher {
    /** Throws [CredentialException] if encryption fails. */
    fun encrypt(plain: String): String

    /** Null if the secret cannot be decrypted, for example after the key was lost. */
    fun decrypt(encrypted: String): String?
}
