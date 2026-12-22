package uz.teleagent.ai.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.launch
import uz.teleagent.ai.R
import uz.teleagent.ai.TeleAgentApp
import uz.teleagent.ai.data.ChatMessage
import uz.teleagent.ai.data.MessageRole
import uz.teleagent.ai.data.PendingConfirmation
import uz.teleagent.ai.engine.AgentEngine
import java.util.UUID

class AgentFragment : Fragment() {

    private lateinit var rvChat: RecyclerView
    private lateinit var etPrompt: EditText
    private lateinit var tvAgent: TextView
    private lateinit var tvSubtitle: TextView
    private lateinit var adapter: ChatAdapter
    private lateinit var engine: AgentEngine

    private val voiceLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim()
            if (!spoken.isNullOrBlank()) {
                sendPrompt(spoken, isVoice = true)
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_agent, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val app = TeleAgentApp.instance
        engine = AgentEngine(requireContext(), app.store)

        rvChat = view.findViewById(R.id.rv_chat)
        etPrompt = view.findViewById(R.id.et_prompt)
        tvAgent = view.findViewById(R.id.tv_active_agent)
        tvSubtitle = view.findViewById(R.id.tv_agent_subtitle)

        adapter = ChatAdapter(app.chatHistory.toMutableList()) { msg, confirmation, approved ->
            handleConfirmation(msg, confirmation, approved)
        }
        rvChat.layoutManager = LinearLayoutManager(requireContext()).apply { stackFromEnd = true }
        rvChat.adapter = adapter

        updateHeader()
        buildQuickChips(view.findViewById(R.id.ll_quick_chips))

        view.findViewById<ImageButton>(R.id.btn_send).setOnClickListener {
            val txt = etPrompt.text.toString().trim()
            if (txt.isNotEmpty()) {
                etPrompt.setText("")
                sendPrompt(txt, isVoice = false)
            }
        }

        etPrompt.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                val txt = etPrompt.text.toString().trim()
                if (txt.isNotEmpty()) {
                    etPrompt.setText("")
                    sendPrompt(txt, isVoice = false)
                }
                true
            } else {
                false
            }
        }

        view.findViewById<ImageButton>(R.id.btn_voice).setOnClickListener { startVoiceInput() }

        view.findViewById<ImageButton>(R.id.btn_clear_chat).setOnClickListener {
            app.chatHistory.clear()
            app.chatHistory.add(
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    role = MessageRole.AGENT,
                    agentName = app.store.getActiveAgent().name,
                    text = "Chat tozalandi. Yangi vazifa yuborishingiz mumkin!"
                )
            )
            syncChat()
        }

        val initialPrompt = arguments?.getString(ARG_PROMPT)
        if (!initialPrompt.isNullOrBlank()) {
            arguments?.remove(ARG_PROMPT)
            sendPrompt(initialPrompt, isVoice = false)
        }
    }

    override fun onResume() {
        super.onResume()
        updateHeader()
        syncChat()
    }

    private fun updateHeader() {
        val store = TeleAgentApp.instance.store
        val agent = store.getActiveAgent()
        tvAgent.text = agent.name
        tvSubtitle.text = "● Tayyor • ${store.llmProvider.displayName}"
    }

    private fun buildQuickChips(container: LinearLayout) {
        container.removeAllViews()
        val chips = listOf(
            "Tizim holati",
            "Ulangan ilovalar",
            "Telegramga yubor: Salom!",
            "Telegramni och",
            "Xotirani ko'r",
            "Hisobla: (125*8)+450"
        )
        for (label in chips) {
            val tv = TextView(requireContext()).apply {
                text = label
                setTextColor(Color.parseColor("#CBD5E1"))
                textSize = 12f
                setBackgroundResource(R.drawable.bg_chip_soft)
                setPadding(28, 14, 28, 14)
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = 12 }
                layoutParams = lp
                setOnClickListener { sendPrompt(label, isVoice = false) }
            }
            container.addView(tv)
        }
    }

    private fun startVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uz-UZ")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Vazifangizni ayting...")
        }
        try {
            voiceLauncher.launch(intent)
        } catch (_: Exception) {
            Toast.makeText(requireContext(), "Ushbu qurilmada ovozli kiritish topilmadi", Toast.LENGTH_SHORT).show()
        }
    }

    private fun sendPrompt(prompt: String, isVoice: Boolean) {
        val app = TeleAgentApp.instance
        app.chatHistory.add(
            ChatMessage(
                id = UUID.randomUUID().toString(),
                role = MessageRole.USER,
                text = prompt,
                isVoice = isVoice
            )
        )
        syncChat()

        val activeAgentName = app.store.getActiveAgent().name
        val stepMessageIds = HashMap<Int, String>()

        viewLifecycleOwner.lifecycleScope.launch {
            val response = engine.runTask(prompt) { step ->
                requireActivity().runOnUiThread {
                    val existingId = stepMessageIds[step.index]
                    val msg = ChatMessage(
                        id = existingId ?: UUID.randomUUID().toString(),
                        role = MessageRole.STEP_TRACE,
                        text = step.thought,
                        agentName = activeAgentName,
                        steps = listOf(step)
                    )
                    if (existingId != null) {
                        val idx = app.chatHistory.indexOfFirst { it.id == existingId }
                        if (idx >= 0) app.chatHistory[idx] = msg else app.chatHistory.add(msg)
                    } else {
                        stepMessageIds[step.index] = msg.id
                        app.chatHistory.add(msg)
                    }
                    syncChat()
                }
            }

            if (response.confirmationNeeded != null) {
                app.chatHistory.add(
                    ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = MessageRole.CONFIRMATION,
                        text = response.finalText,
                        agentName = activeAgentName,
                        confirmation = response.confirmationNeeded
                    )
                )
            } else {
                app.chatHistory.add(
                    ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = MessageRole.AGENT,
                        text = response.finalText,
                        agentName = activeAgentName
                    )
                )
            }
            syncChat()
        }
    }

    private fun handleConfirmation(
        msg: ChatMessage,
        confirmation: PendingConfirmation,
        approved: Boolean
    ) {
        val app = TeleAgentApp.instance
        val idx = app.chatHistory.indexOfFirst { it.id == msg.id }
        if (idx >= 0) {
            app.chatHistory[idx] = msg.copy(
                confirmation = confirmation.copy(resolved = true, approved = approved)
            )
            syncChat()
        }
        if (approved) {
            viewLifecycleOwner.lifecycleScope.launch {
                val out = engine.executeConfirmedAction(confirmation)
                app.chatHistory.add(
                    ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = MessageRole.AGENT,
                        agentName = app.store.getActiveAgent().name,
                        text = out.summary
                    )
                )
                syncChat()
            }
        }
    }

    private fun syncChat() {
        val list = TeleAgentApp.instance.chatHistory.toList()
        adapter.refresh(list)
        if (list.isNotEmpty()) {
            rvChat.scrollToPosition(list.lastIndex)
        }
    }

    companion object {
        private const val ARG_PROMPT = "arg_prompt"

        fun newInstance(initialPrompt: String? = null): AgentFragment = AgentFragment().apply {
            if (!initialPrompt.isNullOrBlank()) {
                arguments = Bundle().apply { putString(ARG_PROMPT, initialPrompt) }
            }
        }
    }
}
