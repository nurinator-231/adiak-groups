package az.adiak.teammaker.mobile.data

import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import java.io.IOException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class ApiException(
    val status: Int,
    val code: String?,
    val rawMessage: String,
) : Exception(rawMessage) {
    val isNetwork: Boolean get() = status == 0
    val isAuth: Boolean get() = status == 401 || code == "invalid_credentials" || code == "invalid_grant"
}

/**
 * Minimal Supabase client: GoTrue (auth) + PostgREST (tables and RPCs).
 *
 * The native app deliberately talks to the same endpoints as the web client and
 * never introduces new tables, RPCs or policies. Realtime arrives in the chat
 * phase on top of this same client.
 */
class SupabaseApi(
    private val baseUrl: String,
    private val anonKey: String,
    private val store: SessionStore,
) {
    val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    private val http = HttpClient(Android) {
        expectSuccess = false
        install(ContentNegotiation) { json(json) }
        install(HttpTimeout) {
            requestTimeoutMillis = 20_000
            connectTimeoutMillis = 15_000
            socketTimeoutMillis = 20_000
        }
    }

    private val refreshLock = Mutex()

    // ---------- auth ----------

    /** Web parity: a bare ID becomes <id>@classroom.app (main.js normId). */
    fun normalizeId(raw: String): String = az.adiak.teammaker.mobile.data.normalizeId(raw)

    suspend fun signIn(rawId: String, password: String): AuthSession {
        val body = buildJsonObject {
            put("email", normalizeId(rawId))
            put("password", password)
        }
        val resp = http.post("$baseUrl/auth/v1/token?grant_type=password") {
            header("apikey", anonKey)
            contentType(ContentType.Application.Json)
            setBody(body.toString())
        }
        val session = decodeAuth(resp)
        store.save(session, System.currentTimeMillis() + session.expiresIn * 1000L)
        return session
    }

    suspend fun refresh(): AuthSession {
        val current = store.load() ?: throw ApiException(401, "no_session", "not signed in")
        val body = buildJsonObject { put("refresh_token", current.refreshToken) }
        val resp = http.post("$baseUrl/auth/v1/token?grant_type=refresh_token") {
            header("apikey", anonKey)
            contentType(ContentType.Application.Json)
            setBody(body.toString())
        }
        val session = decodeAuth(resp)
        store.save(session, System.currentTimeMillis() + session.expiresIn * 1000L)
        return session
    }

    /** Access token, refreshed when it is about to expire. */
    private suspend fun token(): String {
        val s = store.load() ?: throw ApiException(401, "no_session", "not signed in")
        if (System.currentTimeMillis() < s.expiresAt - 60_000L) return s.accessToken
        return refreshLock.withLock {
            val again = store.load() ?: throw ApiException(401, "no_session", "not signed in")
            if (System.currentTimeMillis() < again.expiresAt - 60_000L) again.accessToken else refresh().accessToken
        }
    }

    suspend fun updatePassword(newPassword: String) {
        val body = buildJsonObject {
            put("password", newPassword)
            put("data", buildJsonObject { put("must_change", false) })
        }
        val resp = http.put("$baseUrl/auth/v1/user") {
            header("apikey", anonKey)
            header(HttpHeaders.Authorization, "Bearer ${token()}")
            contentType(ContentType.Application.Json)
            setBody(body.toString())
        }
        ensure(resp)
    }

    suspend fun signOut() {
        runCatching {
            http.post("$baseUrl/auth/v1/logout?scope=local") {
                header("apikey", anonKey)
                header(HttpHeaders.Authorization, "Bearer ${store.load()?.accessToken.orEmpty()}")
            }
        }
        store.clearSession()
    }

    // ---------- PostgREST ----------

    suspend fun select(
        table: String,
        select: String = "*",
        order: String? = null,
        ascending: Boolean = true,
        limit: Int? = null,
        eq: Map<String, String> = emptyMap(),
        /** Extra PostgREST filters already in `column=op.value` form, e.g. "id" to "gt.42". */
        filters: List<Pair<String, String>> = emptyList(),
    ): String {
        val q = buildString {
            append("select=").append(select)
            eq.forEach { (k, v) -> append("&").append(k).append("=eq.").append(v) }
            filters.forEach { (k, v) -> append("&").append(k).append("=").append(v) }
            if (order != null) append("&order=").append(order).append(if (ascending) ".asc" else ".desc")
            if (limit != null) append("&limit=").append(limit)
        }
        return authedGet("$baseUrl/rest/v1/$table?$q")
    }

    // ---------- storage ----------

    /** Uploads bytes to a bucket path as the signed-in user (same buckets as the web app). */
    suspend fun upload(bucket: String, path: String, bytes: ByteArray, mime: String) {
        val resp = authedRaw(attempt = 2) {
            http.put("$baseUrl/storage/v1/object/$bucket/$path") {
                header("apikey", anonKey)
                header(HttpHeaders.Authorization, "Bearer ${token()}")
                header("x-upsert", "true")
                contentType(ContentType.parse(mime))
                setBody(bytes)
            }
        }
        val text = resp.bodyAsText()
        if (!resp.status.isSuccess()) throw parseError(resp.status.value, text)
    }

    suspend fun download(bucket: String, path: String): ByteArray {
        val resp = authedRaw(attempt = 2) {
            http.get("$baseUrl/storage/v1/object/$bucket/$path") {
                header("apikey", anonKey)
                header(HttpHeaders.Authorization, "Bearer ${token()}")
            }
        }
        if (!resp.status.isSuccess()) throw parseError(resp.status.value, resp.bodyAsText())
        return resp.bodyAsBytes()
    }

    private suspend fun authedRaw(attempt: Int, call: suspend () -> HttpResponse): HttpResponse {
        val resp = try {
            call()
        } catch (e: IOException) {
            throw ApiException(0, "network", e.message ?: "network error")
        }
        if (resp.status.value == 401 && attempt > 1) {
            refreshLock.withLock { runCatching { refresh() } }
            return authedRaw(attempt - 1, call)
        }
        return resp
    }

    suspend fun rpc(fn: String, body: JsonObject = JsonObject(emptyMap())): String {
        return authed(attempt = 2) {
            val token = token()
            val resp = http.post("$baseUrl/rest/v1/rpc/$fn") {
                header("apikey", anonKey)
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
            resp
        }
    }

    /** POST /rest/v1/<table> — used only where the web client inserts a row directly. */
    suspend fun insert(table: String, row: JsonObject) {
        authed(attempt = 2) {
            val token = token()
            http.post("$baseUrl/rest/v1/$table") {
                header("apikey", anonKey)
                header(HttpHeaders.Authorization, "Bearer $token")
                header("Prefer", "return=minimal")
                contentType(ContentType.Application.Json)
                setBody(row.toString())
            }
        }
    }

    private suspend fun authedGet(url: String): String = authed(attempt = 2) {
        val token = token()
        http.get(url) {
            header("apikey", anonKey)
            header(HttpHeaders.Authorization, "Bearer $token")
            header(HttpHeaders.Accept, ContentType.Application.Json.toString())
        }
    }

    private suspend fun authed(attempt: Int, call: suspend () -> HttpResponse): String {
        val resp = try {
            call()
        } catch (e: IOException) {
            throw ApiException(0, "network", e.message ?: "network error")
        }
        if (resp.status.value == 401 && attempt > 1) {
            refreshLock.withLock { runCatching { refresh() } }
            return authed(attempt - 1, call)
        }
        val text = resp.bodyAsText()
        if (!resp.status.isSuccess()) throw parseError(resp.status.value, text)
        return text
    }

    private suspend fun decodeAuth(resp: HttpResponse): AuthSession {
        val text = try {
            resp.bodyAsText()
        } catch (e: IOException) {
            throw ApiException(0, "network", e.message ?: "network error")
        }
        if (!resp.status.isSuccess()) throw parseError(resp.status.value, text)
        return runCatching { json.decodeFromString<AuthSession>(text) }
            .getOrElse { throw ApiException(resp.status.value, "decode", "unexpected auth payload") }
    }

    private suspend fun ensure(resp: HttpResponse) {
        val text = try {
            resp.bodyAsText()
        } catch (e: IOException) {
            throw ApiException(0, "network", e.message ?: "network error")
        }
        if (!resp.status.isSuccess()) throw parseError(resp.status.value, text)
    }

    private fun parseError(status: Int, text: String): ApiException {
        if (text.isBlank()) return ApiException(status, null, "HTTP $status")
        val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
        val msg = obj?.get("msg")?.jsonPrimitive?.content
            ?: obj?.get("error_description")?.jsonPrimitive?.content
            ?: obj?.get("message")?.jsonPrimitive?.content
            ?: text.take(200)
        val code = obj?.get("error_code")?.jsonPrimitive?.content
            ?: obj?.get("error")?.jsonPrimitive?.content
        return ApiException(status, code, msg)
    }
}
