package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.ApiProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.secureKeysDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "dk_jarvis_secure_keys",
)

interface ApiKeyStorage {
    suspend fun saveApiKey(provider: ApiProvider, apiKey: String)
    suspend fun getApiKey(provider: ApiProvider): String?
    suspend fun deleteApiKey(provider: ApiProvider)
    suspend fun hasApiKey(provider: ApiProvider): Boolean
}

/**
 * Encrypts user-provided API keys using an AndroidKeyStore AES-256-GCM secret key
 * and stores only the ciphertext + IV in app-private DataStore preferences.
 */
class AndroidKeystoreApiKeyStore(private val context: Context) : ApiKeyStorage {

    private val appContext = context.applicationContext

    private fun keyPref(provider: ApiProvider) = stringPreferencesKey("enc_key_${provider.id}")
    private fun ivPref(provider: ApiProvider) = stringPreferencesKey("enc_iv_${provider.id}")

    private fun getOrCreateAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE,
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    override suspend fun saveApiKey(provider: ApiProvider, apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            deleteApiKey(provider)
            return
        }
        withContext(Dispatchers.IO) {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
            val encrypted = cipher.doFinal(trimmed.toByteArray(StandardCharsets.UTF_8))
            val iv = cipher.iv
            val encB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            appContext.secureKeysDataStore.edit { prefs ->
                prefs[keyPref(provider)] = encB64
                prefs[ivPref(provider)] = ivB64
            }
        }
    }

    override suspend fun getApiKey(provider: ApiProvider): String? = withContext(Dispatchers.IO) {
        val prefs = appContext.secureKeysDataStore.data.first()
        val encB64 = prefs[keyPref(provider)] ?: return@withContext null
        val ivB64 = prefs[ivPref(provider)] ?: return@withContext null
        return@withContext try {
            val encrypted = Base64.decode(encB64, Base64.NO_WRAP)
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainBytes = cipher.doFinal(encrypted)
            String(plainBytes, StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun deleteApiKey(provider: ApiProvider) {
        withContext(Dispatchers.IO) {
            appContext.secureKeysDataStore.edit { prefs ->
                prefs.remove(keyPref(provider))
                prefs.remove(ivPref(provider))
            }
        }
    }

    override suspend fun hasApiKey(provider: ApiProvider): Boolean {
        val prefs = appContext.secureKeysDataStore.data.first()
        return !prefs[keyPref(provider)].isNullOrBlank() && !prefs[ivPref(provider)].isNullOrBlank()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "dk_jarvis_api_key_master"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}

class InMemoryApiKeyStore : ApiKeyStorage {
    private val map = mutableMapOf<ApiProvider, String>()

    override suspend fun saveApiKey(provider: ApiProvider, apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) map.remove(provider) else map[provider] = trimmed
    }

    override suspend fun getApiKey(provider: ApiProvider): String? = map[provider]

    override suspend fun deleteApiKey(provider: ApiProvider) {
        map.remove(provider)
    }

    override suspend fun hasApiKey(provider: ApiProvider): Boolean = !map[provider].isNullOrBlank()
}
