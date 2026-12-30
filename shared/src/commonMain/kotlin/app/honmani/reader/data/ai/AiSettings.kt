package app.honmani.reader.data.ai

import app.honmani.reader.data.opds.CredentialCipher
import app.honmani.reader.data.opds.CredentialException
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.platform.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Device-local settings for optional BYOK Gemini sentence explanations and manga bubble reading.
 *
 * Disabled by default: no network request is made until [enabled] is turned on, an API key is
 * available through [resolveApiKey], and the reader explicitly invokes an action.
 *
 * The dedicated API key is encrypted with [CredentialCipher] and stored only in [deviceStore].
 */
class AiSettings(
    private val deviceStore: KeyValueStore,
    private val cipher: CredentialCipher,
    private val googleCloudKeyProvider: () -> String? = { null },
) {
    private val _enabled = MutableStateFlow(deviceStore.getBoolean(KEY_ENABLED, false))

    /** Whether optional AI features are enabled. Defaults to `false`. */
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _reuseGoogleCloudKey =
        MutableStateFlow(deviceStore.getBoolean(KEY_REUSE_GOOGLE_CLOUD_KEY, false))

    /** Whether [resolveApiKey] may fall back to the existing Google Cloud key when no dedicated key is set. */
    val reuseGoogleCloudKey: StateFlow<Boolean> = _reuseGoogleCloudKey.asStateFlow()

    private val _model = MutableStateFlow(sanitizeModel(deviceStore.getString(KEY_MODEL, null)))

    /** Active Gemini model identifier, always validated against [MODEL_ID_PATTERN]. */
    val model: StateFlow<String> = _model.asStateFlow()

    private val _hasDedicatedKey = MutableStateFlow(deviceStore.contains(KEY_GEMINI_KEY))

    /** Whether a dedicated Gemini API key is currently stored on this device. */
    val hasDedicatedKey: StateFlow<Boolean> = _hasDedicatedKey.asStateFlow()

    private val _privacyAccepted =
        MutableStateFlow(deviceStore.getBoolean(KEY_PRIVACY_ACCEPTED, false))

    /** Whether the reader has accepted the one-time data disclosure for sending text/images to Google. */
    val privacyAccepted: StateFlow<Boolean> = _privacyAccepted.asStateFlow()

    /** True when AI features are enabled and an API key can currently be resolved. */
    val isConfigured: Boolean
        get() = enabled.value && resolveApiKey() != null

    fun setEnabled(on: Boolean) {
        deviceStore.edit { putBoolean(KEY_ENABLED, on) }
        _enabled.value = on
    }

    fun setReuseGoogleCloudKey(reuse: Boolean) {
        deviceStore.edit { putBoolean(KEY_REUSE_GOOGLE_CLOUD_KEY, reuse) }
        _reuseGoogleCloudKey.value = reuse
    }

    /** Stores [modelId] if it passes strict validation; otherwise falls back to [DEFAULT_MODEL]. */
    fun setModel(modelId: String) {
        val clean = sanitizeModel(modelId)
        deviceStore.edit { putString(KEY_MODEL, clean) }
        _model.value = clean
    }

    fun setPrivacyAccepted(accepted: Boolean) {
        deviceStore.edit { putBoolean(KEY_PRIVACY_ACCEPTED, accepted) }
        _privacyAccepted.value = accepted
    }

    /**
     * Saves (or with a blank [plain] removes) the encrypted dedicated Gemini API key.
     * Returns `false` if [cipher] cannot encrypt the key, leaving the stored value unchanged.
     */
    fun setApiKey(plain: String): Boolean {
        val trimmed = plain.trim()
        if (trimmed.isEmpty()) {
            deviceStore.edit { remove(KEY_GEMINI_KEY) }
            _hasDedicatedKey.value = false
            return true
        }
        val encrypted = try {
            cipher.encrypt(trimmed)
        } catch (e: CredentialException) {
            HonmaniLog.w(TAG, "Failed to encrypt dedicated API key", e)
            return false
        }
        deviceStore.edit { putString(KEY_GEMINI_KEY, encrypted) }
        _hasDedicatedKey.value = true
        return true
    }

    /**
     * Returns the dedicated API key if stored and decryptable, otherwise falls back to
     * [googleCloudKeyProvider] when [reuseGoogleCloudKey] is enabled.
     *
     * If a stored dedicated key can no longer be decrypted, it is removed from [deviceStore].
     */
    fun resolveApiKey(): String? {
        val dedicated = readDedicatedKey()
        if (dedicated != null) return dedicated
        if (_reuseGoogleCloudKey.value) {
            return googleCloudKeyProvider()?.trim()?.ifEmpty { null }
        }
        return null
    }

    private fun readDedicatedKey(): String? {
        val stored = deviceStore.getString(KEY_GEMINI_KEY, null) ?: return null
        val decrypted = cipher.decrypt(stored)?.trim()?.ifEmpty { null }
        if (decrypted == null) {
            HonmaniLog.w(TAG, "Stored API key could not be decrypted; clearing it")
            deviceStore.edit { remove(KEY_GEMINI_KEY) }
            _hasDedicatedKey.value = false
        }
        return decrypted
    }

    companion object {
        private const val TAG = "AiSettings"

        const val DEFAULT_MODEL = "gemini-3.5-flash-lite"
        val PRESET_MODELS: List<String> = listOf(
            "gemini-3.5-flash-lite",
            "gemini-3.8-flash",
        )
        const val MAX_MODEL_LENGTH = 80
        private val MODEL_ID_PATTERN = Regex("^[a-zA-Z0-9._-]+$")

        const val KEY_ENABLED = "ai_enabled"
        const val KEY_GEMINI_KEY = "ai_gemini_key"
        const val KEY_REUSE_GOOGLE_CLOUD_KEY = "ai_reuse_google_cloud_key"
        const val KEY_MODEL = "ai_model"
        const val KEY_PRIVACY_ACCEPTED = "ai_privacy_accepted"

        /** Validates a model ID against [MODEL_ID_PATTERN] and [MAX_MODEL_LENGTH], else [DEFAULT_MODEL]. */
        fun sanitizeModel(raw: String?): String {
            return modelIdOrNull(raw) ?: DEFAULT_MODEL
        }

        /** The model ID in [raw], also as Google's pages write it ("models/…"); null if it is none. */
        fun modelIdOrNull(raw: String?): String? =
            raw?.trim()?.removePrefix("models/")?.takeIf { it.length <= MAX_MODEL_LENGTH && MODEL_ID_PATTERN.matches(it) }
    }
}
