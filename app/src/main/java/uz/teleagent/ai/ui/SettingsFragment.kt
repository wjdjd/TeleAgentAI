package uz.teleagent.ai.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import uz.teleagent.ai.R
import uz.teleagent.ai.TeleAgentApp
import uz.teleagent.ai.data.LlmProvider
import uz.teleagent.ai.engine.LlmClient
import uz.teleagent.ai.service.TelegramBotService
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

class SettingsFragment : Fragment() {

    private lateinit var tvBadgeAi: TextView
    private lateinit var tvBadgeTg: TextView
    private lateinit var tvProviderHint: TextView
    private lateinit var spinnerProvider: Spinner
    private lateinit var etApiKey: EditText
    private lateinit var etModel: EditText
    private lateinit var etBaseUrl: EditText
    private lateinit var tvTestResult: TextView
    private lateinit var etTgToken: EditText
    private lateinit var etTgOwner: EditText
    private lateinit var tvTgResult: TextView
    private lateinit var btnToggleTg: MaterialButton

    private var apiKeyVisible = false
    private var tgTokenVisible = false
    private var verifiedBotUsername: String = ""

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_settings, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val store = TeleAgentApp.instance.store

        tvBadgeAi = view.findViewById(R.id.tv_badge_ai_status)
        tvBadgeTg = view.findViewById(R.id.tv_badge_tg_status)
        tvProviderHint = view.findViewById(R.id.tv_provider_hint)
        spinnerProvider = view.findViewById(R.id.spinner_provider)
        etApiKey = view.findViewById(R.id.et_api_key)
        etModel = view.findViewById(R.id.et_model_name)
        etBaseUrl = view.findViewById(R.id.et_base_url)
        tvTestResult = view.findViewById(R.id.tv_llm_test_result)
        etTgToken = view.findViewById(R.id.et_tg_token)
        etTgOwner = view.findViewById(R.id.et_tg_owner)
        tvTgResult = view.findViewById(R.id.tv_tg_test_result)
        btnToggleTg = view.findViewById(R.id.btn_toggle_tg_bot)

        val providers = LlmProvider.entries
        val adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            providers.map { it.displayName }
        )
        spinnerProvider.adapter = adapter
        spinnerProvider.setSelection(providers.indexOf(store.llmProvider).coerceAtLeast(0))

        etApiKey.setText(store.apiKey)
        etModel.setText(store.modelName)
        etBaseUrl.setText(store.baseUrl)
        etTgToken.setText(store.telegramBotToken)
        etTgOwner.setText(store.telegramOwnerChatId)
        verifiedBotUsername = store.telegramBotUsername
        updateProviderHint(store.llmProvider)

        var firstLoad = true
        spinnerProvider.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                val chosen = providers[pos]
                updateProviderHint(chosen)
                if (firstLoad) {
                    firstLoad = false
                    return
                }
                etModel.setText(chosen.defaultModel)
                etBaseUrl.setText(chosen.defaultBaseUrl)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        // API key helpers: show/hide, paste, open provider console
        view.findViewById<TextView>(R.id.btn_toggle_api_vis).setOnClickListener {
            apiKeyVisible = !apiKeyVisible
            etApiKey.transformationMethod = if (apiKeyVisible) {
                HideReturnsTransformationMethod.getInstance()
            } else {
                PasswordTransformationMethod.getInstance()
            }
            etApiKey.setSelection(etApiKey.text.length)
        }
        view.findViewById<TextView>(R.id.btn_paste_api_key).setOnClickListener {
            pasteFromClipboardInto(etApiKey, "API kalit joylashtirildi")
        }
        view.findViewById<TextView>(R.id.btn_get_api_key).setOnClickListener {
            val selected = LlmProvider.entries[spinnerProvider.selectedItemPosition]
            val url = when (selected) {
                LlmProvider.GEMINI, LlmProvider.LOCAL_SMART -> "https://aistudio.google.com/apikey"
                LlmProvider.OPENAI -> "https://platform.openai.com/api-keys"
                LlmProvider.OPENROUTER -> "https://openrouter.ai/keys"
                LlmProvider.ANTHROPIC -> "https://console.anthropic.com/settings/keys"
                LlmProvider.CUSTOM -> "https://console.groq.com/keys"
            }
            openExternalUrl(url)
        }

        view.findViewById<MaterialButton>(R.id.btn_save_llm).setOnClickListener {
            saveLlmSettings()
            updateBadges()
            Toast.makeText(requireContext(), "AI sozlamalari saqlandi ✅", Toast.LENGTH_SHORT).show()
        }

        view.findViewById<MaterialButton>(R.id.btn_test_llm).setOnClickListener {
            saveLlmSettings()
            updateBadges()
            testLlmConnection()
        }

        // Telegram helpers: open @BotFather, open user's bot, show/hide, paste, verify, auto-detect Chat ID
        view.findViewById<MaterialButton>(R.id.btn_open_botfather).setOnClickListener {
            openExternalUrl("https://t.me/BotFather")
        }
        view.findViewById<MaterialButton>(R.id.btn_open_my_bot).setOnClickListener {
            val username = verifiedBotUsername.ifBlank { store.telegramBotUsername }.trimStart('@')
            if (username.isNotBlank()) {
                openExternalUrl("https://t.me/$username")
            } else {
                Toast.makeText(requireContext(), "Avval tokenni kiriting va \"Botni tekshirish\" ni bosing", Toast.LENGTH_LONG).show()
            }
        }
        view.findViewById<TextView>(R.id.btn_toggle_tg_vis).setOnClickListener {
            tgTokenVisible = !tgTokenVisible
            etTgToken.transformationMethod = if (tgTokenVisible) {
                HideReturnsTransformationMethod.getInstance()
            } else {
                PasswordTransformationMethod.getInstance()
            }
            etTgToken.setSelection(etTgToken.text.length)
        }
        view.findViewById<TextView>(R.id.btn_paste_tg_token).setOnClickListener {
            pasteFromClipboardInto(etTgToken, "Telegram token joylashtirildi")
        }
        view.findViewById<MaterialButton>(R.id.btn_verify_tg_bot).setOnClickListener {
            verifyTelegramBot()
        }
        view.findViewById<MaterialButton>(R.id.btn_detect_chat_id).setOnClickListener {
            detectOwnerChatId()
        }

        btnToggleTg.setOnClickListener { toggleTelegramBot() }

        val swConfirm = view.findViewById<SwitchMaterial>(R.id.sw_confirm_send)
        val swOtp = view.findViewById<SwitchMaterial>(R.id.sw_block_otp)
        val tvMaxSteps = view.findViewById<TextView>(R.id.tv_max_steps)
        val seekSteps = view.findViewById<SeekBar>(R.id.seek_max_steps)

        swConfirm.isChecked = store.confirmBeforeSend
        swOtp.isChecked = store.blockOtpAndSecrets
        swConfirm.setOnCheckedChangeListener { _, checked -> store.confirmBeforeSend = checked }
        swOtp.setOnCheckedChangeListener { _, checked -> store.blockOtpAndSecrets = checked }

        seekSteps.progress = (store.maxAgentSteps - 3).coerceIn(0, 12)
        tvMaxSteps.text = "Maksimal agent bosqichlari: ${store.maxAgentSteps}"
        seekSteps.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                val steps = progress + 3
                store.maxAgentSteps = steps
                tvMaxSteps.text = "Maksimal agent bosqichlari: $steps"
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        updateBadges()
        updateTgButton()
    }

    override fun onResume() {
        super.onResume()
        updateBadges()
        updateTgButton()
    }

    private fun updateBadges() {
        val store = TeleAgentApp.instance.store
        if (store.llmProvider != LlmProvider.LOCAL_SMART && store.apiKey.isNotBlank()) {
            tvBadgeAi.text = "AI: ${store.llmProvider.name} ●"
            tvBadgeAi.setTextColor(Color.parseColor("#10B981"))
        } else {
            tvBadgeAi.text = "AI: Mahalliy"
            tvBadgeAi.setTextColor(Color.parseColor("#F59E0B"))
        }

        if (store.isTelegramBotRunning) {
            val uname = store.telegramBotUsername.ifBlank { "Bot" }
            tvBadgeTg.text = "TG: $uname ●"
            tvBadgeTg.setTextColor(Color.parseColor("#10B981"))
        } else if (store.telegramBotToken.isNotBlank()) {
            tvBadgeTg.text = "TG: Tayyor"
            tvBadgeTg.setTextColor(Color.parseColor("#2AABEE"))
        } else {
            tvBadgeTg.text = "TG: Ulanmagan"
            tvBadgeTg.setTextColor(Color.parseColor("#94A3B8"))
        }
    }

    private fun updateProviderHint(provider: LlmProvider) {
        tvProviderHint.text = when (provider) {
            LlmProvider.LOCAL_SMART -> "Bepul offline rejim. To'liq AI suhbat uchun Gemini yoki OpenAI ni tanlab API kalit kiriting."
            LlmProvider.GEMINI -> "Tavsiya: Google AI Studio'dan bepul Gemini API kalit oling (aistudio.google.com/apikey)."
            LlmProvider.OPENAI -> "OpenAI API kalit (platform.openai.com/api-keys). Model: gpt-4o-mini yoki gpt-4o."
            LlmProvider.OPENROUTER -> "OpenRouter orqali 100+ modelni bitta kalit bilan ishlating (openrouter.ai/keys)."
            LlmProvider.ANTHROPIC -> "Anthropic Claude API kalit (console.anthropic.com)."
            LlmProvider.CUSTOM -> "Groq, DeepSeek, Ollama yoki istalgan OpenAI-mos server URL va kalitini kiriting."
        }
    }

    private fun pasteFromClipboardInto(target: EditText, toastMsg: String) {
        val cm = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val txt = cm.primaryClip?.getItemAt(0)?.text?.toString()?.trim()
        if (!txt.isNullOrBlank()) {
            target.setText(txt)
            target.setSelection(txt.length)
            Toast.makeText(requireContext(), toastMsg, Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(requireContext(), "Bufer bo'sh — avval kalitni nusxalang", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openExternalUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            Toast.makeText(requireContext(), "Havolani ochib bo'lmadi: $url", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveLlmSettings() {
        val store = TeleAgentApp.instance.store
        store.llmProvider = LlmProvider.entries[spinnerProvider.selectedItemPosition]
        store.apiKey = etApiKey.text.toString().trim()
        store.modelName = etModel.text.toString().trim()
        store.baseUrl = etBaseUrl.text.toString().trim()
    }

    private fun testLlmConnection() {
        val store = TeleAgentApp.instance.store
        tvTestResult.visibility = View.VISIBLE
        if (store.llmProvider == LlmProvider.LOCAL_SMART) {
            tvTestResult.text = "✅ Mahalliy Smart Engine tayyor! To'liq AI suhbat uchun Gemini yoki OpenAI tanlab API kalit kiriting."
            tvTestResult.setTextColor(Color.parseColor("#10B981"))
            return
        }
        if (store.apiKey.isBlank()) {
            tvTestResult.text = "⚠️ Avval API kalitini kiriting (yuqoridagi \"🔑 Kalit olish\" tugmasidan bepul olishingiz mumkin)."
            tvTestResult.setTextColor(Color.parseColor("#F59E0B"))
            return
        }
        tvTestResult.text = "⏳ ${store.llmProvider.displayName} bilan ulanish tekshirilmoqda..."
        tvTestResult.setTextColor(Color.parseColor("#94A3B8"))

        viewLifecycleOwner.lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) {
                LlmClient(store).complete("O'zbek tilida juda qisqa (1 gap) javob ber.", "Salom, sen ishlayapsanmi?")
            }
            if (res.ok) {
                tvTestResult.text = "✅ Muvaffaqiyatli ulandi!\nAI javobi: ${res.text.take(120)}"
                tvTestResult.setTextColor(Color.parseColor("#10B981"))
            } else {
                tvTestResult.text = "❌ Ulanish xatoligi: ${res.error}"
                tvTestResult.setTextColor(Color.parseColor("#EF4444"))
            }
        }
    }

    private fun verifyTelegramBot() {
        val token = etTgToken.text.toString().trim()
        tvTgResult.visibility = View.VISIBLE
        if (token.isBlank() || !token.contains(":")) {
            tvTgResult.text = "⚠️ @BotFather dan olingan to'g'ri token kiriting (masalan: 123456:AAH...)."
            tvTgResult.setTextColor(Color.parseColor("#F59E0B"))
            return
        }
        tvTgResult.text = "⏳ Telegram bot tekshirilmoqda..."
        tvTgResult.setTextColor(Color.parseColor("#94A3B8"))

        viewLifecycleOwner.lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) { fetchGetMe(token) }
            if (res.first) {
                val username = res.second
                verifiedBotUsername = username
                val store = TeleAgentApp.instance.store
                store.telegramBotToken = token
                store.telegramBotUsername = username
                updateBadges()
                tvTgResult.text = "✅ Bot topildi: $username\nEndi \"🤖 Botimni ochish\" tugmasi bilan /start bosing, so'ng \"Chat ID topish\" ni bosing!"
                tvTgResult.setTextColor(Color.parseColor("#10B981"))
            } else {
                tvTgResult.text = "❌ Token noto'g'ri yoki internet yo'q: ${res.second}"
                tvTgResult.setTextColor(Color.parseColor("#EF4444"))
            }
        }
    }

    private fun detectOwnerChatId() {
        val token = etTgToken.text.toString().trim()
        tvTgResult.visibility = View.VISIBLE
        if (token.isBlank() || !token.contains(":")) {
            tvTgResult.text = "⚠️ Avval Telegram Bot Tokenni kiriting."
            tvTgResult.setTextColor(Color.parseColor("#F59E0B"))
            return
        }
        tvTgResult.text = "⏳ Oxirgi /start xabar qidirilmoqda..."
        tvTgResult.setTextColor(Color.parseColor("#94A3B8"))

        viewLifecycleOwner.lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) { fetchLatestChatId(token) }
            if (res.first) {
                etTgOwner.setText(res.second)
                TeleAgentApp.instance.store.telegramOwnerChatId = res.second
                tvTgResult.text = "✅ Chat ID topildi va saqlandi: ${res.second}\nEndi pastdagi \"Telegram Botni Ishga Tushirish\" tugmasini bosing!"
                tvTgResult.setTextColor(Color.parseColor("#10B981"))
            } else {
                tvTgResult.text = "⚠️ ${res.second}\nTelegramda botingizga /start yuboring va qayta bosing."
                tvTgResult.setTextColor(Color.parseColor("#F59E0B"))
            }
        }
    }

    private fun fetchGetMe(token: String): Pair<Boolean, String> = try {
        val url = URL("https://api.telegram.org/bot$token/getMe")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 10000
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = BufferedReader(InputStreamReader(stream)).use { it.readText() }
        conn.disconnect()
        val json = JSONObject(body)
        if (json.optBoolean("ok")) {
            val uname = json.optJSONObject("result")?.optString("username").orEmpty()
            true to "@$uname"
        } else {
            false to json.optString("description", "HTTP $code")
        }
    } catch (e: Exception) {
        false to (e.message ?: "Tarmoq xatoligi")
    }

    private fun fetchLatestChatId(token: String): Pair<Boolean, String> = try {
        val url = URL("https://api.telegram.org/bot$token/getUpdates?limit=10")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 10000
        }
        val body = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
        conn.disconnect()
        val json = JSONObject(body)
        val arr = json.optJSONArray("result")
        if (arr != null && arr.length() > 0) {
            var foundId = ""
            for (i in arr.length() - 1 downTo 0) {
                val msg = arr.getJSONObject(i).optJSONObject("message") ?: continue
                val id = msg.optJSONObject("chat")?.optLong("id")
                if (id != null && id != 0L) {
                    foundId = id.toString()
                    break
                }
            }
            if (foundId.isNotBlank()) true to foundId else false to "Yangi xabar topilmadi."
        } else {
            false to "Hali botga xabar yuborilmagan."
        }
    } catch (e: Exception) {
        false to (e.message ?: "Tarmoq xatoligi")
    }

    private fun toggleTelegramBot() {
        val store = TeleAgentApp.instance.store
        val ctx = requireContext()
        if (store.isTelegramBotRunning) {
            val stopIntent = Intent(ctx, TelegramBotService::class.java).apply {
                action = TelegramBotService.ACTION_STOP
            }
            ctx.startService(stopIntent)
            store.isTelegramBotRunning = false
            updateTgButton()
            updateBadges()
            Toast.makeText(ctx, "Telegram Bot to'xtatildi", Toast.LENGTH_SHORT).show()
            return
        }

        saveLlmSettings()
        val token = etTgToken.text.toString().trim()
        if (token.isBlank() || !token.contains(":")) {
            Toast.makeText(ctx, "@BotFather dan olingan to'g'ri token kiriting", Toast.LENGTH_LONG).show()
            return
        }
        store.telegramBotToken = token
        store.telegramOwnerChatId = etTgOwner.text.toString().trim()

        val startIntent = Intent(ctx, TelegramBotService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ctx.startForegroundService(startIntent)
        } else {
            ctx.startService(startIntent)
        }
        store.isTelegramBotRunning = true
        updateTgButton()
        updateBadges()
        Toast.makeText(ctx, "Telegram Bot Bridge ishga tushdi ✅", Toast.LENGTH_SHORT).show()
    }

    private fun updateTgButton() {
        val running = TeleAgentApp.instance.store.isTelegramBotRunning
        btnToggleTg.text = if (running) "Telegram Botni To'xtatish ●" else "Telegram Botni Ishga Tushirish"
        btnToggleTg.setBackgroundColor(Color.parseColor(if (running) "#EF4444" else "#7C5CFF"))
    }
}
