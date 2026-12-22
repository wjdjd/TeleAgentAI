package uz.teleagent.ai.ui

import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.teleagent.ai.R
import uz.teleagent.ai.TeleAgentApp
import uz.teleagent.ai.data.ExecutionLog
import uz.teleagent.ai.data.MemoryItem
import uz.teleagent.ai.util.AppDiscoveryUtil
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MemoryFragment : Fragment() {

    private lateinit var tvApps: TextView
    private lateinit var tvTasks: TextView
    private lateinit var tvMemories: TextView
    private lateinit var rv: RecyclerView
    private var showLogs = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_memory, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        tvApps = view.findViewById(R.id.tv_stat_apps)
        tvTasks = view.findViewById(R.id.tv_stat_tasks)
        tvMemories = view.findViewById(R.id.tv_stat_memories)
        rv = view.findViewById(R.id.rv_memory_logs)
        rv.layoutManager = LinearLayoutManager(requireContext())

        view.findViewById<MaterialButton>(R.id.btn_tab_memories).setOnClickListener {
            showLogs = false
            render()
        }
        view.findViewById<MaterialButton>(R.id.btn_tab_logs).setOnClickListener {
            showLogs = true
            render()
        }
        view.findViewById<MaterialButton>(R.id.btn_add_memory).setOnClickListener {
            showAddMemoryDialog()
        }

        render()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        val store = TeleAgentApp.instance.store
        val memories = store.getMemories()
        tvTasks.text = store.getExecutedTaskCount().toString()
        tvMemories.text = memories.size.toString()

        viewLifecycleOwner.lifecycleScope.launch {
            val connectedCount = withContext(Dispatchers.IO) {
                AppDiscoveryUtil.loadInstalledApps(requireContext(), store).count { it.isConnected }
            }
            tvApps.text = connectedCount.toString()
        }

        if (showLogs) {
            rv.adapter = LogAdapter(store.getLogs())
        } else {
            rv.adapter = MemoryAdapter(memories) { id ->
                store.deleteMemory(id)
                render()
            }
        }
    }

    private fun showAddMemoryDialog() {
        val layout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 12)
        }
        val etTitle = EditText(requireContext()).apply { hint = "Sarlavha (masalan: Mening ismim)" }
        val etContent = EditText(requireContext()).apply { hint = "Agent eslab qolishi kerak bo'lgan ma'lumot" }
        layout.addView(etTitle)
        layout.addView(etContent)

        AlertDialog.Builder(requireContext())
            .setTitle("Yangi xotira qo'shish")
            .setView(layout)
            .setPositiveButton("Saqlash") { _, _ ->
                val t = etTitle.text.toString().trim()
                val c = etContent.text.toString().trim()
                if (t.isNotBlank() && c.isNotBlank()) {
                    TeleAgentApp.instance.store.addMemory(t, c, "Shaxsiy")
                    showLogs = false
                    render()
                }
            }
            .setNegativeButton("Bekor qilish", null)
            .show()
    }

    private class MemoryAdapter(
        private val items: List<MemoryItem>,
        private val onDelete: (String) -> Unit
    ) : RecyclerView.Adapter<MemoryAdapter.VH>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH = VH(
            LayoutInflater.from(parent.context).inflate(R.layout.item_memory, parent, false)
        )

        override fun onBindViewHolder(holder: VH, position: Int) {
            val m = items[position]
            holder.badge.text = m.category.uppercase()
            holder.title.text = m.title
            holder.content.text = m.content
            holder.btnDel.setOnClickListener { onDelete(m.id) }
        }

        override fun getItemCount(): Int = items.size

        class VH(v: View) : RecyclerView.ViewHolder(v) {
            val badge: TextView = v.findViewById(R.id.tv_mem_badge)
            val title: TextView = v.findViewById(R.id.tv_mem_title)
            val content: TextView = v.findViewById(R.id.tv_mem_content)
            val btnDel: ImageButton = v.findViewById(R.id.btn_delete_mem)
        }
    }

    private class LogAdapter(
        private val items: List<ExecutionLog>
    ) : RecyclerView.Adapter<LogAdapter.VH>() {
        private val fmt = SimpleDateFormat("dd.MM HH:mm:ss", Locale.getDefault())

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH = VH(
            LayoutInflater.from(parent.context).inflate(R.layout.item_memory, parent, false)
        )

        override fun onBindViewHolder(holder: VH, position: Int) {
            val l = items[position]
            holder.badge.text = if (l.success) "✅ ${l.targetApp}" else "⚠️ ${l.targetApp}"
            holder.badge.setTextColor(Color.parseColor(if (l.success) "#10B981" else "#EF4444"))
            holder.title.text = l.toolName
            holder.content.text = "${l.summary}\n${fmt.format(Date(l.timestamp))}"
            holder.btnDel.visibility = View.GONE
        }

        override fun getItemCount(): Int = items.size

        class VH(v: View) : RecyclerView.ViewHolder(v) {
            val badge: TextView = v.findViewById(R.id.tv_mem_badge)
            val title: TextView = v.findViewById(R.id.tv_mem_title)
            val content: TextView = v.findViewById(R.id.tv_mem_content)
            val btnDel: ImageButton = v.findViewById(R.id.btn_delete_mem)
        }
    }
}
