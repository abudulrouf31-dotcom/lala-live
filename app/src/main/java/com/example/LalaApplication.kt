package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.os.Build
import android.util.Log
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Production Application class for LALA LIVE (10M-user stability & memory hardening):
 * 1. Configures ONE global memory-bounded Coil ImageLoader with animated GIF & WebP support
 *    (`ImageDecoderDecoder` on API 28+, `GifDecoder` below) so scrolling frames, avatars,
 *    and banners never leak extra ImageLoader instances or trigger OutOfMemoryError crashes.
 * 2. Evicts image memory caches cleanly on Android `onTrimMemory` / `onLowMemory` signals.
 * 3. Defers named Firestore cache setup until AFTER `configureAppCheck(...)` runs in
 *    `MainActivity.onCreate()`, preventing premature Firestore/AppCheck initialization crashes.
 */
class LalaApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        runCatching {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
        }.onFailure { err ->
            Log.e(TAG, "FirebaseApp.initializeApp notice: ${err.message}", err)
        }
        installCrashDiagnosticsHandler()
    }

    private fun installCrashDiagnosticsHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        val installed = crashHandlerInstalled.compareAndSet(false, true)
        if (!installed) return
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val stackSummary = throwable.stackTrace
                    .take(12)
                    .joinToString("\n") { "  at ${it.className}.${it.methodName}(${it.fileName}:${it.lineNumber})" }
                val message = "${throwable.javaClass.name}: ${throwable.message.orEmpty()}"
                Log.e(
                    TAG,
                    "FATAL uncaught exception on thread '${thread.name}': $message\n$stackSummary",
                    throwable
                )
                persistCrashDiagnostic(this, thread.name, message, stackSummary)
            } catch (_: Throwable) {
                // Never throw inside the global crash handler
            } finally {
                previous?.uncaughtException(thread, throwable)
            }
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.15) // Safe 15% RAM ceiling prevents LMK kills when Photo Picker or Camera launches
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "lala_image_cache"))
                    .maxSizeBytes(64L * 1024L * 1024L) // 64 MB bounded disk cache
                    .build()
            }
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .networkCachePolicy(CachePolicy.ENABLED)
            .respectCacheHeaders(false)
            .crossfade(180)
            .build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW || level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            runCatching {
                Coil.imageLoader(this).memoryCache?.trimMemory(level)
            }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching {
            Coil.imageLoader(this).memoryCache?.clear()
        }
    }

    companion object {
        private const val TAG = "LalaApplication"
        private const val CRASH_PREFS = "lala_crash_diagnostics"
        private const val KEY_LAST_CRASH_AT = "last_crash_at_ms"
        private const val KEY_LAST_CRASH_THREAD = "last_crash_thread"
        private const val KEY_LAST_CRASH_MSG = "last_crash_msg"
        private const val KEY_LAST_CRASH_STACK = "last_crash_stack"
        private const val KEY_RECENT_CRASH_COUNT = "recent_crash_count"
        private const val CRASH_LOOP_WINDOW_MS = 30_000L

        private val firestoreConfigured = AtomicBoolean(false)
        private val crashHandlerInstalled = AtomicBoolean(false)

        private fun persistCrashDiagnostic(
            context: Context,
            threadName: String,
            message: String,
            stackSummary: String
        ) {
            val now = System.currentTimeMillis()
            val prefs = context.applicationContext.getSharedPreferences(CRASH_PREFS, Context.MODE_PRIVATE)
            val prevAt = prefs.getLong(KEY_LAST_CRASH_AT, 0L)
            val prevCount = prefs.getInt(KEY_RECENT_CRASH_COUNT, 0)
            val nextCount = if (now - prevAt in 0L..CRASH_LOOP_WINDOW_MS) prevCount + 1 else 1
            prefs.edit()
                .putLong(KEY_LAST_CRASH_AT, now)
                .putString(KEY_LAST_CRASH_THREAD, threadName.take(64))
                .putString(KEY_LAST_CRASH_MSG, message.take(400))
                .putString(KEY_LAST_CRASH_STACK, stackSummary.take(1500))
                .putInt(KEY_RECENT_CRASH_COUNT, nextCount)
                .commit()
        }

        fun getLastCrashSummary(context: Context): String? {
            return runCatching {
                val prefs = context.applicationContext.getSharedPreferences(CRASH_PREFS, Context.MODE_PRIVATE)
                val msg = prefs.getString(KEY_LAST_CRASH_MSG, null) ?: return null
                val thread = prefs.getString(KEY_LAST_CRASH_THREAD, "unknown").orEmpty()
                val at = prefs.getLong(KEY_LAST_CRASH_AT, 0L)
                "[$at][$thread] $msg"
            }.getOrNull()
        }

        fun isRecoveringFromCrashLoop(context: Context): Boolean {
            return runCatching {
                val prefs = context.applicationContext.getSharedPreferences(CRASH_PREFS, Context.MODE_PRIVATE)
                val prevAt = prefs.getLong(KEY_LAST_CRASH_AT, 0L)
                val count = prefs.getInt(KEY_RECENT_CRASH_COUNT, 0)
                count >= 3 && (System.currentTimeMillis() - prevAt) in 0L..CRASH_LOOP_WINDOW_MS
            }.getOrDefault(false)
        }

        fun clearLastCrashSummary(context: Context) {
            runCatching {
                context.applicationContext
                    .getSharedPreferences(CRASH_PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .clear()
                    .apply()
            }
        }

        /**
         * Configures the named Firestore database (`R.string.firestore_database_id`) with bounded
         * 100 MB offline persistent cache. Must be called AFTER `configureAppCheck(...)`.
         */
        fun ensureFirestorePersistenceConfigured(context: Context) {
            if (!firestoreConfigured.compareAndSet(false, true)) return
            runCatching {
                val appCtx = context.applicationContext
                if (FirebaseApp.getApps(appCtx).isEmpty()) {
                    FirebaseApp.initializeApp(appCtx)
                }
                val dbId = appCtx.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                val cacheSettings = PersistentCacheSettings.newBuilder()
                    .setSizeBytes(100L * 1024L * 1024L) // 100 MB bounded offline cache
                    .build()
                val settings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(cacheSettings)
                    .build()
                db.firestoreSettings = settings
            }.onFailure { err ->
                Log.w(TAG, "Firestore cache settings already initialized or skipped: ${err.message}")
            }
        }
    }
}
