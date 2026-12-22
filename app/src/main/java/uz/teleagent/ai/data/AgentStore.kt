package uz.teleagent.ai.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class AgentStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("teleagent_store_v1", Context.MODE_PRIVATE)

    // --- LLM & Telegram Settings ---

    var llmProvider: LlmProvider
        get() = LlmProvider.fromName(prefs.getString("llm_provider", LlmProvider.LOCAL_SMART.name))
        set(value) = prefs.edit().putString("llm_provider", value.name).apply()

    var apiKey: String
        get() = prefs.getString("api_key", "") ?: ""
        set(value) = prefs.edit().putString("api_key", value.trim()).apply()

    var modelName: String
        get() = prefs.getString("model_name", llmProvider.defaultModel) ?: llmProvider.defaultModel
        set(value) = prefs.edit().putString("model_name", value.trim()).apply()

    var baseUrl: String
        get() = prefs.getString("base_url", llmProvider.defaultBaseUrl) ?: llmProvider.defaultBaseUrl
        set(value) = prefs.edit().putString("base_url", value.trim()).apply()

    var telegramBotToken: String
        get() = prefs.getString("tg_bot_token", "") ?: ""
        set(value) = prefs.edit().putString("tg_bot_token", value.trim()).apply()

    var telegramOwnerChatId: String
        get() = prefs.getString("tg_owner_chat_id", "") ?: ""
        set(value) = prefs.edit().putString("tg_owner_chat_id", value.trim()).apply()

    var telegramBotUsername: String
        get() = prefs.getString("tg_bot_username", "") ?: ""
        set(value) = prefs.edit().putString("tg_bot_username", value.trim()).apply()

    var isTelegramBotRunning: Boolean
        get() = prefs.getBoolean("tg_bot_running", false)
        set(value) = prefs.edit().putBoolean("tg_bot_running", value).apply()

    var confirmBeforeSend: Boolean
        get() = prefs.getBoolean("safety_confirm_send", true)
        set(value) = prefs.edit().putBoolean("safety_confirm_send", value).apply()

    var blockOtpAndSecrets: Boolean
        get() = prefs.getBoolean("safety_block_otp", true)
        set(value) = prefs.edit().putBoolean("safety_block_otp", value).apply()

    var maxAgentSteps: Int
        get() = prefs.getInt("max_agent_steps", 8).coerceIn(3, 15)
        set(value) = prefs.edit().putInt("max_agent_steps", value.coerceIn(3, 15)).apply()

    var activeAgentId: String
        get() = prefs.getString("active_agent_id", "core") ?: "core"
        set(value) = prefs.edit().putString("active_agent_id", value).apply()

    var language: String
        get() = prefs.getString("language", "uz") ?: "uz"
        set(value) = prefs.edit().putString("language", value).apply()

    // --- Connected Apps Permissions ---

    private fun getAppsMap(): JSONObject {
        val raw = prefs.getString("connected_apps_json", "{}") ?: "{}"
        return try {
            JSONObject(raw)
        } catch (_: Exception) {
            JSONObject()
        }
    }

    private fun saveAppsMap(obj: JSONObject) {
        prefs.edit().putString("connected_apps_json", obj.toString()).apply()
    }

    fun isAppConnected(packageName: String): Boolean {
        val obj = getAppsMap()
        if (!obj.has(packageName)) {
            // Auto-connect popular messaging apps on first discovery for great UX
            return packageName in DEFAULT_CONNECTED_PACKAGES
        }
        return obj.optJSONObject(packageName)?.optBoolean("connected", false) ?: false
    }

    fun getAppPermission(packageName: String): PermissionLevel {
        val obj = getAppsMap()
        val rawPerm = obj.optJSONObject(packageName)?.optString("permission")
        return PermissionLevel.fromName(rawPerm)
    }

    fun setAppConnection(packageName: String, connected: Boolean, permission: PermissionLevel) {
        val obj = getAppsMap()
        val entry = JSONObject()
            .put("connected", connected)
            .put("permission", permission.name)
        obj.put(packageName, entry)
        saveAppsMap(obj)
    }

    fun getConnectedCount(installedPackages: List<String>): Int {
        return installedPackages.count { isAppConnected(it) }
    }

    // --- Agent Profiles (Rakazo-inspired multi-agent roster) ---

    fun getAgentProfiles(): List<AgentProfile> = listOf(
        AgentProfile(
            id = "core",
            name = "TeleAgent Core",
            roleTitle = "Asosiy Boshqaruvchi (OpenManus ReAct)",
            description = "Rejalashtirish, barcha ulangan ilovalarni boshqarish, xabarlar, qidiruv va murakkab ko'p bosqichli vazifalar.",
            accentHex = "#2AABEE",
            systemPrompt = "Sen TeleAgent Core — foydalanuvchining Android telefonidagi professional AI agentsan. OpenManus kabi reja tuzib, kerakli tool'larni ketma-ket ishlatib, vazifani oxirigacha bajar.",
            allowedCategories = listOf("Barchasi")
        ),
        AgentProfile(
            id = "telegram",
            name = "Telegram Manager",
            roleTitle = "Xabarlar va Guruhlar (Dictator uslubi)",
            description = "Telegram, WhatsApp, Instagram va SMS bildirishnomalarini o'qish, qisqacha xulosa berish va tasdiqlash bilan javob yozish.",
            accentHex = "#7C5CFF",
            systemPrompt = "Sen Telegram Manager agentsan. Bildirishnomalar va chatlarni tahlil qilib, aniq xulosa berasan. Xabar yuborishdan oldin xavfsizlik tasdig'ini so'raysan.",
            allowedCategories = listOf("Messenjer", "Ijtimoiy")
        ),
        AgentProfile(
            id = "research",
            name = "Research Analyst",
            roleTitle = "Qidiruv va Tahlil Mutaxassisi",
            description = "Internetdan ma'lumot qidirish, savollarga chuqur va aniq javob berish, natijalarni xotiraga saqlash.",
            accentHex = "#10B981",
            systemPrompt = "Sen Research Analyst agentsan. Faktlarga asoslangan, tartibli, tushunarli javoblar va amaliy tavsiyalar berasan.",
            allowedCategories = listOf("Asboblar", "Tizim")
        ),
        AgentProfile(
            id = "operator",
            name = "Device Operator",
            roleTitle = "Telefon Avtomatlashtirish",
            description = "Ilovalarni ochish, ekran tugmalarini bosish, matn kiritish, budilnik qo'yish va tizim sozlamalarini boshqarish.",
            accentHex = "#F59E0B",
            systemPrompt = "Sen Device Operator agentsan. Android ilovalarini ochish, Accessibility orqali ekranni o'qish va boshqarish vazifalarini puxta bajarasan.",
            allowedCategories = listOf("Tizim", "Asboblar")
        )
    )

    fun getActiveAgent(): AgentProfile {
        val id = activeAgentId
        return getAgentProfiles().firstOrNull { it.id == id } ?: getAgentProfiles().first()
    }

    // --- Routines (Rakazo-inspired automations) ---

    fun getRoutines(): MutableList<Routine> {
        val raw = prefs.getString("routines_json", null)
        if (raw == null) {
            val defaults = defaultRoutines()
            saveRoutines(defaults)
            return defaults
        }
        val list = mutableListOf<Routine>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    Routine(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        title = o.optString("title"),
                        triggerLabel = o.optString("triggerLabel"),
                        prompt = o.optString("prompt"),
                        agentId = o.optString("agentId", "core"),
                        enabled = o.optBoolean("enabled", true),
                        lastRunAt = o.optLong("lastRunAt", 0L)
                    )
                )
            }
        } catch (_: Exception) {
            return defaultRoutines()
        }
        return list
    }

    fun saveRoutines(list: List<Routine>) {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("title", r.title)
                    .put("triggerLabel", r.triggerLabel)
                    .put("prompt", r.prompt)
                    .put("agentId", r.agentId)
                    .put("enabled", r.enabled)
                    .put("lastRunAt", r.lastRunAt)
            )
        }
        prefs.edit().putString("routines_json", arr.toString()).apply()
    }

    private fun defaultRoutines(): MutableList<Routine> = mutableListOf(
        Routine(
            id = "rt_morning",
            title = "Ertalabki Xotira va Holat Tekshiruvi",
            triggerLabel = "Har kuni • 08:30",
            prompt = "Tizim holatini tekshirib, ulangan ilovalar va xotiradagi muhim eslatmalarni chiqarib ber.",
            agentId = "core",
            enabled = true
        ),
        Routine(
            id = "rt_health",
            title = "Ilovalar Ulanish Tekshiruvi",
            triggerLabel = "Qo'lda • Bir bosishda",
            prompt = "Ulangan barcha ilovalar va xizmatlar holatini tekshirib, hisobot ber.",
            agentId = "core",
            enabled = true
        ),
        Routine(
            id = "rt_open_tg",
            title = "Telegramni Tez Ochish",
            triggerLabel = "Tezkor Reja",
            prompt = "Telegram ilovasini och va oxirgi ekran holatini tekshir.",
            agentId = "operator",
            enabled = true
        )
    )

    // --- Memory Vault (Rakazo / Hindsight style) ---

    fun getMemories(): MutableList<MemoryItem> {
        val raw = prefs.getString("memories_json", null)
        if (raw == null) {
            val defaults = defaultMemories()
            saveMemories(defaults)
            return defaults
        }
        val list = mutableListOf<MemoryItem>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    MemoryItem(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        title = o.optString("title"),
                        content = o.optString("content"),
                        category = o.optString("category", "Umumiy"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        } catch (_: Exception) {
            return defaultMemories()
        }
        return list
    }

    fun saveMemories(list: List<MemoryItem>) {
        val arr = JSONArray()
        list.forEach { m ->
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("title", m.title)
                    .put("content", m.content)
                    .put("category", m.category)
                    .put("createdAt", m.createdAt)
            )
        }
        prefs.edit().putString("memories_json", arr.toString()).apply()
    }

    fun addMemory(title: String, content: String, category: String = "Umumiy"): MemoryItem {
        val list = getMemories()
        val item = MemoryItem(
            id = UUID.randomUUID().toString(),
            title = title,
            content = content,
            category = category
        )
        list.add(0, item)
        saveMemories(list)
        return item
    }

    fun deleteMemory(id: String) {
        val list = getMemories().filterNot { it.id == id }
        saveMemories(list)
    }

    private fun defaultMemories(): MutableList<MemoryItem> = mutableListOf(
        MemoryItem(
            id = "mem_lang",
            title = "Asosiy til",
            content = "Foydalanuvchi bilan asosan O'zbek tilida, aniq va qisqa javob berish.",
            category = "Afzallik"
        ),
        MemoryItem(
            id = "mem_safety",
            title = "Xavfsizlik qoidasi",
            content = "Xabar yuborish yoki muhim o'zgartirishlardan oldin har doim tasdiqlash so'rash.",
            category = "Xavfsizlik"
        ),
        MemoryItem(
            id = "mem_otp",
            title = "Maxfiy kodlar himoyasi",
            content = "OTP tasdiqlash kodlari va maxfiy chatlarni hech qachon o'qimaslik yoki yubormaslik.",
            category = "Xavfsizlik"
        )
    )

    // --- Execution Logs ---

    fun getLogs(): MutableList<ExecutionLog> {
        val raw = prefs.getString("exec_logs_json", "[]") ?: "[]"
        val list = mutableListOf<ExecutionLog>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    ExecutionLog(
                        id = o.optString("id"),
                        timestamp = o.optLong("timestamp"),
                        toolName = o.optString("toolName"),
                        targetApp = o.optString("targetApp"),
                        summary = o.optString("summary"),
                        success = o.optBoolean("success", true)
                    )
                )
            }
        } catch (_: Exception) {
            // ignore corrupted log
        }
        return list
    }

    fun addLog(toolName: String, targetApp: String, summary: String, success: Boolean) {
        val list = getLogs()
        list.add(
            0,
            ExecutionLog(
                id = UUID.randomUUID().toString(),
                toolName = toolName,
                targetApp = targetApp,
                summary = summary,
                success = success
            )
        )
        val trimmed = list.take(80)
        val arr = JSONArray()
        trimmed.forEach { l ->
            arr.put(
                JSONObject()
                    .put("id", l.id)
                    .put("timestamp", l.timestamp)
                    .put("toolName", l.toolName)
                    .put("targetApp", l.targetApp)
                    .put("summary", l.summary)
                    .put("success", l.success)
            )
        }
        prefs.edit().putString("exec_logs_json", arr.toString()).apply()
    }

    fun clearLogs() {
        prefs.edit().putString("exec_logs_json", "[]").apply()
    }

    // --- Chat History (in-memory + lightweight persistence) ---

    fun getExecutedTaskCount(): Int = prefs.getInt("executed_task_count", 0)

    fun incrementExecutedTaskCount() {
        prefs.edit().putInt("executed_task_count", getExecutedTaskCount() + 1).apply()
    }

    companion object {
        val DEFAULT_CONNECTED_PACKAGES = setOf(
            "org.telegram.messenger",
            "org.telegram.plus",
            "com.whatsapp",
            "com.instagram.android",
            "com.google.android.gm",
            "com.android.chrome",
            "com.google.android.youtube",
            "com.android.settings"
        )
    }
}
