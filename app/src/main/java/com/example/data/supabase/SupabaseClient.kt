package com.example.data.supabase

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * Lightweight zero-dependency PostgREST / RPC HTTP client for Supabase free-tier scaling.
 * Reads `BuildConfig.SUPABASE_URL` and `BuildConfig.SUPABASE_ANON_KEY` (injected via `.env`).
 */
object SupabaseClient {
    data class HttpResult(
        val isSuccess: Boolean,
        val code: Int,
        val body: String
    )

    val baseUrl: String
        get() = try {
            BuildConfig.SUPABASE_URL.trim().trimEnd('/')
        } catch (_: Throwable) {
            ""
        }

    val anonKey: String
        get() {
            val pub = try { BuildConfig.SUPABASE_PUBLISHABLE_KEY.trim() } catch (_: Throwable) { "" }
            if (pub.isNotBlank()) return pub
            return try { BuildConfig.SUPABASE_ANON_KEY.trim() } catch (_: Throwable) { "" }
        }

    val isConfigured: Boolean
        get() = baseUrl.startsWith("https://") && anonKey.length > 20

    suspend fun getRest(pathWithQuery: String): HttpResult = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext HttpResult(false, 0, "Supabase not configured")
        request(
            method = "GET",
            fullUrl = "$baseUrl/rest/v1/$pathWithQuery",
            jsonBody = null,
            preferHeader = null
        )
    }

    suspend fun upsertRest(
        table: String,
        payload: JSONObject,
        onConflict: String? = null
    ): HttpResult = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext HttpResult(false, 0, "Supabase not configured")
        val query = if (!onConflict.isNullOrBlank()) "?on_conflict=$onConflict" else ""
        request(
            method = "POST",
            fullUrl = "$baseUrl/rest/v1/$table$query",
            jsonBody = payload.toString(),
            preferHeader = "resolution=merge-duplicates,return=minimal"
        )
    }

    suspend fun callRpc(fnName: String, params: JSONObject): HttpResult = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext HttpResult(false, 0, "Supabase not configured")
        request(
            method = "POST",
            fullUrl = "$baseUrl/rest/v1/rpc/$fnName",
            jsonBody = params.toString(),
            preferHeader = "return=representation"
        )
    }

    fun parseJsonArrayOrNull(raw: String): JSONArray? = try {
        val trimmed = raw.trim()
        if (trimmed.startsWith("[")) JSONArray(trimmed) else null
    } catch (_: Throwable) {
        null
    }

    fun parseJsonObjectOrNull(raw: String): JSONObject? = try {
        val trimmed = raw.trim()
        if (trimmed.startsWith("{")) JSONObject(trimmed) else null
    } catch (_: Throwable) {
        null
    }

    private fun request(
        method: String,
        fullUrl: String,
        jsonBody: String?,
        preferHeader: String?
    ): HttpResult {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 8000
                readTimeout = 10000
                setRequestProperty("apikey", anonKey)
                // Only send Bearer token if key is a legacy 3-part JWT; sb_publishable_* keys use apikey header only
                if (anonKey.count { it == '.' } == 2) {
                    setRequestProperty("Authorization", "Bearer $anonKey")
                }
                setRequestProperty("Accept", "application/json")
                if (!preferHeader.isNullOrBlank()) {
                    setRequestProperty("Prefer", preferHeader)
                }
                if (jsonBody != null) {
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    doOutput = true
                    OutputStreamWriter(outputStream, StandardCharsets.UTF_8).use { writer ->
                        writer.write(jsonBody)
                        writer.flush()
                    }
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use(BufferedReader::readText).orEmpty()
            HttpResult(code in 200..299, code, body)
        } catch (t: Throwable) {
            HttpResult(false, -1, t.message ?: "Network error")
        } finally {
            try { conn?.disconnect() } catch (_: Throwable) {}
        }
    }
}
