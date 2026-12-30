package dev.rostekus.yuvomi.data.store

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dev.rostekus.yuvomi.data.net.CustomHeader
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface SecretStore {
    fun getDeviceCredential(): String?
    fun setDeviceCredential(token: String?)
    fun getCustomHeaders(): List<CustomHeader>
    fun setCustomHeaders(headers: List<CustomHeader>)
    fun clearCredential()
    fun clearAll()
}

@Serializable
private data class SecretPayload(
    val credential: String? = null,
    val customHeaders: List<CustomHeader> = emptyList()
)

class AndroidKeystoreSecretStore(context: Context) : SecretStore {
    private val file = File(context.filesDir, "yuvomi_secrets.enc")
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val lock = Any()

    @Volatile
    private var cached: SecretPayload = loadFromDisk()

    override fun getDeviceCredential(): String? = cached.credential

    override fun setDeviceCredential(token: String?) {
        synchronized(lock) {
            val updated = cached.copy(credential = token?.takeIf { it.isNotBlank() })
            saveToDisk(updated)
            cached = updated
        }
    }

    override fun getCustomHeaders(): List<CustomHeader> = cached.customHeaders

    override fun setCustomHeaders(headers: List<CustomHeader>) {
        synchronized(lock) {
            val cleaned = headers
                .map { CustomHeader(it.name.trim(), it.value) }
                .filter { it.name.isNotEmpty() }
            val updated = cached.copy(customHeaders = cleaned)
            saveToDisk(updated)
            cached = updated
        }
    }

    override fun clearCredential() {
        setDeviceCredential(null)
    }

    override fun clearAll() {
        synchronized(lock) {
            if (file.exists()) {
                file.delete()
            }
            cached = SecretPayload()
        }
    }

    private fun loadFromDisk(): SecretPayload {
        if (!file.exists()) return SecretPayload()
        return runCatching {
            val bytes = file.readBytes()
            if (bytes.size <= GCM_IV_LENGTH) return SecretPayload()
            val iv = bytes.copyOfRange(0, GCM_IV_LENGTH)
            val cipherText = bytes.copyOfRange(GCM_IV_LENGTH, bytes.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val plain = cipher.doFinal(cipherText).toString(Charsets.UTF_8)
            json.decodeFromString<SecretPayload>(plain)
        }.getOrElse {
            SecretPayload()
        }
    }

    private fun saveToDisk(payload: SecretPayload) {
        val plainBytes = json.encodeToString(SecretPayload.serializer(), payload).toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainBytes)
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeBytes(iv + encrypted)
        if (!tmp.renameTo(file)) {
            file.writeBytes(iv + encrypted)
            tmp.delete()
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "yuvomi_secret_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128
    }
}
