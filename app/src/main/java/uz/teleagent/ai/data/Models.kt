package uz.teleagent.ai.data

import android.graphics.drawable.Drawable

enum class PermissionLevel(val labelUz: String, val badgeColorHex: String) {
    READ_ONLY("Faqat o'qish", "#2AABEE"),
    CONFIRM_WRITE("Tasdiqlash bilan", "#F59E0B"),
    FULL_ACCESS("To'liq ruxsat", "#10B981"),
    BLOCKED("Bloklangan", "#EF4444");

    companion object {
        fun fromName(name: String?): PermissionLevel =
            entries.firstOrNull { it.name == name } ?: CONFIRM_WRITE
    }
}

enum class AppCategory(val labelUz: String) {
    ALL("Barchasi"),
    CONNECTED("Ulangan"),
    MESSAGING("Messenjer"),
    SOCIAL("Ijtimoiy"),
    SYSTEM("Tizim"),
    TOOLS("Asboblar")
}

data class AppConnection(
    val packageName: String,
    val appName: String,
    val category: AppCategory,
    val isConnected: Boolean,
    val permissionLevel: PermissionLevel,
    val icon: Drawable? = null
)

enum class MessageRole {
    USER,
    AGENT,
    STEP_TRACE,
    CONFIRMATION,
    SYSTEM
}

enum class StepStatus {
    RUNNING,
    SUCCESS,
    ERROR,
    WAITING
}

data class AgentStep(
    val index: Int,
    val toolName: String,
    val thought: String,
    val inputSummary: String,
    val outputSummary: String = "",
    val status: StepStatus = StepStatus.RUNNING
)

data class PendingConfirmation(
    val id: String,
    val toolName: String,
    val targetApp: String,
    val actionTitle: String,
    val actionPreview: String,
    val resolved: Boolean = false,
    val approved: Boolean = false
)

data class ChatMessage(
    val id: String,
    val role: MessageRole,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isVoice: Boolean = false,
    val agentName: String = "TeleAgent Core",
    val steps: List<AgentStep> = emptyList(),
    val confirmation: PendingConfirmation? = null
)

data class AgentProfile(
    val id: String,
    val name: String,
    val roleTitle: String,
    val description: String,
    val accentHex: String,
    val systemPrompt: String,
    val allowedCategories: List<String>
)

data class Routine(
    val id: String,
    val title: String,
    val triggerLabel: String,
    val prompt: String,
    val agentId: String,
    val enabled: Boolean = true,
    val lastRunAt: Long = 0L
)

data class MemoryItem(
    val id: String,
    val title: String,
    val content: String,
    val category: String = "Umumiy",
    val createdAt: Long = System.currentTimeMillis()
)

data class ExecutionLog(
    val id: String,
    val timestamp: Long = System.currentTimeMillis(),
    val toolName: String,
    val targetApp: String,
    val summary: String,
    val success: Boolean
)

data class CapturedNotification(
    val id: String,
    val packageName: String,
    val appName: String,
    val sender: String,
    val text: String,
    val timestamp: Long,
    val canReply: Boolean,
    val notificationKey: String
)

enum class LlmProvider(
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String
) {
    LOCAL_SMART(
        "Mahalliy Smart Engine (Bepul)",
        "",
        "teleagent-local-v1"
    ),
    GEMINI(
        "Google Gemini API",
        "https://generativelanguage.googleapis.com",
        "gemini-2.5-flash"
    ),
    OPENAI(
        "OpenAI API",
        "https://api.openai.com/v1",
        "gpt-4o-mini"
    ),
    OPENROUTER(
        "OpenRouter (Barcha modellar)",
        "https://openrouter.ai/api/v1",
        "openai/gpt-4o-mini"
    ),
    ANTHROPIC(
        "Anthropic Claude API",
        "https://api.anthropic.com/v1",
        "claude-3-5-sonnet-20241022"
    ),
    CUSTOM(
        "Maxsus OpenAI-mos server",
        "https://api.groq.com/openai/v1",
        "llama-3.3-70b-versatile"
    );

    companion object {
        fun fromName(name: String?): LlmProvider =
            entries.firstOrNull { it.name == name } ?: LOCAL_SMART
    }
}
