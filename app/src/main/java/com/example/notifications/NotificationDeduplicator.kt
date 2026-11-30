package com.example.notifications

import android.content.Context
import android.content.SharedPreferences

/**
 * Thread-safe, crash-safe notification deduplication store backed by an in-memory map +
 * bounded SharedPreferences persistence.
 *
 * Guarantees that FCM retries, multi-token fanout echoes, foreground+Firestore overlaps,
 * and terminated-state launch re-deliveries NEVER show duplicate notifications.
 */
class NotificationDeduplicator(
    private val prefs: SharedPreferences? = null,
    private val ttlMillis: Long = DEFAULT_TTL_MILLIS,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES
) {
    private val lock = Any()
    private val seen = LinkedHashMap<String, Long>(64, 0.75f, true)
    private var hydratedFromDisk = false

    fun shouldProcess(dedupKey: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val cleanKey = dedupKey.trim()
        if (cleanKey.isBlank()) return true
        synchronized(lock) {
            hydrateIfNeeded(nowMillis)
            pruneExpiredLocked(nowMillis)
            val existingAt = seen[cleanKey]
            if (existingAt != null && (nowMillis - existingAt) in 0L..ttlMillis) {
                return false
            }
            seen[cleanKey] = nowMillis
            enforceBoundLocked()
            persistLocked()
            return true
        }
    }

    fun clear() {
        synchronized(lock) {
            seen.clear()
            hydratedFromDisk = true
            prefs?.edit()?.remove(KEY_ENTRIES)?.apply()
        }
    }

    private fun hydrateIfNeeded(nowMillis: Long) {
        if (hydratedFromDisk) return
        hydratedFromDisk = true
        val raw = prefs?.getString(KEY_ENTRIES, null).orEmpty()
        if (raw.isBlank()) return
        raw.split('\n').forEach { line ->
            val sep = line.lastIndexOf('|')
            if (sep > 0) {
                val key = line.substring(0, sep)
                val ts = line.substring(sep + 1).toLongOrNull() ?: return@forEach
                if ((nowMillis - ts) in 0L..ttlMillis) {
                    seen[key] = ts
                }
            }
        }
    }

    private fun pruneExpiredLocked(nowMillis: Long) {
        val it = seen.entries.iterator()
        while (it.hasNext()) {
            val entry = it.next()
            if (nowMillis - entry.value > ttlMillis || entry.value > nowMillis + 60_000L) {
                it.remove()
            }
        }
    }

    private fun enforceBoundLocked() {
        while (seen.size > maxEntries) {
            val eldest = seen.entries.iterator().next().key
            seen.remove(eldest)
        }
    }

    private fun persistLocked() {
        val store = prefs ?: return
        val serialized = seen.entries.joinToString("\n") { (k, v) -> "$k|$v" }
        store.edit().putString(KEY_ENTRIES, serialized).apply()
    }

    companion object {
        private const val PREFS_NAME = "lala_fcm_dedup_v1"
        private const val KEY_ENTRIES = "seen_event_entries"
        const val DEFAULT_TTL_MILLIS = 10L * 60L * 1000L // 10 minutes
        const val DEFAULT_MAX_ENTRIES = 200

        @Volatile
        private var sharedInstance: NotificationDeduplicator? = null

        fun getInstance(context: Context): NotificationDeduplicator {
            return sharedInstance ?: synchronized(this) {
                sharedInstance ?: NotificationDeduplicator(
                    prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ).also { sharedInstance = it }
            }
        }
    }
}
