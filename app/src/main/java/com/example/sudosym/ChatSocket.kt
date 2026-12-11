package com.example.sudosym
// ChatSocket.kt
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.atomic.AtomicLong

class ChatSocket(
    chatId: String,
    userId: String,
    authorization: String?,
    private val onConnected: () -> Unit,
    private val onEvent: (action: String, data: JsonObject?) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private val request = Request.Builder()
        .url(Net.baseUrl.newBuilder()
            .addPathSegments("ws/chats")
            .addPathSegment(chatId)
            .addQueryParameter("user_id", userId)
            .build())
        .apply { if (authorization != null) header("Authorization", authorization) }
        .build()
    private var ws: WebSocket? = null
    private var closed = false
    private var connected = false
    private var attemptId = 0L
    private val reconnect = Runnable {
        Log.d(TAG, "attempt=$attemptId retry started")
        connect()
    }

    // The activity and callbacks posted to main own the connection state.
    fun connect() {
        if (closed || ws != null) return
        main.removeCallbacks(reconnect)
        val attempt = nextAttempt.incrementAndGet()
        attemptId = attempt
        Log.d(TAG, "attempt=$attempt connecting")
        ws = Net.http.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "attempt=$attempt onOpen")
                main.post {
                    if (ws === webSocket) {
                        connected = true
                        onConnected()
                    }
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val root = JsonParser.parseString(text).asJsonObject
                val action = root.get("action").asString
                val data = root.get("data")?.takeIf { it.isJsonObject }?.asJsonObject
                main.post {
                    if (ws === webSocket) {
                        if (action == "created") Log.d(TAG, "attempt=$attempt created id=${data?.get("id")}")
                        onEvent(action, data)
                    }
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                Log.d(TAG, "attempt=$attempt onClosing code=$code reason=$reason")
                main.post {
                    if (ws === webSocket) connected = false
                }
                // An empty Close frame is reported as 1005, which cannot be sent back.
                webSocket.close(if (code == 1005) 1000 else code, null)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w(TAG, "attempt=$attempt onFailure http=${response?.code}", t)
                main.post { reconnectAfterDisconnect(webSocket) }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                Log.d(TAG, "attempt=$attempt onClosed code=$code reason=$reason")
                main.post { reconnectAfterDisconnect(webSocket) }
            }
        })
    }

    private fun reconnectAfterDisconnect(webSocket: WebSocket) {
        if (ws !== webSocket) return
        connected = false
        ws = null
        Log.d(TAG, "attempt=$attemptId retry scheduled in ${RETRY_DELAY_MS}ms")
        main.postDelayed(reconnect, RETRY_DELAY_MS)
    }

    fun create(text: String) = send { addProperty("action", "create"); addProperty("content", text) }
    fun update(id: String, text: String) = send {
        addProperty("action", "update"); addProperty("message_id", id); addProperty("content", text)
    }
    fun delete(id: String) = send { addProperty("action", "delete"); addProperty("message_id", id) }

    private fun send(build: JsonObject.() -> Unit): Boolean {
        if (!connected) return false
        return ws?.send(JsonObject().apply(build).toString()) == true
    }

    fun close() {
        closed = true
        connected = false
        main.removeCallbacks(reconnect)
        val socket = ws
        ws = null
        Log.d(TAG, "attempt=$attemptId closed by activity")
        socket?.close(1000, null)
    }

    private companion object {
        const val TAG = "SUDOSYM_SOCKET"
        const val RETRY_DELAY_MS = 3000L
        val nextAttempt = AtomicLong()
    }
}
