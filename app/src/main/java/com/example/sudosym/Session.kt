package com.example.sudosym

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object Session {
    private const val KEY_ALIAS = "sudosym.user_session"
    private const val TOKEN = "encrypted_token"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val TAG_BITS = 128
    private const val IV_BYTES = 12

    private fun prefs(context: Context) =
        context.getSharedPreferences("session", Context.MODE_PRIVATE)

    fun userId(context: Context): String? = prefs(context).getString("uid", null)

    suspend fun save(context: Context, session: LoginSessionDto): Boolean = withContext(Dispatchers.IO) {
        val token = session.accessToken?.takeIf { it.isNotBlank() } ?: return@withContext false
        val encrypted = try {
            val store = keyStore()
            val key = store.getKey(KEY_ALIAS, null) as? SecretKey ?: generateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            Base64.encodeToString(cipher.iv + cipher.doFinal(token.toByteArray()), Base64.NO_WRAP)
        } catch (_: GeneralSecurityException) {
            return@withContext false
        } catch (_: IOException) {
            return@withContext false
        } catch (_: ProviderException) {
            return@withContext false
        }
        prefs(context).edit().putString("uid", session.id).putString(TOKEN, encrypted).commit()
    }

    suspend fun authorization(context: Context): String? = withContext(Dispatchers.IO) {
        val stored = prefs(context).getString(TOKEN, null) ?: return@withContext null
        try {
            val encrypted = Base64.decode(stored, Base64.NO_WRAP)
            if (encrypted.size <= IV_BYTES) return@withContext null
            val key = keyStore().getKey(KEY_ALIAS, null) as? SecretKey ?: return@withContext null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, encrypted, 0, IV_BYTES))
            val token = cipher.doFinal(encrypted, IV_BYTES, encrypted.size - IV_BYTES)
            "Bearer ${token.decodeToString()}"
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IOException) {
            null
        } catch (_: ProviderException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    fun clearAuthorization(context: Context) {
        prefs(context).edit().remove(TOKEN).apply()
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
    }

    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun generateKey(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return generator.generateKey()
    }
}
