package dev.rostekus.yuvomi.data.db

/** Data newer than this is shown as-is; screens do not hit the server again. */
const val FRESH_MS = 30_000L

/** Time of the last write request this app sent. Data synced before it is considered stale. */
object MutationClock { @Volatile var last: Long = 0L }

suspend fun isFresh(dao: SyncDao, key: String, maxAgeMs: Long = FRESH_MS): Boolean {
    val at = dao.get(key) ?: return false
    if (at <= MutationClock.last) return false
    val age = System.currentTimeMillis() - at
    return age in 0..maxAgeMs
}

suspend fun markSynced(dao: SyncDao, key: String) = dao.put(SyncRow(key, System.currentTimeMillis()))
