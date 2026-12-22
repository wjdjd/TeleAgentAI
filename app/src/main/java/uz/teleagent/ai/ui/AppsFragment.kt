package uz.teleagent.ai.ui

import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.switchmaterial.SwitchMaterial
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.teleagent.ai.R
import uz.teleagent.ai.TeleAgentApp
import uz.teleagent.ai.data.AppCategory
import uz.teleagent.ai.data.AppConnection
import uz.teleagent.ai.data.PermissionLevel
import uz.teleagent.ai.util.AppDiscoveryUtil

class AppsFragment : Fragment() {

    private lateinit var tvSummary: TextView
    private lateinit var tvAccessStatus: TextView
    private lateinit var tvNotifStatus: TextView
    private lateinit var etSearch: EditText
    private lateinit var chipGroup: ChipGroup
    private lateinit var rvApps: RecyclerView

    private var allApps: List<AppConnection> = emptyList()
    private var selectedCategory: AppCategory = AppCategory.ALL
    private var searchQuery: String = ""
    private lateinit var adapter: AppsAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_apps, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        tvSummary = view.findViewById(R.id.tv_apps_summary)
        tvAccessStatus = view.findViewById(R.id.tv_access_status)
        tvNotifStatus = view.findViewById(R.id.tv_notif_status)
        etSearch = view.findViewById(R.id.et_search_apps)
        chipGroup = view.findViewById(R.id.chip_group_categories)
        rvApps = view.findViewById(R.id.rv_apps)

        adapter = AppsAdapter(
            onToggle = { app, connected ->
                val store = TeleAgentApp.instance.store
                store.setAppConnection(app.packageName, connected, app.permissionLevel)
                allApps = allApps.map {
                    if (it.packageName == app.packageName) it.copy(isConnected = connected) else it
                }
                updateSummary()
            },
            onPickPermission = { app -> showPermissionDialog(app) }
        )

        rvApps.layoutManager = LinearLayoutManager(requireContext())
        rvApps.adapter = adapter

        view.findViewById<MaterialButton>(R.id.btn_enable_access).setOnClickListener {
            AppDiscoveryUtil.openAccessibilitySettings(requireContext())
        }
        view.findViewById<MaterialButton>(R.id.btn_enable_notif).setOnClickListener {
            AppDiscoveryUtil.openNotificationListenerSettings(requireContext())
        }

        setupCategoryChips()

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString()?.trim().orEmpty()
                applyFilter()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        loadApps()
    }

    override fun onResume() {
        super.onResume()
        updateServiceStatuses()
    }

    private fun updateServiceStatuses() {
        val accessOn = AppDiscoveryUtil.isAccessibilityEnabled(requireContext())
        tvAccessStatus.text = if (accessOn) "Ekran boshqaruvi: FAOL ●" else "Ekran boshqaruvi: O'chirilgan"
        tvAccessStatus.setTextColor(Color.parseColor(if (accessOn) "#10B981" else "#F1F5F9"))

        val notifOn = AppDiscoveryUtil.isNotificationListenerEnabled(requireContext())
        tvNotifStatus.text = if (notifOn) "Bildirishnomalar: FAOL ●" else "Bildirishnomalar: O'chirilgan"
        tvNotifStatus.setTextColor(Color.parseColor(if (notifOn) "#10B981" else "#F1F5F9"))
    }

    private fun setupCategoryChips() {
        chipGroup.removeAllViews()
        for (cat in AppCategory.entries) {
            val chip = Chip(requireContext()).apply {
                text = cat.labelUz
                isCheckable = true
                isChecked = (cat == AppCategory.ALL)
                setOnCheckedChangeListener { _, checked ->
                    if (checked) {
                        selectedCategory = cat
                        applyFilter()
                    }
                }
            }
            chipGroup.addView(chip)
        }
    }

    private fun loadApps() {
        val ctx = requireContext()
        val store = TeleAgentApp.instance.store
        viewLifecycleOwner.lifecycleScope.launch {
            val discovered = withContext(Dispatchers.IO) {
                AppDiscoveryUtil.loadInstalledApps(ctx, store)
            }
            allApps = discovered
            updateSummary()
            applyFilter()
        }
    }

    private fun updateSummary() {
        val connected = allApps.count { it.isConnected }
        tvSummary.text = "Jami ${allApps.size} ta ilova topildi • $connected tasi ulangan"
    }

    private fun applyFilter() {
        val q = searchQuery.lowercase()
        val filtered = allApps.filter { app ->
            val catMatch = when (selectedCategory) {
                AppCategory.ALL -> true
                AppCategory.CONNECTED -> app.isConnected
                else -> app.category == selectedCategory
            }
            val searchMatch = q.isBlank() ||
                app.appName.lowercase().contains(q) ||
                app.packageName.lowercase().contains(q)
            catMatch && searchMatch
        }
        adapter.submit(filtered)
    }

    private fun showPermissionDialog(app: AppConnection) {
        val levels = PermissionLevel.entries.toTypedArray()
        val labels = levels.map { it.labelUz }.toTypedArray()
        val currentIdx = levels.indexOf(app.permissionLevel).coerceAtLeast(0)

        AlertDialog.Builder(requireContext())
            .setTitle("${app.appName} — Ruxsat darajasi")
            .setSingleChoiceItems(labels, currentIdx) { dialog, which ->
                val chosen = levels[which]
                val connected = if (chosen == PermissionLevel.BLOCKED) false else app.isConnected
                TeleAgentApp.instance.store.setAppConnection(app.packageName, connected, chosen)
                allApps = allApps.map {
                    if (it.packageName == app.packageName) it.copy(
                        isConnected = connected,
                        permissionLevel = chosen
                    ) else it
                }
                updateSummary()
                applyFilter()
                dialog.dismiss()
            }
            .setNegativeButton("Bekor qilish", null)
            .show()
    }

    private class AppsAdapter(
        private val onToggle: (AppConnection, Boolean) -> Unit,
        private val onPickPermission: (AppConnection) -> Unit
    ) : RecyclerView.Adapter<AppsAdapter.VH>() {

        private val items = mutableListOf<AppConnection>()

        fun submit(list: List<AppConnection>) {
            items.clear()
            items.addAll(list)
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH = VH(
            LayoutInflater.from(parent.context).inflate(R.layout.item_app_connection, parent, false)
        )

        override fun onBindViewHolder(holder: VH, position: Int) {
            val app = items[position]
            holder.tvName.text = app.appName
            holder.tvPkg.text = app.packageName
            if (app.icon != null) {
                holder.ivIcon.setImageDrawable(app.icon)
            } else {
                holder.ivIcon.setImageResource(R.drawable.ic_apps)
            }
            holder.tvPerm.text = "${app.permissionLevel.labelUz} ▾"
            holder.tvPerm.setTextColor(Color.parseColor(app.permissionLevel.badgeColorHex))
            holder.tvPerm.setOnClickListener { onPickPermission(app) }

            holder.swConnect.setOnCheckedChangeListener(null)
            holder.swConnect.isChecked = app.isConnected
            holder.swConnect.setOnCheckedChangeListener { _, checked ->
                onToggle(app, checked)
            }
        }

        override fun getItemCount(): Int = items.size

        class VH(v: View) : RecyclerView.ViewHolder(v) {
            val ivIcon: ImageView = v.findViewById(R.id.iv_app_icon)
            val tvName: TextView = v.findViewById(R.id.tv_app_name)
            val tvPkg: TextView = v.findViewById(R.id.tv_app_pkg)
            val tvPerm: TextView = v.findViewById(R.id.tv_app_perm)
            val swConnect: SwitchMaterial = v.findViewById(R.id.sw_connect)
        }
    }
}
