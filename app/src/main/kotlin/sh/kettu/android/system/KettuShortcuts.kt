package sh.kettu.android.system

import android.content.Context
import android.content.Intent
import androidx.core.app.Person
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import sh.kettu.android.R
import sh.kettu.android.app.KettuStrings
import sh.kettu.android.app.MainActivity
import sh.kettu.android.app.SessionRef

/**
 * Manages Android App Shortcuts (static launcher actions + dynamic recent sessions) and
 * Direct Share targets (Android Sharing Shortcuts API) for Kettu.
 *
 * Dynamic shortcuts are published with `longLived = true`, a [Person] identity, and the
 * [SHARE_TARGET_CATEGORY] declared in `res/xml/shortcuts.xml`, allowing the Android system
 * ShareSheet to surface active Kettu sessions directly in the top Direct Share row.
 */
object KettuShortcuts {
    const val ACTION_OPEN_NEW_SESSION = "sh.kettu.android.action.SHORTCUT_NEW_SESSION"
    const val ACTION_OPEN_SEARCH = "sh.kettu.android.action.SHORTCUT_SEARCH"
    const val ACTION_OPEN_OVERVIEW = "sh.kettu.android.action.SHORTCUT_OVERVIEW"
    const val ACTION_OPEN_SESSION = "sh.kettu.android.action.SHORTCUT_SESSION"

    const val SHARE_TARGET_CATEGORY = "sh.kettu.android.category.SHARE_SESSION"
    const val EXTRA_HOST_ID = "kettu_shortcut_host_id"
    const val EXTRA_SESSION_ID = "kettu_shortcut_session_id"

    const val SHORTCUT_ID_NEW_SESSION = "kettu_new_session"
    const val SHORTCUT_ID_SEARCH = "kettu_search"
    const val SHORTCUT_ID_OVERVIEW = "kettu_overview"
    private const val SESSION_PREFIX = "session:"
    private const val MAX_DYNAMIC_SHORTCUTS = 3

    @Volatile
    private var lastSyncedSignature: String? = null

    /** Snapshot of a session candidate eligible for dynamic shortcuts and Direct Share. */
    data class SessionCandidate(
        val hostId: String,
        val hostName: String,
        val sessionId: String,
        val title: String,
        val waitingCount: Int,
        val isRunning: Boolean,
        val updatedAt: Double,
    )

    /** Encodes a [SessionRef] into a stable shortcut ID shared between launcher and Direct Share. */
    fun sessionShortcutId(hostId: String, sessionId: String): String =
        "$SESSION_PREFIX$hostId:$sessionId"

    /** Decodes a shortcut ID produced by [sessionShortcutId], or returns null for other IDs. */
    fun parseSessionShortcutId(shortcutId: String?): SessionRef? {
        if (shortcutId.isNullOrBlank() || !shortcutId.startsWith(SESSION_PREFIX)) return null
        val payload = shortcutId.removePrefix(SESSION_PREFIX)
        val sep = payload.indexOf(':')
        if (sep <= 0 || sep >= payload.lastIndex) return null
        val hostId = payload.substring(0, sep)
        val sessionId = payload.substring(sep + 1)
        if (hostId.isBlank() || sessionId.isBlank()) return null
        return SessionRef(hostId = hostId, sessionId = sessionId)
    }

    /** Extracts a Direct Share target [SessionRef] from an incoming [Intent.ACTION_SEND] intent. */
    fun extractDirectShareSession(intent: Intent?): SessionRef? {
        if (intent == null) return null
        val shortcutId = intent.getStringExtra(ShortcutManagerCompat.EXTRA_SHORTCUT_ID)
            ?: intent.getStringExtra(Intent.EXTRA_SHORTCUT_ID)
        return parseSessionShortcutId(shortcutId)
    }

    /**
     * Ranks candidate sessions for launcher shortcuts and Direct Share:
     * 1. Sessions waiting for user approval (`waitingCount > 0`)
     * 2. Actively running sessions (`isRunning`)
     * 3. Most recently updated sessions
     */
    fun selectShortcutSessions(
        candidates: List<SessionCandidate>,
        maxCount: Int = MAX_DYNAMIC_SHORTCUTS,
    ): List<SessionCandidate> {
        if (candidates.isEmpty() || maxCount <= 0) return emptyList()
        return candidates
            .asSequence()
            .filter { it.hostId.isNotBlank() && it.sessionId.isNotBlank() }
            .distinctBy { it.hostId to it.sessionId }
            .sortedWith(
                compareByDescending<SessionCandidate> { it.waitingCount > 0 }
                    .thenByDescending { it.isRunning }
                    .thenByDescending { it.updatedAt },
            )
            .take(maxCount)
            .toList()
    }

    /** Publishes ranked recent/active sessions as dynamic launcher shortcuts & Direct Share targets. */
    fun syncDynamicSessionShortcuts(
        context: Context,
        candidates: List<SessionCandidate>,
    ) {
        val selected = selectShortcutSessions(candidates)
        val signature = selected.joinToString("|") {
            "${it.hostId}:${it.sessionId}:${it.title}:${it.hostName}:${it.waitingCount}:${it.isRunning}"
        }
        if (signature == lastSyncedSignature) return
        lastSyncedSignature = signature

        runCatching {
            val appContext = context.applicationContext
            val icon = IconCompat.createWithResource(appContext, R.mipmap.ic_launcher)
            val shortcuts = selected.mapIndexed { rank, item ->
                val cleanTitle = item.title.trim().ifBlank { KettuStrings.t("Untitled session") }
                val shortLabel = cleanTitle.take(28)
                val longLabel = if (item.hostName.isNotBlank()) {
                    "$cleanTitle · ${item.hostName}"
                } else {
                    cleanTitle
                }.take(60)
                val shortcutId = sessionShortcutId(item.hostId, item.sessionId)
                val openIntent = Intent(appContext, MainActivity::class.java).apply {
                    action = ACTION_OPEN_SESSION
                    putExtra(EXTRA_HOST_ID, item.hostId)
                    putExtra(EXTRA_SESSION_ID, item.sessionId)
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val person = Person.Builder()
                    .setKey(shortcutId)
                    .setName(longLabel)
                    .setIcon(icon)
                    .build()

                ShortcutInfoCompat.Builder(appContext, shortcutId)
                    .setShortLabel(shortLabel)
                    .setLongLabel(longLabel)
                    .setIcon(icon)
                    .setIntent(openIntent)
                    .setPerson(person)
                    .setCategories(setOf(SHARE_TARGET_CATEGORY))
                    .setLongLived(true)
                    .setRank(rank)
                    .build()
            }
            ShortcutManagerCompat.setDynamicShortcuts(appContext, shortcuts)
        }
    }

    /** Reports shortcut usage so Android ranks frequently used actions and Direct Share targets higher. */
    fun reportShortcutUsed(context: Context, shortcutId: String) {
        runCatching {
            ShortcutManagerCompat.reportShortcutUsed(context.applicationContext, shortcutId)
        }
    }

    /** Convenience wrapper for reporting a session shortcut or Direct Share target usage. */
    fun reportSessionUsed(context: Context, ref: SessionRef) {
        reportShortcutUsed(context, sessionShortcutId(ref.hostId, ref.sessionId))
    }
}
