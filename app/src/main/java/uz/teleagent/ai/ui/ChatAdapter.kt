package uz.teleagent.ai.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import uz.teleagent.ai.R
import uz.teleagent.ai.data.ChatMessage
import uz.teleagent.ai.data.MessageRole
import uz.teleagent.ai.data.PendingConfirmation
import uz.teleagent.ai.data.StepStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ChatAdapter(
    private val items: MutableList<ChatMessage>,
    private val onConfirmAction: (ChatMessage, PendingConfirmation, Boolean) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

    override fun getItemViewType(position: Int): Int = when (items[position].role) {
        MessageRole.USER -> TYPE_USER
        MessageRole.AGENT, MessageRole.SYSTEM -> TYPE_AGENT
        MessageRole.STEP_TRACE -> TYPE_STEP
        MessageRole.CONFIRMATION -> TYPE_CONFIRM
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_USER -> UserVH(inflater.inflate(R.layout.item_chat_user, parent, false))
            TYPE_STEP -> StepVH(inflater.inflate(R.layout.item_chat_step, parent, false))
            TYPE_CONFIRM -> ConfirmVH(inflater.inflate(R.layout.item_chat_confirm, parent, false))
            else -> AgentVH(inflater.inflate(R.layout.item_chat_agent, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val msg = items[position]
        when (holder) {
            is UserVH -> {
                holder.tvText.text = msg.text
                holder.tvTime.text = timeFmt.format(Date(msg.timestamp))
                holder.tvVoice.visibility = if (msg.isVoice) View.VISIBLE else View.GONE
            }
            is AgentVH -> {
                holder.tvAgent.text = msg.agentName
                holder.tvText.text = msg.text.replace("**", "")
                holder.tvTime.text = timeFmt.format(Date(msg.timestamp))
                holder.btnCopy.setOnClickListener {
                    val cm = it.context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("TeleAgent", msg.text))
                    Toast.makeText(it.context, "Nusxalandi", Toast.LENGTH_SHORT).show()
                }
            }
            is StepVH -> {
                val step = msg.steps.firstOrNull()
                if (step != null) {
                    val icon = when (step.status) {
                        StepStatus.RUNNING -> "⏳"
                        StepStatus.SUCCESS -> "✅"
                        StepStatus.ERROR -> "⚠️"
                        StepStatus.WAITING -> "🔒"
                    }
                    val color = when (step.status) {
                        StepStatus.SUCCESS -> "#10B981"
                        StepStatus.ERROR -> "#EF4444"
                        StepStatus.WAITING -> "#F59E0B"
                        StepStatus.RUNNING -> "#7C5CFF"
                    }
                    holder.tvHeader.text = "$icon Bosqich ${step.index} • ${step.toolName}"
                    holder.tvHeader.setTextColor(Color.parseColor(color))
                    holder.tvDetail.text = step.outputSummary.ifBlank { step.thought }
                } else {
                    holder.tvHeader.text = "⚡ Agent jarayoni"
                    holder.tvDetail.text = msg.text
                }
            }
            is ConfirmVH -> {
                val c = msg.confirmation ?: return
                holder.tvTitle.text = c.actionTitle
                holder.tvPreview.text = "${c.targetApp}\n\n${c.actionPreview}"
                if (c.resolved) {
                    holder.llButtons.visibility = View.GONE
                    holder.tvResult.visibility = View.VISIBLE
                    holder.tvResult.text = if (c.approved) "✅ Tasdiqlandi va bajarildi" else "❌ Bekor qilindi"
                    holder.tvResult.setTextColor(
                        Color.parseColor(if (c.approved) "#10B981" else "#EF4444")
                    )
                } else {
                    holder.llButtons.visibility = View.VISIBLE
                    holder.tvResult.visibility = View.GONE
                    holder.btnApprove.setOnClickListener { onConfirmAction(msg, c, true) }
                    holder.btnReject.setOnClickListener { onConfirmAction(msg, c, false) }
                }
            }
        }
    }

    override fun getItemCount(): Int = items.size

    fun refresh(newList: List<ChatMessage>) {
        items.clear()
        items.addAll(newList)
        notifyDataSetChanged()
    }

    private class UserVH(v: View) : RecyclerView.ViewHolder(v) {
        val tvVoice: TextView = v.findViewById(R.id.tv_voice_tag)
        val tvText: TextView = v.findViewById(R.id.tv_message_text)
        val tvTime: TextView = v.findViewById(R.id.tv_time)
    }

    private class AgentVH(v: View) : RecyclerView.ViewHolder(v) {
        val tvAgent: TextView = v.findViewById(R.id.tv_agent_name)
        val tvText: TextView = v.findViewById(R.id.tv_message_text)
        val tvTime: TextView = v.findViewById(R.id.tv_time)
        val btnCopy: ImageButton = v.findViewById(R.id.btn_copy)
    }

    private class StepVH(v: View) : RecyclerView.ViewHolder(v) {
        val tvHeader: TextView = v.findViewById(R.id.tv_step_header)
        val tvDetail: TextView = v.findViewById(R.id.tv_step_detail)
    }

    private class ConfirmVH(v: View) : RecyclerView.ViewHolder(v) {
        val tvTitle: TextView = v.findViewById(R.id.tv_confirm_title)
        val tvPreview: TextView = v.findViewById(R.id.tv_confirm_preview)
        val llButtons: LinearLayout = v.findViewById(R.id.ll_confirm_buttons)
        val btnReject: MaterialButton = v.findViewById(R.id.btn_reject)
        val btnApprove: MaterialButton = v.findViewById(R.id.btn_approve)
        val tvResult: TextView = v.findViewById(R.id.tv_confirm_result)
    }

    companion object {
        private const val TYPE_USER = 1
        private const val TYPE_AGENT = 2
        private const val TYPE_STEP = 3
        private const val TYPE_CONFIRM = 4
    }
}
