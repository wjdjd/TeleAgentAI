package uz.teleagent.ai.ui

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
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
import uz.teleagent.ai.R
import uz.teleagent.ai.TeleAgentApp
import uz.teleagent.ai.data.LlmProvider
import uz.teleagent.ai.engine.LlmClient
import uz.teleagent.ai.service.TelegramBotService

class SettingsFragment : Fragment() {

    private lateinit var spinnerProvider: Spinner
    private lateinit var etApiKey: EditText
    private lateinit var etModel: EditText
    private lateinit var etBaseUrl: EditText
    private lateinit var tvTestResult: TextView
    private lateinit var etTgToken: EditText
    private lateinit var etTgOwner: EditText
    private lateinit var btnToggleTg: MaterialButton

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_settings, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val store = TeleAgentApp.instance.store

        spinnerProvider = view.findViewById(R.id.spinner_provider)
        etApiKey = view.findViewById(R.id.et_api_key)
        etModel = view.findViewById(R.id.et_model_name)
        etBaseUrl = view.findViewById(R.id.et_base_url)
        tvTestResult = view.findViewById(R.id.tv_llm_test_result)
        etTgToken = view.findViewById(R.id.et_tg_token)
        etTgOwner = view.findViewById(R.id.et_tg_owner)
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

        var firstLoad = true
        spinnerProvider.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                if (firstLoad) {
                    firstLoad = false
                    return
                }
                val chosen = providers[pos]
                etModel.setText(chosen.defaultModel)
                etBaseUrl.setText(chosen.defaultBaseUrl)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        view.findViewById<MaterialButton>(R.id.btn_save_llm).setOnClickListener {
            saveLlmSettings()
            Toast.makeText(requireContext(), "Sozlamalar saqlandi ✅", Toast.LENGTH_SHORT).show()
        }

        view.findViewById<MaterialButton>(R.id.btn_test_llm).setOnClickListener {
            saveLlmSettings()
            testLlmConnection()
        }

        updateTgButton()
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
            tvTestResult.text = "✅ Mahalliy Smart Engine tayyor — API kalitsiz ishlaydi!"
            tvTestResult.setTextColor(Color.parseColor("#10B981"))
            return
        }
        tvTestResult.text = "⏳ Ulanish tekshirilmoqda..."
        tvTestResult.setTextColor(Color.parseColor("#94A3B8"))

        viewLifecycleOwner.lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) {
                LlmClient(store).complete("Javobni faqat 1 gap bilan ber.", "Salom, ishlayapsanmi?")
            }
            if (res.ok) {
                tvTestResult.text = "✅ Muvaffaqiyatli! Javob: ${res.text.take(80)}"
                tvTestResult.setTextColor(Color.parseColor("#10B981"))
            } else {
                tvTestResult.text = "❌ Xatolik: ${res.error}"
                tvTestResult.setTextColor(Color.parseColor("#EF4444"))
            }
        }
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
            Toast.makeText(ctx, "Telegram Bot to'xtatildi", Toast.LENGTH_SHORT).show()
            return
        }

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
        Toast.makeText(ctx, "Telegram Bot Bridge ishga tushdi ✅", Toast.LENGTH_SHORT).show()
    }

    private fun updateTgButton() {
        val running = TeleAgentApp.instance.store.isTelegramBotRunning
        btnToggleTg.text = if (running) "Telegram Botni To'xtatish ●" else "Telegram Botni Ishga Tushirish"
        btnToggleTg.setBackgroundColor(Color.parseColor(if (running) "#EF4444" else "#7C5CFF"))
    }
}
