package app.honmani.reader.data.ai

import app.honmani.reader.data.opds.CredentialCipher
import app.honmani.reader.data.opds.CredentialException
import app.honmani.reader.platform.KeyValueEditor
import app.honmani.reader.platform.KeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiSettingsTest {

    @Test
    fun defaultsAreDisabledAndUnconfigured() {
        val store = InMemoryKeyValueStore()
        val settings = AiSettings(store, FakeCipher())

        assertFalse(settings.enabled.value)
        assertFalse(settings.reuseGoogleCloudKey.value)
        assertFalse(settings.hasDedicatedKey.value)
        assertFalse(settings.privacyAccepted.value)
        assertFalse(settings.isConfigured)
        assertEquals(AiSettings.DEFAULT_MODEL, settings.model.value)
        assertNull(settings.resolveApiKey())
    }

    @Test
    fun encryptsDedicatedKeyRoundTripAndRejectsEncryptFailure() {
        val store = InMemoryKeyValueStore()
        val cipher = FakeCipher()
        val settings = AiSettings(store, cipher)

        assertTrue(settings.setApiKey("  AIzaTestSecretKey123  "))
        assertTrue(settings.hasDedicatedKey.value)
        val storedRaw = store.getString(AiSettings.KEY_GEMINI_KEY, null)
        assertNotEquals("AIzaTestSecretKey123", storedRaw)
        assertEquals("AIzaTestSecretKey123", settings.resolveApiKey())

        settings.setEnabled(true)
        assertTrue(settings.isConfigured)

        // Encryption failure must return false and preserve the previous key.
        cipher.failEncrypt = true
        assertFalse(settings.setApiKey("ReplacementKey"))
        assertTrue(settings.hasDedicatedKey.value)
        assertEquals("AIzaTestSecretKey123", settings.resolveApiKey())

        // Blank key removes the stored secret.
        cipher.failEncrypt = false
        assertTrue(settings.setApiKey("   "))
        assertFalse(settings.hasDedicatedKey.value)
        assertNull(settings.resolveApiKey())
        assertFalse(settings.isConfigured)
    }

    @Test
    fun aModelIdIsTakenAsGoogleWritesIt_aWrongOneIsNone() {
        assertEquals("gemini-9-pro", AiSettings.modelIdOrNull(" models/gemini-9-pro "))
        assertNull(AiSettings.modelIdOrNull("gemini 9 pro"))
        assertNull(AiSettings.modelIdOrNull("models/"))
        assertNull(AiSettings.modelIdOrNull("a".repeat(81)))
    }

    @Test
    fun decryptFailureClearsDedicatedKey() {
        val store = InMemoryKeyValueStore()
        val cipher = FakeCipher()
        val settings = AiSettings(store, cipher)

        assertTrue(settings.setApiKey("SecretKey"))
        assertTrue(settings.hasDedicatedKey.value)

        cipher.failDecrypt = true
        assertNull(settings.resolveApiKey())
        assertFalse(settings.hasDedicatedKey.value)
        assertFalse(store.contains(AiSettings.KEY_GEMINI_KEY))
    }

    @Test
    fun reuseGoogleCloudKeyActsAsFallback() {
        val store = InMemoryKeyValueStore()
        val cipher = FakeCipher()
        var cloudKey: String? = "CloudSharedKey"
        val settings = AiSettings(store, cipher, googleCloudKeyProvider = { cloudKey })

        settings.setEnabled(true)
        assertNull(settings.resolveApiKey())
        assertFalse(settings.isConfigured)

        settings.setReuseGoogleCloudKey(true)
        assertEquals("CloudSharedKey", settings.resolveApiKey())
        assertTrue(settings.isConfigured)

        // Dedicated key takes precedence when present.
        assertTrue(settings.setApiKey("DedicatedKey"))
        assertEquals("DedicatedKey", settings.resolveApiKey())

        // If dedicated key fails decryption, it clears and falls back to the cloud key.
        cipher.failDecrypt = true
        assertEquals("CloudSharedKey", settings.resolveApiKey())
        assertFalse(settings.hasDedicatedKey.value)

        // Blank cloud key resolves to null.
        cloudKey = "   "
        assertNull(settings.resolveApiKey())
        assertFalse(settings.isConfigured)
    }

    @Test
    fun validatesModelIdsStrictly() {
        val store = InMemoryKeyValueStore()
        val settings = AiSettings(store, FakeCipher())

        for (preset in AiSettings.PRESET_MODELS) {
            settings.setModel(preset)
            assertEquals(preset, settings.model.value)
        }

        settings.setModel("custom-model_v1.2")
        assertEquals("custom-model_v1.2", settings.model.value)

        val invalidModels = listOf(
            "",
            "   ",
            "model with spaces",
            "../other",
            "gemini?key=leak",
            "gemini/submodel",
            "a".repeat(AiSettings.MAX_MODEL_LENGTH + 1),
        )
        for (invalid in invalidModels) {
            settings.setModel(invalid)
            assertEquals("Expected fallback for '$invalid'", AiSettings.DEFAULT_MODEL, settings.model.value)
        }

        // Tampered store value falls back on construction.
        store.edit { putString(AiSettings.KEY_MODEL, "bad/model?x=1") }
        val reloaded = AiSettings(store, FakeCipher())
        assertEquals(AiSettings.DEFAULT_MODEL, reloaded.model.value)
    }

    @Test
    fun persistsPrivacyAcceptedFlag() {
        val store = InMemoryKeyValueStore()
        val settings = AiSettings(store, FakeCipher())

        assertFalse(settings.privacyAccepted.value)
        settings.setPrivacyAccepted(true)
        assertTrue(settings.privacyAccepted.value)

        val reloaded = AiSettings(store, FakeCipher())
        assertTrue(reloaded.privacyAccepted.value)
    }
}

internal class FakeCipher : CredentialCipher {
    var failEncrypt: Boolean = false
    var failDecrypt: Boolean = false

    override fun encrypt(plain: String): String {
        if (failEncrypt) throw CredentialException(IllegalStateException("Keystore unavailable"))
        return "enc:" + plain.reversed()
    }

    override fun decrypt(encrypted: String): String? {
        if (failDecrypt) return null
        if (!encrypted.startsWith("enc:")) return null
        return encrypted.removePrefix("enc:").reversed()
    }
}

internal class InMemoryKeyValueStore : KeyValueStore {
    private val map = LinkedHashMap<String, Any?>()
    private val listeners = mutableListOf<(String?) -> Unit>()

    override fun getString(key: String, defValue: String?): String? =
        (map[key] as? String) ?: defValue

    override fun getInt(key: String, defValue: Int): Int =
        (map[key] as? Int) ?: defValue

    override fun getLong(key: String, defValue: Long): Long =
        (map[key] as? Long) ?: defValue

    override fun getFloat(key: String, defValue: Float): Float =
        (map[key] as? Float) ?: defValue

    override fun getBoolean(key: String, defValue: Boolean): Boolean =
        (map[key] as? Boolean) ?: defValue

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, defValue: Set<String>?): Set<String>? =
        (map[key] as? Set<String>) ?: defValue

    override fun contains(key: String): Boolean = map.containsKey(key)

    override fun all(): Map<String, Any?> = map.toMap()

    override fun edit(block: KeyValueEditor.() -> Unit) {
        val changed = mutableListOf<String?>()
        val editor = object : KeyValueEditor {
            override fun putString(key: String, value: String?) {
                if (value == null) remove(key) else {
                    map[key] = value
                    changed += key
                }
            }

            override fun putInt(key: String, value: Int) {
                map[key] = value
                changed += key
            }

            override fun putLong(key: String, value: Long) {
                map[key] = value
                changed += key
            }

            override fun putFloat(key: String, value: Float) {
                map[key] = value
                changed += key
            }

            override fun putBoolean(key: String, value: Boolean) {
                map[key] = value
                changed += key
            }

            override fun putStringSet(key: String, value: Set<String>?) {
                if (value == null) remove(key) else {
                    map[key] = value.toSet()
                    changed += key
                }
            }

            override fun remove(key: String) {
                if (map.remove(key) != null) changed += key
            }

            override fun clear() {
                map.clear()
                changed += null
            }
        }
        editor.block()
        listeners.toList().forEach { listener -> changed.forEach(listener) }
    }

    override fun registerListener(listener: (key: String?) -> Unit): () -> Unit {
        listeners += listener
        return { listeners -= listener }
    }
}
