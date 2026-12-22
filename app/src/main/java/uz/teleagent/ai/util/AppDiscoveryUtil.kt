package uz.teleagent.ai.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import uz.teleagent.ai.data.AgentStore
import uz.teleagent.ai.data.AppCategory
import uz.teleagent.ai.data.AppConnection

object AppDiscoveryUtil {

    fun loadInstalledApps(context: Context, store: AgentStore): List<AppConnection> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        val seen = HashSet<String>()
        val result = mutableListOf<AppConnection>()

        for (ri in resolveInfos) {
            val pkg = ri.activityInfo.packageName
            if (pkg == context.packageName || !seen.add(pkg)) continue
            val label = ri.loadLabel(pm).toString().trim().ifEmpty { pkg }
            val icon = try {
                ri.loadIcon(pm)
            } catch (_: Exception) {
                null
            }
            result.add(
                AppConnection(
                    packageName = pkg,
                    appName = label,
                    category = categorize(pkg, label),
                    isConnected = store.isAppConnected(pkg),
                    permissionLevel = store.getAppPermission(pkg),
                    icon = icon
                )
            )
        }

        return result.sortedWith(compareByDescending<AppConnection> { it.isConnected }.thenBy { it.appName.lowercase() })
    }

    private fun categorize(pkg: String, name: String): AppCategory {
        val p = pkg.lowercase()
        val n = name.lowercase()
        return when {
            p.contains("telegram") || p.contains("whatsapp") || p.contains("viber") ||
                p.contains("signal") || p.contains("messaging") || p.contains("mms") ||
                p.contains("sms") || p.contains("gm") || p.contains("email") || p.contains("mail") ||
                n.contains("telegram") || n.contains("whatsapp") || n.contains("messages") || n.contains("gmail") -> AppCategory.MESSAGING

            p.contains("instagram") || p.contains("tiktok") || p.contains("facebook") ||
                p.contains("twitter") || p.contains("youtube") || p.contains("snapchat") ||
                p.contains("threads") || p.contains("linkedin") || p.contains("reddit") -> AppCategory.SOCIAL

            p.contains("settings") || p.contains("clock") || p.contains("calendar") ||
                p.contains("camera") || p.contains("gallery") || p.contains("dialer") ||
                p.contains("contacts") || p.contains("android.providers") -> AppCategory.SYSTEM

            else -> AppCategory.TOOLS
        }
    }

    fun isPlayProtectSafeMode(): Boolean = true
}
