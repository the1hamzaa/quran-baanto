package com.example.data.firebase

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * The app's line to the Quran Baanto server (Cloudflare). Every call carries the phone's
 * Firebase sign-in token; the server works out who you are from it.
 */
object ServerApi {

    private val JSON_TYPE = "application/json".toMediaType()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .pingInterval(30, TimeUnit.SECONDS)
            .build()
    }

    val baseUrl: String get() = BuildConfig.SERVER_URL.trim().trimEnd('/')
    val isConfigured: Boolean get() = baseUrl.startsWith("https://") || baseUrl.startsWith("http://")

    class Reply(val status: Int, val text: String) {
        val ok get() = status in 200..299
        fun obj(): JSONObject? = runCatching { JSONObject(text) }.getOrNull()
    }

    /** One request. Null when offline, signed out, or the server couldn't be reached. */
    suspend fun call(method: String, path: String, body: JSONObject? = null): Reply? {
        if (!isConfigured) return null
        val token = FirebaseCoreManager.idToken() ?: return null
        val payload = (body ?: if (method == "GET") null else JSONObject())?.toString()?.toRequestBody(JSON_TYPE)
        val request = Request.Builder()
            .url(baseUrl + path)
            .header("Authorization", "Bearer $token")
            .method(method, payload)
            .build()
        return withContext(Dispatchers.IO) {
            runCatching { client.newCall(request).execute().use { Reply(it.code, it.body?.string().orEmpty()) } }.getOrNull()
        }
    }

    /**
     * A live room or circle: emits the fresh snapshot whenever anything changes, while collected.
     * Reconnects by itself after a drop (for example the phone switching networks).
     */
    fun live(path: String): Flow<JSONObject> = callbackFlow {
        if (!isConfigured) {
            close()
            return@callbackFlow
        }
        var socket: WebSocket? = null
        val job = launch {
            var wait = 1_000L
            while (isActive) {
                val token = FirebaseCoreManager.idToken()
                if (token == null) {
                    delay(wait); wait = (wait * 2).coerceAtMost(60_000L); continue
                }
                val ended = kotlinx.coroutines.CompletableDeferred<Boolean>() // true = deleted
                val wsUrl = baseUrl.replaceFirst("https://", "wss://").replaceFirst("http://", "ws://") + path
                socket = client.newWebSocket(
                    Request.Builder().url(wsUrl).header("Authorization", "Bearer $token").build(),
                    object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            wait = 1_000L
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            val obj = runCatching { JSONObject(text) }.getOrNull() ?: return
                            if (obj.optBoolean("deleted")) ended.complete(true) else trySend(obj)
                        }

                        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                            ended.complete(false)
                        }

                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                            // 404: the room or circle doesn't exist (any more).
                            ended.complete(response?.code == 404)
                        }
                    }
                )
                if (ended.await()) break
                delay(wait)
                wait = (wait * 2).coerceAtMost(60_000L)
            }
            close()
        }
        awaitClose {
            job.cancel()
            socket?.close(1000, "closed")
        }
    }
}
