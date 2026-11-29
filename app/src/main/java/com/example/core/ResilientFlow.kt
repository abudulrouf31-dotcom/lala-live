package com.example.core

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.retryWhen
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min
import kotlin.random.Random

/**
 * Resilience and scalability primitives for LALA LIVE (10M-user architecture):
 * - Prevents uncaught Firestore `callbackFlow` exceptions (`UNAVAILABLE`, `PERMISSION_DENIED`,
 *   `DEADLINE_EXCEEDED`, `RESOURCE_EXHAUSTED`, network drops) from crashing `viewModelScope`
 *   or causing app restart loops.
 * - Retries transient network/backend failures with bounded exponential backoff + jitter.
 * - Provides thread-safe TTL caching and client-side write throttling to protect Firestore
 *   quotas and eliminate hot-document contention.
 */
object ResilientFlow {
    private const val TAG = "LalaResilientFlow"

    private val RETRYABLE_CODES = setOf(
        FirebaseFirestoreException.Code.UNAVAILABLE,
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
        FirebaseFirestoreException.Code.ABORTED,
        FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED,
        FirebaseFirestoreException.Code.INTERNAL,
        FirebaseFirestoreException.Code.UNKNOWN
    )

    fun isTransientFirestoreError(cause: Throwable): Boolean {
        val fsErr = generateSequence(cause) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        return fsErr != null && fsErr.code in RETRYABLE_CODES
    }

    /**
     * Wraps any Firestore snapshot Flow so it:
     * 1. Retries transient network/backend errors with capped exponential backoff + jitter.
     * 2. Logs and gracefully degrades on terminal errors (e.g. `PERMISSION_DENIED` during
     *    sign-out or role change) instead of crashing the coroutine scope / Android process.
     * 3. Always rethrows `CancellationException` so structured concurrency stays intact.
     */
    fun <T> Flow<T>.resilient(
        tag: String,
        fallback: T? = null,
        maxTransientRetries: Long = 5L,
        initialDelayMs: Long = 800L,
        maxDelayMs: Long = 15_000L
    ): Flow<T> = this
        .retryWhen { cause, attempt ->
            if (cause is CancellationException) throw cause
            if (isTransientFirestoreError(cause) && attempt < maxTransientRetries) {
                val baseDelay = min(maxDelayMs, initialDelayMs shl attempt.toInt().coerceAtMost(5))
                val jitter = Random.nextLong(0L, (baseDelay / 4L).coerceAtLeast(50L))
                Log.w(TAG, "[$tag] Transient Firestore error (attempt ${attempt + 1}): ${cause.message}. Retrying in ${baseDelay + jitter}ms")
                delay(baseDelay + jitter)
                true
            } else {
                false
            }
        }
        .catch { cause ->
            if (cause is CancellationException) throw cause
            Log.w(TAG, "[$tag] Firestore stream recovered safely from error: ${cause.message}")
            if (fallback != null) {
                emit(fallback)
            }
        }
}

/**
 * Lightweight, bounded thread-safe TTL cache for public/read-heavy documents
 * (banners, appSettings, levelConfig, vipConfig, virtual store catalog).
 */
class ScalableMemoryCache<K : Any, V : Any>(
    private val defaultTtlMs: Long = 60_000L,
    private val maxEntries: Int = 256
) {
    private data class Entry<V>(val value: V, val expiresAtMs: Long)
    private val store = ConcurrentHashMap<K, Entry<V>>()

    fun get(key: K, nowMs: Long = System.currentTimeMillis()): V? {
        val entry = store[key] ?: return null
        if (nowMs >= entry.expiresAtMs) {
            store.remove(key, entry)
            return null
        }
        return entry.value
    }

    fun put(key: K, value: V, ttlMs: Long = defaultTtlMs, nowMs: Long = System.currentTimeMillis()) {
        if (store.size >= maxEntries) {
            evictExpired(nowMs)
            if (store.size >= maxEntries) {
                val oldestKey = store.keys.firstOrNull()
                if (oldestKey != null) store.remove(oldestKey)
            }
        }
        store[key] = Entry(value, nowMs + ttlMs.coerceAtLeast(1_000L))
    }

    fun invalidate(key: K) {
        store.remove(key)
    }

    fun clear() {
        store.clear()
    }

    private fun evictExpired(nowMs: Long) {
        val it = store.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            if (nowMs >= e.value.expiresAtMs) {
                it.remove()
            }
        }
    }
}

/**
 * Session-scoped client throttle preventing duplicate burst writes (banner clicks/impressions,
 * profile syncs, button double-taps) at 10M-user concurrency.
 */
class ClientRateThrottle(private val minIntervalMs: Long) {
    private val lastActionTimes = ConcurrentHashMap<String, Long>()

    fun tryAcquire(key: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val prev = lastActionTimes[key]
        if (prev != null && (nowMs - prev) < minIntervalMs) {
            return false
        }
        lastActionTimes[key] = nowMs
        if (lastActionTimes.size > 512) {
            val cutoff = nowMs - (minIntervalMs * 4L)
            lastActionTimes.entries.removeIf { it.value < cutoff }
        }
        return true
    }

    fun reset(key: String) {
        lastActionTimes.remove(key)
    }

    fun clear() {
        lastActionTimes.clear()
    }
}
