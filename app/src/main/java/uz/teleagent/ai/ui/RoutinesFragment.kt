package uz.teleagent.ai.ui

import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial
import uz.teleagent.ai.MainActivity
import uz.teleagent.ai.R
import uz.teleagent.ai.TeleAgentApp
import uz.teleagent.ai.data.Routine
import java.util.UUID

class RoutinesFragment : Fragment() {

    private lateinit var llAgents: LinearLayout
    private lateinit var llRoutines: LinearLayout

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_routines, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        llAgents = view.findViewById(R.id.ll_agents_container)
        llRoutines = view.findViewById(R.id.ll_routines_container)

        view.findViewById<MaterialButton>(R.id.btn_add_routine).setOnClickListener {
            showAddRoutineDialog()
        }

        renderAll()
    }

    private fun renderAll() {
        renderAgents()
        renderRoutines()
    }

    private fun renderAgents() {
        val store = TeleAgentApp.instance.store
        val activeId = store.activeAgentId
        llAgents.removeAllViews()

        for (agent in store.getAgentProfiles()) {
            val isActive = agent.id == activeId
            val card = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(if (isActive) R.drawable.bg_elevated else R.drawable.bg_card)
                setPadding(36, 28, 36, 28)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 20 }
                setOnClickListener {
                    store.activeAgentId = agent.id
                    Toast.makeText(requireContext(), "${agent.name} faollashtirildi", Toast.LENGTH_SHORT).show()
                    renderAgents()
                }
            }

            val topRow = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val title = TextView(requireContext()).apply {
                text = agent.name
                setTextColor(Color.parseColor(agent.accentHex))
                textSize = 16f
                paint.isFakeBoldText = true
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val badge = TextView(requireContext()).apply {
                text = if (isActive) "FAOL ●" else "Tanlash"
                setTextColor(Color.parseColor(if (isActive) "#10B981" else "#64748B"))
                textSize = 12f
            }
            topRow.addView(title)
            topRow.addView(badge)

            val role = TextView(requireContext()).apply {
                text = agent.roleTitle
                setTextColor(Color.parseColor("#E2E8F0"))
                textSize = 13f
                setPadding(0, 6, 0, 4)
            }
            val desc = TextView(requireContext()).apply {
                text = agent.description
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 12f
            }

            card.addView(topRow)
            card.addView(role)
            card.addView(desc)
            llAgents.addView(card)
        }
    }

    private fun renderRoutines() {
        val store = TeleAgentApp.instance.store
        val routines = store.getRoutines()
        llRoutines.removeAllViews()

        for (r in routines) {
            val card = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card)
                setPadding(36, 28, 36, 28)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 20 }
            }

            val topRow = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val infoCol = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            infoCol.addView(TextView(requireContext()).apply {
                text = r.title
                setTextColor(Color.parseColor("#F1F5F9"))
                textSize = 15f
                paint.isFakeBoldText = true
            })
            infoCol.addView(TextView(requireContext()).apply {
                text = r.triggerLabel
                setTextColor(Color.parseColor("#7C5CFF"))
                textSize = 11.5f
            })

            val sw = SwitchMaterial(requireContext()).apply {
                isChecked = r.enabled
                setOnCheckedChangeListener { _, checked ->
                    val updated = store.getRoutines().map {
                        if (it.id == r.id) it.copy(enabled = checked) else it
                    }
                    store.saveRoutines(updated)
                }
            }
            topRow.addView(infoCol)
            topRow.addView(sw)

            val promptTv = TextView(requireContext()).apply {
                text = r.prompt
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 12.5f
                setPadding(0, 12, 0, 16)
            }

            val btnRun = MaterialButton(requireContext()).apply {
                text = "▶ Hozir ishga tushirish"
                textSize = 12f
                setBackgroundColor(Color.parseColor("#1D4E78"))
                setTextColor(Color.WHITE)
                setOnClickListener {
                    store.activeAgentId = r.agentId
                    (activity as? MainActivity)?.launchPromptInAgent(r.prompt)
                }
            }

            card.addView(topRow)
            card.addView(promptTv)
            card.addView(btnRun)
            llRoutines.addView(card)
        }
    }

    private fun showAddRoutineDialog() {
        val layout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 12)
        }
        val etTitle = EditText(requireContext()).apply { hint = "Reja nomi (masalan: Kechki hisobot)" }
        val etPrompt = EditText(requireContext()).apply { hint = "Agent bajaradigan vazifa matni" }
        layout.addView(etTitle)
        layout.addView(etPrompt)

        AlertDialog.Builder(requireContext())
            .setTitle("Yangi avtomatik reja")
            .setView(layout)
            .setPositiveButton("Qo'shish") { _, _ ->
                val title = etTitle.text.toString().trim()
                val prompt = etPrompt.text.toString().trim()
                if (title.isNotBlank() && prompt.isNotBlank()) {
                    val store = TeleAgentApp.instance.store
                    val list = store.getRoutines()
                    list.add(
                        0,
                        Routine(
                            id = UUID.randomUUID().toString(),
                            title = title,
                            triggerLabel = "Tezkor Reja",
                            prompt = prompt,
                            agentId = store.activeAgentId
                        )
                    )
                    store.saveRoutines(list)
                    renderRoutines()
                }
            }
            .setNegativeButton("Bekor qilish", null)
            .show()
    }
}
