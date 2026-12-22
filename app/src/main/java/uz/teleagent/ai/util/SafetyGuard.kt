package uz.teleagent.ai.util

import java.util.regex.Pattern

object SafetyGuard {

    private val otpPatterns = listOf(
        Pattern.compile("\\b(otp|login code|verification code|tasdiqlash kodi|kod|код подтверждения|пароль|password|2fa|pin)\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("telegram\\s+code", Pattern.CASE_INSENSITIVE),
        Pattern.compile("do not give this code", Pattern.CASE_INSENSITIVE),
        Pattern.compile("hech kimga bermang", Pattern.CASE_INSENSITIVE)
    )

    private val sixDigitCode = Pattern.compile("\\b\\d{5,8}\\b")

    fun looksSensitiveOtp(text: String): Boolean {
        if (text.isBlank()) return false
        val matchesKeyword = otpPatterns.any { it.matcher(text).find() }
        val hasCode = sixDigitCode.matcher(text).find()
        return matchesKeyword && hasCode
    }

    fun isHighRiskTool(toolName: String): Boolean {
        return toolName in setOf(
            "reply_notification",
            "send_telegram_message",
            "click_on_screen",
            "type_on_screen"
        )
    }
}
