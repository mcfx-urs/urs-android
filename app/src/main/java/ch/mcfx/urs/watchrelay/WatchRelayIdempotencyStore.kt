package ch.mcfx.urs.watchrelay

import android.content.Context
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val PREFS_NAME = "watch_relay_idempotency"
private const val RETENTION_MILLIS = 7L * 24 * 60 * 60 * 1000

/**
 * Idempotency keys of the watch's logging requests, kept for seven days in
 * plain SharedPreferences so a retry after a relay or service restart is
 * still recognized. The watch resends a queued entry until it gets an
 * answer, so the same key can arrive more than once.
 */
class WatchRelayIdempotencyStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val mutex = Mutex()

    /**
     * Runs [action] unless [key] was already handled in the last seven days.
     * The key is stored only after [action] succeeded, so a failed write can
     * be retried. Without a key, [action] always runs.
     */
    suspend fun runOnce(key: String?, action: suspend () -> Unit) {
        if (key == null) {
            action()
            return
        }
        mutex.withLock {
            val now = System.currentTimeMillis()
            prune(now)
            if (prefs.contains(key)) return
            action()
            prefs.edit().putLong(key, now).commit()
        }
    }

    private fun prune(now: Long) {
        val expired = prefs.all.filter { (_, value) -> value !is Long || now - value > RETENTION_MILLIS }.keys
        if (expired.isNotEmpty()) {
            prefs.edit().apply { expired.forEach { remove(it) } }.commit()
        }
    }
}
