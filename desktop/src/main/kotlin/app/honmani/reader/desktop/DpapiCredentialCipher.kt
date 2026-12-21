package app.honmani.reader.desktop

import app.honmani.reader.data.opds.CredentialCipher
import app.honmani.reader.data.opds.CredentialException
import com.sun.jna.platform.win32.Crypt32Util
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypts desktop credentials (API keys, OPDS passwords, sync secrets).
 *
 * - On Windows: uses Windows DPAPI (`CryptProtectData` / `CryptUnprotectData`, current user scope)
 *   tagged with the `"dpapi:"` prefix.
 * - On non-Windows OS (Linux JVM tests / dev runs only): uses AES-256-GCM with a local per-user
 *   key stored in [fallbackKeyFile] (or an ephemeral key if null), tagged with `"dev:"`.
 */
class DpapiCredentialCipher(
    private val fallbackKeyFile: File? = null,
    private val useWindowsDpapi: Boolean = NativeWin32Loader.isWindows,
) : CredentialCipher {
    private val secureRandom = SecureRandom()

    private val devKey: SecretKeySpec by lazy {
        SecretKeySpec(loadOrCreateDevKeyBytes(), "AES")
    }

    override fun encrypt(plain: String): String {
        val plainBytes = plain.toByteArray(Charsets.UTF_8)
        return if (useWindowsDpapi) {
            try {
                val protectedBytes = Crypt32Util.cryptProtectData(plainBytes)
                DPAPI_PREFIX + Base64.getEncoder().encodeToString(protectedBytes)
            } catch (t: Throwable) {
                throw CredentialException(t)
            }
        } else {
            try {
                val iv = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
                val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, devKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                val cipherBytes = cipher.doFinal(plainBytes)
                val combined = ByteArray(iv.size + cipherBytes.size)
                System.arraycopy(iv, 0, combined, 0, iv.size)
                System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
                DEV_PREFIX + Base64.getEncoder().encodeToString(combined)
            } catch (t: Throwable) {
                throw CredentialException(t)
            }
        }
    }

    override fun decrypt(encrypted: String): String? = when {
        encrypted.startsWith(DPAPI_PREFIX) -> {
            if (!useWindowsDpapi) {
                null
            } else {
                try {
                    val raw = Base64.getDecoder().decode(encrypted.removePrefix(DPAPI_PREFIX))
                    if (raw.isEmpty()) return null
                    Crypt32Util.cryptUnprotectData(raw).toString(Charsets.UTF_8)
                } catch (_: Throwable) {
                    null
                }
            }
        }
        encrypted.startsWith(DEV_PREFIX) -> {
            if (useWindowsDpapi) {
                null
            } else {
                try {
                    val combined = Base64.getDecoder().decode(encrypted.removePrefix(DEV_PREFIX))
                    if (combined.size <= GCM_IV_BYTES + GCM_TAG_BYTES) return null
                    val iv = combined.copyOfRange(0, GCM_IV_BYTES)
                    val cipherBytes = combined.copyOfRange(GCM_IV_BYTES, combined.size)
                    val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
                    cipher.init(Cipher.DECRYPT_MODE, devKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                    cipher.doFinal(cipherBytes).toString(Charsets.UTF_8)
                } catch (_: Throwable) {
                    null
                }
            }
        }
        else -> null
    }

    private fun loadOrCreateDevKeyBytes(): ByteArray {
        val file = fallbackKeyFile
        if (file != null && file.isFile) {
            val existing = runCatching { Base64.getDecoder().decode(file.readText().trim()) }.getOrNull()
            if (existing != null && existing.size == AES_KEY_BYTES) return existing
        }
        val generated = ByteArray(AES_KEY_BYTES).also { secureRandom.nextBytes(it) }
        if (file != null) {
            runCatching {
                file.parentFile?.mkdirs()
                val encoded = Base64.getEncoder().encodeToString(generated)
                val path = file.toPath()
                try {
                    if (Files.exists(path)) Files.delete(path)
                    val perms = PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"))
                    Files.createFile(path, perms)
                    Files.writeString(path, encoded)
                } catch (_: UnsupportedOperationException) {
                    file.writeText(encoded)
                    file.setReadable(false, false)
                    file.setReadable(true, true)
                    file.setWritable(false, false)
                    file.setWritable(true, true)
                }
            }
        }
        return generated
    }

    companion object {
        const val DPAPI_PREFIX = "dpapi:"
        const val DEV_PREFIX = "dev:"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val AES_KEY_BYTES = 32
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
        private const val GCM_TAG_BYTES = GCM_TAG_BITS / 8
    }
}
