package dev.rostekus.yuvomi.data.repo

data class CachedResult<T>(
    val data: T,
    val isOffline: Boolean,
    val updatedAtEpochMs: Long
)
