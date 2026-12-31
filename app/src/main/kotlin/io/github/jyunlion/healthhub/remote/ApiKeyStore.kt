package io.github.jyunlion.healthhub.remote

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface ApiKeyStore {
    suspend fun read(): String?

    suspend fun isStored(): Boolean

    suspend fun write(apiKey: String): Boolean

    suspend fun clear()
}

class EncryptedApiKeyStore(
    private val file: File,
    alias: String,
    private val secretKey: () -> SecretKey = { androidKeystoreKey(alias) },
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ApiKeyStore {
    override suspend fun read(): String? = withContext(dispatcher) {
        try {
            if (!file.exists()) return@withContext null
            val bytes = file.readBytes()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
            String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: ProviderException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: IOException) {
            null
        }
    }

    override suspend fun isStored(): Boolean = withContext(dispatcher) { file.exists() }

    override suspend fun write(apiKey: String): Boolean = withContext(dispatcher) {
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            file.writeBytes(cipher.iv + cipher.doFinal(apiKey.toByteArray(Charsets.UTF_8)))
            true
        } catch (_: GeneralSecurityException) {
            false
        } catch (_: ProviderException) {
            false
        } catch (_: IOException) {
            false
        }
    }

    override suspend fun clear() {
        withContext(dispatcher) { file.delete() }
    }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
        const val IV_BYTES = 12
    }
}

private const val PROVIDER = "AndroidKeyStore"

private fun androidKeystoreKey(alias: String): SecretKey {
    val existing = KeyStore.getInstance(PROVIDER).apply { load(null) }.getKey(alias, null)
    if (existing != null) return existing as SecretKey
    val spec = KeyGenParameterSpec
        .Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .build()
    return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply { init(spec) }.generateKey()
}
