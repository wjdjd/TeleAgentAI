package uz.teleagent.ai

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import uz.teleagent.ai.data.AgentStore
import uz.teleagent.ai.data.CapturedNotification
import uz.teleagent.ai.data.ChatMessage
import uz.teleagent.ai.data.MessageRole
import java.util.concurrent.CopyOnWriteArrayList

class TeleAgentApp : Application() {

    lateinit var store: AgentStore
        private set

    val chatHistory = CopyOnWriteArrayList<ChatMessage>()
    val recentNotifications = CopyOnWriteArrayList<CapturedNotification>()

    override fun onCreate() {
        super.onCreate()
        instance = this
        store = AgentStore(this)
        createNotificationChannels()

        if (chatHistory.isEmpty()) {
            chatHistory.add(
                ChatMessage(
                    id = "welcome_1",
                    role = MessageRole.AGENT,
                    agentName = store.getActiveAgent().name,
                    text = "Assalomu alaykum! Men **TeleAgent AI** — OpenManus, Rakazo va Telegram Dictator arxitekturasi asosida yaratilgan universal telefon agentingizman.\n\n" +
                        "Nima qila olaman:\n" +
                        "• Telefondagi **barcha ilovalarga** ulanaman va ruxsat darajasi bilan boshqaraman\n" +
                        "• **Telegram, WhatsApp, Instagram, SMS** bildirishnomalarini o'qib xulosa qilaman\n" +
                        "• **Ovozli buyruqlar** orqali vazifa qabul qilaman\n" +
                        "• Xavfsizlik uchun **xabar yuborishdan oldin tasdiq** so'rayman\n\n" +
                        "Pastdan vazifa yozing yoki mikrofon tugmasini bosing!"
                )
            )
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val botChannel = NotificationChannel(
                CHANNEL_TELEGRAM_BOT,
                "Telegram Bot Bridge",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "TeleAgent AI Telegram bot aloqa xizmati"
            }
            val agentChannel = NotificationChannel(
                CHANNEL_AGENT_STATUS,
                "Agent Vazifalari",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Bajarilgan AI agent vazifalari haqida bildirishnoma"
            }
            manager.createNotificationChannel(botChannel)
            manager.createNotificationChannel(agentChannel)
        }
    }

    companion object {
        const val CHANNEL_TELEGRAM_BOT = "teleagent_bot_channel"
        const val CHANNEL_AGENT_STATUS = "teleagent_status_channel"

        lateinit var instance: TeleAgentApp
            private set
    }
}
