package uz.teleagent.ai.service

import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import uz.teleagent.ai.MainActivity
import uz.teleagent.ai.R
import uz.teleagent.ai.TeleAgentApp
import uz.teleagent.ai.engine.AgentEngine
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

class TelegramBotService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollingJob: Job? = null
    private var lastUpdateId = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val app = TeleAgentApp.instance
        val token = app.store.telegramBotToken
        if (token.isBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }

        startForeground(NOTIFICATION_ID, buildNotification("Telegram Bot ulangan — vazifalar kutilmoqda"))
        app.store.isTelegramBotRunning = true

        pollingJob?.cancel()
        pollingJob = scope.launch {
            val engine = AgentEngine(this@TelegramBotService, app.store)
            while (isActive) {
                try {
                    val updates = fetchUpdates(token, lastUpdateId + 1)
                    if (updates != null) {
                        for (i in 0 until updates.length()) {
                            val u = updates.getJSONObject(i)
                            val updateId = u.optLong("update_id")
                            if (updateId > lastUpdateId) lastUpdateId = updateId

                            val msg = u.optJSONObject("message") ?: continue
                            val chatId = msg.optJSONObject("chat")?.optLong("id")?.toString() ?: continue
                            val text = msg.optString("text", "").trim()
                            if (text.isBlank()) continue

                            val allowedOwner = app.store.telegramOwnerChatId
                            if (allowedOwner.isNotBlank() && allowedOwner != chatId) {
                                sendMessage(token, chatId, "⛔ Ruxsat yo'q. Ushbu bot faqat egasining Chat ID siga bog'langan.")
                                continue
                            }

                            val reply = engine.runQuickRemote(text)
                            sendMessage(token, chatId, reply)
                            app.store.addLog("telegram_bot", "Telegram", "Masofaviy buyruq: ${text.take(40)}", true)
                        }
                    }
                } catch (_: Exception) {
                    delay(4000)
                }
                delay(1500)
            }
        }

        return START_STICKY
    }

    private fun fetchUpdates(token: String, offset: Long) = try {
        val url = URL("https://api.telegram.org/bot$token/getUpdates?timeout=15&offset=$offset")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 20000
        }
        val body = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
        conn.disconnect()
        val json = JSONObject(body)
        if (json.optBoolean("ok")) json.optJSONArray("result") else null
    } catch (_: Exception) {
        null
    }

    private fun sendMessage(token: String, chatId: String, text: String) {
        try {
            val url = URL("https://api.telegram.org/bot$token/sendMessage")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 8000
                readTimeout = 10000
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            val payload = JSONObject()
                .put("chat_id", chatId)
                .put("text", text.take(4000))
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                it.write(payload.toString())
            }
            conn.responseCode
            conn.disconnect()
        } catch (_: Exception) {
            // ignore network hiccup
        }
    }

    private fun buildNotification(content: String) =
        NotificationCompat.Builder(this, TeleAgentApp.CHANNEL_TELEGRAM_BOT)
            .setSmallIcon(R.drawable.ic_spark)
            .setContentTitle("TeleAgent AI • Telegram Bridge")
            .setContentText(content)
            .setOngoing(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()

    override fun onDestroy() {
        TeleAgentApp.instance.store.isTelegramBotRunning = false
        pollingJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "uz.teleagent.ai.STOP_TG_BOT"
        private const val NOTIFICATION_ID = 7001
    }
}
