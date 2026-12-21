package app.honmani.reader.desktop

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DpapiCredentialCipherTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun encryptDecryptRoundTripAndNeverStoresPlaintext() {
        val keyFile = File(tempFolder.root, "dev-key.txt")
        val cipher = DpapiCredentialCipher(fallbackKeyFile = keyFile)
        val secret = "AIzaSySecretKey-日本語-1234567890"

        val encrypted1 = cipher.encrypt(secret)
        val encrypted2 = cipher.encrypt(secret)

        val expectedPrefix = if (NativeWin32Loader.isWindows) {
            DpapiCredentialCipher.DPAPI_PREFIX
        } else {
            DpapiCredentialCipher.DEV_PREFIX
        }
        assertTrue("Expected prefix $expectedPrefix", encrypted1.startsWith(expectedPrefix))
        assertFalse("Ciphertext must never contain plaintext", encrypted1.contains(secret))
        assertNotEquals("Randomized encryption should produce distinct ciphertexts", encrypted1, encrypted2)

        assertEquals(secret, cipher.decrypt(encrypted1))
        assertEquals(secret, cipher.decrypt(encrypted2))

        // Re-instantiating with the same key file still decrypts persisted ciphertext.
        val reloadedCipher = DpapiCredentialCipher(fallbackKeyFile = keyFile)
        assertEquals(secret, reloadedCipher.decrypt(encrypted1))
    }

    @Test
    fun corruptOrMismatchedInputsReturnNull() {
        val cipher = DpapiCredentialCipher(fallbackKeyFile = File(tempFolder.root, "key2.txt"))
        val valid = cipher.encrypt("super-secret-token")

        assertNull(cipher.decrypt(""))
        assertNull(cipher.decrypt("plain-text-without-prefix"))
        assertNull(cipher.decrypt("dpapi:not-valid-base64!!!"))
        assertNull(cipher.decrypt("dev:not-valid-base64!!!"))
        assertNull(cipher.decrypt("dev:AAAA"))

        // Tampering with ciphertext fails authentication / DPAPI verification cleanly.
        val tampered = valid.dropLast(2) + if (valid.endsWith("AA")) "BB" else "AA"
        assertNull(cipher.decrypt(tampered))

        // Cross-mode prefix mismatch returns null.
        val wrongPrefix = if (NativeWin32Loader.isWindows) {
            DpapiCredentialCipher.DEV_PREFIX + valid.removePrefix(DpapiCredentialCipher.DPAPI_PREFIX)
        } else {
            DpapiCredentialCipher.DPAPI_PREFIX + valid.removePrefix(DpapiCredentialCipher.DEV_PREFIX)
        }
        assertNull(cipher.decrypt(wrongPrefix))
    }
}
