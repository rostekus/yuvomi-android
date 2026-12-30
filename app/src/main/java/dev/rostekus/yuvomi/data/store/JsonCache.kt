package dev.rostekus.yuvomi.data.store

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class CachedEnvelope<T>(
    val updatedAtEpochMs: Long,
    val data: T
)

class JsonCache(private val cacheDir: File) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val lock = Any()

    init {
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
        }
    }

    fun <T> read(key: String, serializer: KSerializer<T>): CachedEnvelope<T>? {
        synchronized(lock) {
            val file = fileFor(key)
            if (!file.exists()) return null
            return runCatching {
                val raw = file.readText(Charsets.UTF_8)
                json.decodeFromString(CachedEnvelope.serializer(serializer), raw)
            }.getOrNull()
        }
    }

    fun <T> write(key: String, serializer: KSerializer<T>, value: T, nowEpochMs: Long = System.currentTimeMillis()) {
        synchronized(lock) {
            if (!cacheDir.exists()) cacheDir.mkdirs()
            val file = fileFor(key)
            val tmp = File(cacheDir, "${file.name}.tmp")
            val encoded = json.encodeToString(
                CachedEnvelope.serializer(serializer),
                CachedEnvelope(nowEpochMs, value)
            )
            tmp.writeText(encoded, Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(encoded, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    fun clearAll() {
        synchronized(lock) {
            cacheDir.listFiles()?.forEach { it.delete() }
        }
    }

    private fun fileFor(key: String): File {
        val safeName = key.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(cacheDir, "$safeName.json")
    }
}
