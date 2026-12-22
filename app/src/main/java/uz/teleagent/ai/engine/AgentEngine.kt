package uz.teleagent.ai.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import uz.teleagent.ai.data.AgentStep
import uz.teleagent.ai.data.AgentStore
import uz.teleagent.ai.data.LlmProvider
import uz.teleagent.ai.data.PendingConfirmation
import uz.teleagent.ai.data.StepStatus
import uz.teleagent.ai.util.SafetyGuard
import java.util.UUID

class AgentEngine(
    private val context: Context,
    private val store: AgentStore
) {

    private val tools = AgentToolRegistry(context, store)
    private val llm = LlmClient(store)

    data class AgentResponse(
        val finalText: String,
        val steps: List<AgentStep>,
        val confirmationNeeded: PendingConfirmation? = null
    )

    suspend fun runTask(
        userPrompt: String,
        onStepUpdate: (AgentStep) -> Unit
    ): AgentResponse = withContext(Dispatchers.IO) {
        val activeAgent = store.getActiveAgent()
        val steps = mutableListOf<AgentStep>()
        val lower = userPrompt.lowercase()

        // Step 1: Planning (OpenManus style)
        val planStep = AgentStep(
            index = 1,
            toolName = "planner",
            thought = "${activeAgent.name} vazifani tahlil qilib, bajarish rejasini tuzmoqda...",
            inputSummary = userPrompt.take(70),
            status = StepStatus.RUNNING
        )
        steps.add(planStep)
        onStepUpdate(planStep)

        // Dictator-inspired safety gate before sending external messages
        val wantsSend = (lower.contains("yubor") || lower.contains("jo'nat") || lower.contains("send")) &&
            (lower.contains(":") || lower.contains("telegram") || lower.contains("sms") || lower.contains("email"))
        if (wantsSend && store.confirmBeforeSend) {
            val preview = extractMessageText(userPrompt)
            val toolName = when {
                lower.contains("sms") -> "send_sms"
                lower.contains("email") || lower.contains("gmail") -> "send_email"
                lower.contains("telegram") -> "open_telegram"
                else -> "share_to_app"
            }
            val updatedPlan = planStep.copy(
                outputSummary = "Xavfsizlik tasdig'i talab qilinadi (Dictator Safety Gate)",
                status = StepStatus.WAITING
            )
            steps[0] = updatedPlan
            onStepUpdate(updatedPlan)

            val confirmation = PendingConfirmation(
                id = UUID.randomUUID().toString(),
                toolName = toolName,
                targetApp = when (toolName) {
                    "open_telegram" -> "Telegram"
                    "send_sms" -> "SMS"
                    "send_email" -> "Email"
                    else -> "Tanlangan ilova"
                },
                actionTitle = "Xabarni tayyorlab yuborishni tasdiqlang",
                actionPreview = preview
            )
            return@withContext AgentResponse(
                finalText = "Xavfsizlik qoidasiga ko'ra, xabar yuborishdan oldin sizning tasdig'ingiz kerak.",
                steps = steps,
                confirmationNeeded = confirmation
            )
        }

        // Fast deterministic local tools (works offline!)
        val plannedTool = inferLocalTool(userPrompt)
        if (plannedTool != null) {
            val donePlan = planStep.copy(
                outputSummary = "Reja tayyor → `${plannedTool.first}` vositasi tanlandi",
                status = StepStatus.SUCCESS
            )
            steps[0] = donePlan
            onStepUpdate(donePlan)

            val execStep = AgentStep(
                index = 2,
                toolName = plannedTool.first,
                thought = "Tanlangan vositani telefonda ishga tushiryapman...",
                inputSummary = plannedTool.second.take(60),
                status = StepStatus.RUNNING
            )
            steps.add(execStep)
            onStepUpdate(execStep)

            val toolOut = tools.execute(plannedTool.first, plannedTool.second)
            val doneExec = execStep.copy(
                outputSummary = toolOut.summary.take(140),
                status = if (toolOut.success) StepStatus.SUCCESS else StepStatus.ERROR
            )
            steps[1] = doneExec
            onStepUpdate(doneExec)
            store.incrementExecutedTaskCount()

            val finalReply = if (store.llmProvider != LlmProvider.LOCAL_SMART && store.apiKey.isNotBlank()) {
                val llmRes = llm.complete(
                    systemPrompt = buildSystemPrompt(activeAgent.systemPrompt),
                    userPrompt = "Foydalanuvchi vazifasi: $userPrompt\nTool (${plannedTool.first}) natijasi:\n${toolOut.summary}\n\nO'zbek tilida qisqa va professional xulosa ber."
                )
                if (llmRes.ok) llmRes.text else toolOut.summary
            } else {
                toolOut.summary
            }
            return@withContext AgentResponse(finalReply, steps)
        }

        // Real LLM with OpenManus-style tool selection JSON
        if (store.llmProvider != LlmProvider.LOCAL_SMART && store.apiKey.isNotBlank()) {
            val donePlan = planStep.copy(
                outputSummary = "${store.llmProvider.displayName} bilan muloqot boshlandi",
                status = StepStatus.SUCCESS
            )
            steps[0] = donePlan
            onStepUpdate(donePlan)

            val step2 = AgentStep(
                index = 2,
                toolName = store.modelName,
                thought = "AI model fikrlamoqda...",
                inputSummary = userPrompt.take(70),
                status = StepStatus.RUNNING
            )
            steps.add(step2)
            onStepUpdate(step2)

            val llmRes = llm.complete(
                systemPrompt = buildSystemPrompt(activeAgent.systemPrompt),
                userPrompt = userPrompt
            )
            return@withContext if (llmRes.ok) {
                val toolCall = parseToolCallIfAny(llmRes.text)
                if (toolCall != null) {
                    val toolOut = tools.execute(toolCall.first, toolCall.second)
                    val done2 = step2.copy(
                        outputSummary = "${toolCall.first} bajarildi",
                        status = if (toolOut.success) StepStatus.SUCCESS else StepStatus.ERROR
                    )
                    steps[1] = done2
                    onStepUpdate(done2)
                    store.incrementExecutedTaskCount()
                    AgentResponse(toolOut.summary, steps)
                } else {
                    val done2 = step2.copy(outputSummary = "Javob tayyor", status = StepStatus.SUCCESS)
                    steps[1] = done2
                    onStepUpdate(done2)
                    store.incrementExecutedTaskCount()
                    AgentResponse(llmRes.text, steps)
                }
            } else {
                val err2 = step2.copy(outputSummary = llmRes.error.take(100), status = StepStatus.ERROR)
                steps[1] = err2
                onStepUpdate(err2)
                AgentResponse(
                    "⚠️ AI modelga ulanishda xatolik: ${llmRes.error}\n\n" +
                        "Sozlamalar bo'limidan API kalitni tekshiring yoki \"Mahalliy Smart Engine\" rejimidan foydalaning.",
                    steps
                )
            }
        }

        // Smart local fallback response
        val donePlan = planStep.copy(outputSummary = "Mahalliy aqlli tahlil bajarildi", status = StepStatus.SUCCESS)
        steps[0] = donePlan
        onStepUpdate(donePlan)
        store.incrementExecutedTaskCount()

        val helpText = "Buyrug'ingiz qabul qilindi: \"$userPrompt\"\n\n" +
            "Hozir **Mahalliy Smart Engine** (API kalitsiz rejim) ishlamoqda. Darhol quyidagi vazifalarni bajaraman:\n" +
            "• `Telegramni och` / `YouTube ni och` / `Settings ni och`\n" +
            "• `Telegramga yubor: Salom, ishlar qalay?`\n" +
            "• `SMS yubor: Bugun soat 18:00 da uchrashamiz`\n" +
            "• `Ulangan ilovalar` yoki `Tizim holati`\n" +
            "• `Qidir: <mavzu>` (Google qidiruv)\n" +
            "• `Budilnik 07:30` (Budilnik qo'yish)\n" +
            "• `Eslab qol: Sarlavha: matn` (Xotiraga saqlash)\n" +
            "• `Hisobla: (25 * 4) + 120`\n\n" +
            "Ixtiyoriy savol-javob va chuqur AI rejalashtirish uchun **Sozlamalar** bo'limida Gemini / OpenAI / OpenRouter API kalitini kiriting!"

        AgentResponse(helpText, steps)
    }

    suspend fun executeConfirmedAction(confirmation: PendingConfirmation): ToolOutput =
        withContext(Dispatchers.IO) {
            store.incrementExecutedTaskCount()
            tools.execute(confirmation.toolName, confirmation.actionPreview)
        }

    suspend fun runQuickRemote(prompt: String): String {
        val result = runTask(prompt) {}
        return if (result.confirmationNeeded != null && SafetyGuard.isHighRiskTool(result.confirmationNeeded.toolName)) {
            "🔒 Xavfsizlik uchun bu amal telefon ilovasida tasdiqlashni talab qiladi:\n${result.confirmationNeeded.actionPreview}"
        } else {
            result.finalText
        }
    }

    private fun inferLocalTool(prompt: String): Pair<String, String>? {
        val p = prompt.trim()
        val l = p.lowercase()

        return when {
            l.contains("holat") || (l.contains("tekshir") && l.contains("ulan")) || l.contains("status") ->
                "check_system_status" to ""

            l.contains("ulangan ilova") || l.contains("qaysi ilova") || l.contains("connected app") ->
                "list_connected_apps" to ""

            l.startsWith("eslab qol") || l.startsWith("xotiraga") || l.startsWith("remember") -> {
                val payload = p.substringAfter(":", p.replace(Regex("^(eslab qol|xotiraga saqla|remember)", RegexOption.IGNORE_CASE), "")).trim()
                "save_memory" to payload
            }

            l.contains("xotira") && (l.contains("ko'r") || l.contains("o'qi") || l.contains("nima")) ->
                "recall_memory" to ""

            l.startsWith("qidir") || l.startsWith("search") || l.contains("google") -> {
                val q = p.substringAfter(":", p.replace(Regex("^(qidir|search|googledan qidir)", RegexOption.IGNORE_CASE), "")).trim()
                if (q.isNotBlank()) "web_search" to q else null
            }

            l.contains("budilnik") || l.contains("alarm") ->
                "set_alarm" to p

            l.startsWith("hisobla") || Regex("^\\s*[0-9(][0-9+\\-*/(). ]+[0-9)]\\s*$").matches(p) -> {
                val expr = p.substringAfter(":", p).trim()
                "calculate" to expr
            }

            l.contains("sozlamalar") && l.contains("och") ->
                "open_settings" to ""

            l.endsWith("ni och") || l.endsWith("och") || l.startsWith("och ") || l.startsWith("open ") -> {
                val appName = p
                    .replace(Regex("^(och|open|ilovasini och)\\s+", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("\\s*(ilovasini|ilovani|ni)?\\s*(och|ochib ber|ishga tushir)$", RegexOption.IGNORE_CASE), "")
                    .trim()
                if (appName.isNotBlank()) "open_app" to appName else null
            }

            else -> null
        }
    }

    private fun extractMessageText(prompt: String): String {
        val afterColon = prompt.substringAfter(":", "").trim()
        return if (afterColon.isNotBlank()) afterColon else prompt
    }

    private fun buildSystemPrompt(base: String): String {
        val mems = store.getMemories().take(5).joinToString("\n") { "- ${it.title}: ${it.content}" }
        return """
            $base
            Foydalanuvchi xotirasi:
            $mems
            
            Mavjud vositalar (agar amal bajarish kerak bo'lsa faqat JSON qaytaring: {"tool":"nom","arg":"qiymat"}):
            - open_app (arg: ilova nomi)
            - open_telegram (arg: yuboriladigan matn)
            - share_to_app (arg: ilova|matn)
            - send_sms (arg: sms matni)
            - send_email (arg: email matni)
            - web_search (arg: qidiruv matni)
            - set_alarm (arg: HH:mm)
            - save_memory (arg: Sarlavha: matn)
            - recall_memory (arg: "")
            - check_system_status (arg: "")
            - list_connected_apps (arg: "")
            - calculate (arg: matematik ifoda)
            
            Agar oddiy savol bo'lsa, to'g'ridan-to'g'ri O'zbek tilida chiroyli, aniq javob bering.
        """.trimIndent()
    }

    private fun parseToolCallIfAny(text: String): Pair<String, String>? {
        val trimmed = text.trim()
        val jsonStr = if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            trimmed
        } else {
            val start = trimmed.indexOf("{\"tool\"")
            val end = trimmed.lastIndexOf("}")
            if (start >= 0 && end > start) trimmed.substring(start, end + 1) else return null
        }
        return try {
            val obj = JSONObject(jsonStr)
            val tool = obj.optString("tool").trim()
            val arg = obj.optString("arg").trim()
            if (tool.isNotBlank()) tool to arg else null
        } catch (_: Exception) {
            null
        }
    }
}
