package az.adiak.teammaker.mobile.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import az.adiak.teammaker.mobile.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "adiak-native")

data class StoredSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAt: Long,
    val userId: String?,
)

/**
 * Local persistence: auth tokens, the device session id (single-device rule,
 * same idea as localStorage `sid` in the web client) and the last snapshot so a
 * cold start shows the previous screen instantly.
 */
class SessionStore(private val context: Context) {

    private object Keys {
        val access = stringPreferencesKey("access_token")
        val refresh = stringPreferencesKey("refresh_token")
        val expiresKey = stringPreferencesKey("expires_at")
        val userId = stringPreferencesKey("user_id")
        val sid = stringPreferencesKey("sid")
        val theme = stringPreferencesKey("theme")
        val lastId = stringPreferencesKey("last_id")
        val lang = stringPreferencesKey("lang")
    }

    suspend fun load(): StoredSession? {
        val p = context.dataStore.data.first()
        val access = p[Keys.access] ?: return null
        val refresh = p[Keys.refresh] ?: return null
        return StoredSession(
            accessToken = access,
            refreshToken = refresh,
            expiresAt = p[Keys.expiresKey]?.toLongOrNull() ?: 0L,
            userId = p[Keys.userId],
        )
    }

    suspend fun save(session: AuthSession, expiresAt: Long) {
        context.dataStore.edit { p ->
            p[Keys.access] = session.accessToken
            p[Keys.refresh] = session.refreshToken
            p[Keys.expiresKey] = expiresAt.toString()
            session.user?.id?.let { p[Keys.userId] = it }
        }
    }

    suspend fun clearSession() {
        context.dataStore.edit { p ->
            p.remove(Keys.access)
            p.remove(Keys.refresh)
            p.remove(Keys.expiresKey)
            p.remove(Keys.userId)
            p.remove(Keys.sid)
        }
    }

    suspend fun clearAll() {
        context.dataStore.edit { it.clear() }
    }

    /** Stable per-install device id; created on first launch, kept across logins. */
    suspend fun deviceSessionId(): String {
        val existing = context.dataStore.data.first()[Keys.sid]
        if (existing != null) return existing
        val sid = buildString {
            append(kotlin.random.Random.nextLong(1, Long.MAX_VALUE).toString(36))
            append(System.currentTimeMillis().toString(36))
        }
        context.dataStore.edit { it[Keys.sid] = sid }
        return sid
    }

    suspend fun hasClaimed(): Boolean = context.dataStore.data.first()[Keys.sid] != null

    val themeFlow: Flow<ThemeMode> = context.dataStore.data.map { p ->
        when (p[Keys.theme]) {
            "light" -> ThemeMode.Light
            "dark" -> ThemeMode.Dark
            else -> ThemeMode.Auto
        }
    }

    suspend fun setTheme(mode: ThemeMode) {
        context.dataStore.edit { p ->
            when (mode) {
                ThemeMode.Auto -> p.remove(Keys.theme)
                ThemeMode.Light -> p[Keys.theme] = "light"
                ThemeMode.Dark -> p[Keys.theme] = "dark"
            }
        }
    }

    suspend fun lastId(): String = context.dataStore.data.first()[Keys.lastId].orEmpty()

    suspend fun rememberId(raw: String) {
        context.dataStore.edit { it[Keys.lastId] = raw.trim() }
    }

    val langFlow: Flow<String> = context.dataStore.data.map { it[Keys.lang] ?: "az" }

    suspend fun setLang(code: String) {
        context.dataStore.edit { it[Keys.lang] = code }
    }

    suspend fun saveSnapshot(uid: String, payload: String) {
        context.dataStore.edit { it[stringPreferencesKey("cache:$uid")] = payload }
    }

    suspend fun loadSnapshot(uid: String): String? =
        context.dataStore.data.first()[stringPreferencesKey("cache:$uid")]

    /**
     * Last message id the user has seen per channel. `message_reads` already covers
     * group and DM channels, but the class-wide `all` channel has no receipts, so the
     * unread badge for it is tracked on the device (same approach as the web app).
     */
    suspend fun seen(uid: String): Map<String, Long> {
        val raw = context.dataStore.data.first()[stringPreferencesKey("seen:$uid")].orEmpty()
        if (raw.isEmpty()) return emptyMap()
        return raw.split(';').mapNotNull { part ->
            val at = part.lastIndexOf('=')
            if (at <= 0) return@mapNotNull null
            val id = part.substring(at + 1).toLongOrNull() ?: return@mapNotNull null
            part.substring(0, at) to id
        }.toMap()
    }

    suspend fun markSeen(uid: String, channel: String, id: Long) {
        val current = seen(uid).toMutableMap()
        if ((current[channel] ?: 0L) >= id) return
        current[channel] = id
        val payload = current.entries.joinToString(";") { "${it.key}=${it.value}" }
        context.dataStore.edit { it[stringPreferencesKey("seen:$uid")] = payload }
    }
}
