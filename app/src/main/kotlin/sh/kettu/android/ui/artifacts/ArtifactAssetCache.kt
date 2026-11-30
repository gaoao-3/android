package sh.kettu.android.ui.artifacts

import android.content.ComponentCallbacks2
import android.content.Context
import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe, byte-budgeted LRU cache with in-flight request coalescing for HTML artifact
 * subresources (CSS, JS, images, fonts, Canvas frames).
 *
 * Prevents duplicate host/relay fetches when multiple Canvas preview WebViews request shared
 * assets simultaneously, and keeps recently viewed artifacts instant when reopening or switching
 * versions/tabs.
 */
internal class ArtifactAssetStore(
    private val maxEntries: Int = 256,
    private val maxBytes: Long = 24L * 1024L * 1024L,
) {
    private val lock = Any()
    private val lru = LinkedHashMap<String, ByteArray>(64, 0.75f, true)
    private var currentBytes: Long = 0L
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<ByteArray>>()

    fun get(key: String): ByteArray? = synchronized(lock) { lru[key] }

    fun put(key: String, bytes: ByteArray) {
        val size = bytes.size.toLong()
        if (size > maxBytes) return
        synchronized(lock) {
            val prev = lru.put(key, bytes)
            if (prev != null) {
                currentBytes = (currentBytes - prev.size.toLong()).coerceAtLeast(0L)
            }
            currentBytes += size
            val iter = lru.entries.iterator()
            while ((lru.size > maxEntries || (currentBytes > maxBytes && lru.size > 1)) && iter.hasNext()) {
                val entry = iter.next()
                iter.remove()
                currentBytes = (currentBytes - entry.value.size.toLong()).coerceAtLeast(0L)
            }
        }
    }

    /**
     * Fetches [key] from cache or executes [loader] once while coalescing any concurrent callers
     * requesting the exact same [key]. Failed loads are never cached.
     */
    suspend fun getOrFetch(key: String, loader: suspend () -> ByteArray): ByteArray {
        get(key)?.let { return it }

        val created = CompletableDeferred<ByteArray>()
        val existing = inFlight.putIfAbsent(key, created)
        if (existing != null) {
            return existing.await()
        }

        return try {
            // Re-check cache after winning the race in case an earlier waiter just populated it.
            val bytes = get(key) ?: loader().also { put(key, it) }
            created.complete(bytes)
            bytes
        } catch (t: Throwable) {
            created.completeExceptionally(t)
            throw t
        } finally {
            inFlight.remove(key, created)
        }
    }

    /** Trims least-recently-used files down to [targetBytes] under memory pressure. */
    fun trimToBytes(targetBytes: Long) {
        val cap = targetBytes.coerceAtLeast(0L)
        synchronized(lock) {
            if (currentBytes <= cap) return
            val iter = lru.entries.iterator()
            while (currentBytes > cap && iter.hasNext()) {
                val entry = iter.next()
                iter.remove()
                currentBytes = (currentBytes - entry.value.size.toLong()).coerceAtLeast(0L)
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            lru.clear()
            currentBytes = 0L
        }
    }

    val entryCount: Int get() = synchronized(lock) { lru.size }
    val totalBytes: Long get() = synchronized(lock) { currentBytes }
}

/** Process-wide shared cache for HTML artifact files and the bundled `page-runtime.js` shim. */
internal object ArtifactAssetCache {
    val files = ArtifactAssetStore()

    fun trimMemory(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> files.clear()
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> files.trimToBytes(6L * 1024L * 1024L)
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> files.trimToBytes(4L * 1024L * 1024L)
        }
    }

    @Volatile
    private var cachedRuntimeScript: String? = null

    fun key(hostId: String, artifactId: String, version: Int, path: String): String =
        "$hostId\u0000$artifactId\u0000$version\u0000$path"

    /** Reads `assets/page-runtime.js` once per process instead of hitting disk on every viewer open. */
    fun runtimeScript(context: Context): String {
        cachedRuntimeScript?.let { return it }
        val loaded = runCatching {
            context.applicationContext.assets.open("page-runtime.js")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
        }.getOrNull().orEmpty()
        if (loaded.isNotEmpty()) {
            cachedRuntimeScript = loaded
        }
        return loaded
    }
}
