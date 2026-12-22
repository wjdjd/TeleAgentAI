package uz.teleagent.ai.engine

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings
import uz.teleagent.ai.TeleAgentApp
import uz.teleagent.ai.data.AgentStore
import uz.teleagent.ai.data.PermissionLevel
import uz.teleagent.ai.service.AgentAccessibilityService
import uz.teleagent.ai.service.AgentNotificationService
import uz.teleagent.ai.util.AppDiscoveryUtil

data class ToolOutput(
    val success: Boolean,
    val summary: String,
    val targetApp: String = "TeleAgent AI"
)

class AgentToolRegistry(
    private val context: Context,
    private val store: AgentStore
) {

    fun execute(toolName: String, argument: String): ToolOutput {
        val output = when (toolName) {
            "check_system_status" -> checkSystemStatus()
            "list_connected_apps" -> listConnectedApps()
            "open_app" -> openApp(argument)
            "read_notifications" -> readNotifications(argument)
            "reply_notification" -> replyLatestNotification(argument)
            "read_screen" -> readScreen()
            "click_on_screen" -> clickOnScreen(argument)
            "type_on_screen" -> typeOnScreen(argument)
            "global_action" -> globalAction(argument)
            "web_search" -> webSearch(argument)
            "set_alarm" -> setAlarm(argument)
            "copy_clipboard" -> copyClipboard(argument)
            "save_memory" -> saveMemory(argument)
            "recall_memory" -> recallMemory()
            "open_settings" -> openSettings()
            "calculate" -> calculate(argument)
            else -> ToolOutput(false, "Noma'lum vosita: $toolName")
        }
        store.addLog(toolName, output.targetApp, output.summary.take(120), output.success)
        return output
    }

    private fun checkSystemStatus(): ToolOutput {
        val apps = AppDiscoveryUtil.loadInstalledApps(context, store)
        val connected = apps.count { it.isConnected }
        val access = AppDiscoveryUtil.isAccessibilityEnabled(context)
        val notif = AppDiscoveryUtil.isNotificationListenerEnabled(context)
        val tgBot = store.isTelegramBotRunning
        val summary = buildString {
            append("Tizim holati:\n")
            append("• Topilgan ilovalar: ${apps.size} ta (Ulangan: $connected ta)\n")
            append("• Ekran boshqaruvi (Accessibility): ${if (access) "FAOL" else "O'chirilgan — Ilovalar bo'limidan yoqing"}\n")
            append("• Bildirishnoma o'qish: ${if (notif) "FAOL" else "O'chirilgan — Ilovalar bo'limidan yoqing"}\n")
            append("• Telegram Bot Bridge: ${if (tgBot) "FAOL" else "To'xtatilgan"}\n")
            append("• AI Model: ${store.llmProvider.displayName} (${store.modelName})")
        }
        return ToolOutput(true, summary, "Tizim")
    }

    private fun listConnectedApps(): ToolOutput {
        val connected = AppDiscoveryUtil.loadInstalledApps(context, store).filter { it.isConnected }
        if (connected.isEmpty()) {
            return ToolOutput(true, "Hozircha ulangan ilovalar yo'q. Ilovalar bo'limidan kerakli ilovalarni ulang.", "Ilovalar")
        }
        val lines = connected.take(15).joinToString("\n") {
            "• ${it.appName} — ${it.permissionLevel.labelUz}"
        }
        val extra = if (connected.size > 15) "\n...va yana ${connected.size - 15} ta ilova" else ""
        return ToolOutput(true, "Ulangan ilovalar (${connected.size} ta):\n$lines$extra", "Ilovalar")
    }

    private fun openApp(query: String): ToolOutput {
        val q = query.trim().lowercase()
        if (q.isBlank()) return ToolOutput(false, "Ilova nomi ko'rsatilmagan.", "Ilovalar")

        val apps = AppDiscoveryUtil.loadInstalledApps(context, store)
        val target = apps.firstOrNull {
            it.appName.lowercase() == q || it.packageName.lowercase() == q
        } ?: apps.firstOrNull {
            it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        } ?: return ToolOutput(false, "\"$query\" nomli ilova telefonda topilmadi.", "Ilovalar")

        if (target.permissionLevel == PermissionLevel.BLOCKED) {
            return ToolOutput(false, "${target.appName} xavfsizlik sozlamalarida bloklangan.", target.appName)
        }

        val launchIntent = context.packageManager.getLaunchIntentForPackage(target.packageName)
            ?: return ToolOutput(false, "${target.appName} ni ochib bo'lmadi.", target.appName)

        return try {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            ToolOutput(true, "${target.appName} (${target.packageName}) muvaffaqiyatli ochildi.", target.appName)
        } catch (e: Exception) {
            ToolOutput(false, "Ochishda xatolik: ${e.message}", target.appName)
        }
    }

    private fun readNotifications(filter: String): ToolOutput {
        if (!AppDiscoveryUtil.isNotificationListenerEnabled(context)) {
            return ToolOutput(
                false,
                "Bildirishnomalarni o'qish xizmati yoqilmagan. \"Ilovalar\" bo'limidan ruxsat bering.",
                "Bildirishnomalar"
            )
        }
        val list = TeleAgentApp.instance.recentNotifications
        val filtered = if (filter.isBlank() || filter.lowercase() == "all") {
            list.take(10)
        } else {
            val f = filter.lowercase()
            list.filter {
                it.appName.lowercase().contains(f) ||
                    it.sender.lowercase().contains(f) ||
                    it.text.lowercase().contains(f)
            }.take(10)
        }
        if (filtered.isEmpty()) {
            return ToolOutput(true, "Yangi bildirishnomalar topilmadi. Ulangan ilovalardan xabar kelishi bilan shu yerda ko'rinadi.", "Bildirishnomalar")
        }
        val text = filtered.joinToString("\n") {
            "• [${it.appName}] ${it.sender}: ${it.text}"
        }
        return ToolOutput(true, "Oxirgi bildirishnomalar (${filtered.size} ta):\n$text", "Bildirishnomalar")
    }

    private fun replyLatestNotification(replyText: String): ToolOutput {
        val service = AgentNotificationService.instance
            ?: return ToolOutput(false, "Notification Listener xizmati faol emas.", "Bildirishnomalar")
        val target = TeleAgentApp.instance.recentNotifications.firstOrNull { it.canReply }
            ?: return ToolOutput(false, "Javob berish mumkin bo'lgan yangi xabar topilmadi.", "Bildirishnomalar")
        val ok = service.sendReply(target.notificationKey, replyText)
        return if (ok) {
            ToolOutput(true, "${target.appName} da ${target.sender} ga javob yuborildi: \"$replyText\"", target.appName)
        } else {
            ToolOutput(false, "Javob yuborib bo'lmadi.", target.appName)
        }
    }

    private fun readScreen(): ToolOutput {
        val svc = AgentAccessibilityService.instance
            ?: return ToolOutput(
                false,
                "Ekran boshqaruvi (Accessibility) xizmati yoqilmagan. \"Ilovalar\" bo'limidan yoqing.",
                "Accessibility"
            )
        val lines = svc.readScreenText(30)
        if (lines.isEmpty()) {
            return ToolOutput(true, "Hozirgi ekranda o'qiladigan matn topilmadi (${svc.currentPackageName}).", svc.currentPackageName.ifBlank { "Ekran" })
        }
        return ToolOutput(
            true,
            "Faol ilova: ${svc.currentPackageName}\nEkran matnlari:\n• " + lines.take(20).joinToString("\n• "),
            svc.currentPackageName.ifBlank { "Ekran" }
        )
    }

    private fun clickOnScreen(query: String): ToolOutput {
        val svc = AgentAccessibilityService.instance
            ?: return ToolOutput(false, "Accessibility xizmati faol emas.", "Accessibility")
        val ok = svc.clickByText(query)
        return if (ok) ToolOutput(true, "\"$query\" tugmasi bosildi.", svc.currentPackageName.ifBlank { "Ekran" })
        else ToolOutput(false, "Ekranda \"$query\" topilmadi.", svc.currentPackageName.ifBlank { "Ekran" })
    }

    private fun typeOnScreen(text: String): ToolOutput {
        val svc = AgentAccessibilityService.instance
            ?: return ToolOutput(false, "Accessibility xizmati faol emas.", "Accessibility")
        val ok = svc.typeIntoFocusedField(text)
        return if (ok) ToolOutput(true, "Matn kiritildi: \"$text\"", svc.currentPackageName.ifBlank { "Ekran" })
        else ToolOutput(false, "Ekranda faol matn maydoni topilmadi.", svc.currentPackageName.ifBlank { "Ekran" })
    }

    private fun globalAction(action: String): ToolOutput {
        val svc = AgentAccessibilityService.instance
            ?: return ToolOutput(false, "Accessibility xizmati faol emas.", "Accessibility")
        val ok = svc.performNavAction(action)
        return if (ok) ToolOutput(true, "Tizim harakati bajarildi: $action", "Tizim")
        else ToolOutput(false, "Noma'lum tizim harakati: $action", "Tizim")
    }

    private fun webSearch(query: String): ToolOutput {
        val q = query.trim()
        if (q.isBlank()) return ToolOutput(false, "Qidiruv so'zi bo'sh.", "Brauzer")
        return try {
            val url = "https://www.google.com/search?q=" + Uri.encode(q)
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ToolOutput(true, "Brauzerda qidiruv ochildi: \"$q\"", "Brauzer")
        } catch (e: Exception) {
            ToolOutput(false, "Brauzerni ochib bo'lmadi: ${e.message}", "Brauzer")
        }
    }

    private fun setAlarm(timeArg: String): ToolOutput {
        val match = Regex("(\\d{1,2}):(\\d{2})").find(timeArg)
        val hour = match?.groupValues?.get(1)?.toIntOrNull() ?: 8
        val min = match?.groupValues?.get(2)?.toIntOrNull() ?: 0
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
                putExtra(AlarmClock.EXTRA_MINUTES, min.coerceIn(0, 59))
                putExtra(AlarmClock.EXTRA_MESSAGE, "TeleAgent AI")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ToolOutput(true, "Budilnik sozlandi: %02d:%02d".format(hour, min), "Soat")
        } catch (e: Exception) {
            ToolOutput(false, "Budilnik qo'yib bo'lmadi: ${e.message}", "Soat")
        }
    }

    private fun copyClipboard(text: String): ToolOutput {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("TeleAgent AI", text))
        return ToolOutput(true, "Matn buferga nusxalandi.", "Clipboard")
    }

    private fun saveMemory(raw: String): ToolOutput {
        val parts = raw.split(":", limit = 2)
        val title = if (parts.size == 2) parts[0].trim() else "Eslatma"
        val content = if (parts.size == 2) parts[1].trim() else raw.trim()
        if (content.isBlank()) return ToolOutput(false, "Saqlash uchun matn bo'sh.", "Xotira")
        store.addMemory(title.ifBlank { "Eslatma" }, content, "Agent")
        return ToolOutput(true, "Xotiraga saqlandi: $title — $content", "Xotira")
    }

    private fun recallMemory(): ToolOutput {
        val mems = store.getMemories().take(8)
        if (mems.isEmpty()) return ToolOutput(true, "Xotira bo'sh.", "Xotira")
        val text = mems.joinToString("\n") { "• ${it.title}: ${it.content}" }
        return ToolOutput(true, "Saqlangan xotiralar (${mems.size} ta):\n$text", "Xotira")
    }

    private fun openSettings(): ToolOutput {
        return try {
            val intent = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ToolOutput(true, "Telefon sozlamalari ochildi.", "Sozlamalar")
        } catch (e: Exception) {
            ToolOutput(false, "Sozlamalarni ochib bo'lmadi: ${e.message}", "Sozlamalar")
        }
    }

    private fun calculate(expr: String): ToolOutput {
        val clean = expr.replace("[^0-9+\\-*/(). ]".toRegex(), "").trim()
        if (clean.isBlank()) return ToolOutput(false, "Ifoda topilmadi.", "Kalkulyator")
        return try {
            val value = SimpleMathEvaluator.eval(clean)
            val formatted = if (value == value.toLong().toDouble()) value.toLong().toString() else "%.4f".format(value).trimEnd('0').trimEnd('.')
            ToolOutput(true, "$clean = $formatted", "Kalkulyator")
        } catch (_: Exception) {
            ToolOutput(false, "Hisoblab bo'lmadi: $clean", "Kalkulyator")
        }
    }

    private object SimpleMathEvaluator {
        fun eval(str: String): Double = object {
            var pos = -1
            var ch = 0

            fun nextChar() {
                ch = if (++pos < str.length) str[pos].code else -1
            }

            fun eat(charToEat: Int): Boolean {
                while (ch == ' '.code) nextChar()
                if (ch == charToEat) {
                    nextChar()
                    return true
                }
                return false
            }

            fun parse(): Double {
                nextChar()
                val x = parseExpression()
                if (pos < str.length) throw RuntimeException("Unexpected: " + ch.toChar())
                return x
            }

            fun parseExpression(): Double {
                var x = parseTerm()
                while (true) {
                    x = when {
                        eat('+'.code) -> x + parseTerm()
                        eat('-'.code) -> x - parseTerm()
                        else -> return x
                    }
                }
            }

            fun parseTerm(): Double {
                var x = parseFactor()
                while (true) {
                    x = when {
                        eat('*'.code) -> x * parseFactor()
                        eat('/'.code) -> x / parseFactor()
                        else -> return x
                    }
                }
            }

            fun parseFactor(): Double {
                if (eat('+'.code)) return parseFactor()
                if (eat('-'.code)) return -parseFactor()
                var x: Double
                val startPos = pos
                if (eat('('.code)) {
                    x = parseExpression()
                    eat(')'.code)
                } else if (ch in '0'.code..'9'.code || ch == '.'.code) {
                    while (ch in '0'.code..'9'.code || ch == '.'.code) nextChar()
                    x = str.substring(startPos, pos).toDouble()
                } else {
                    throw RuntimeException("Unexpected: " + ch.toChar())
                }
                return x
            }
        }.parse()
    }
}
