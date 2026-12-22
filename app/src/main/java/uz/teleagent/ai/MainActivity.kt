package uz.teleagent.ai

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.google.android.material.bottomnavigation.BottomNavigationView
import uz.teleagent.ai.ui.AgentFragment
import uz.teleagent.ai.ui.AppsFragment
import uz.teleagent.ai.ui.MemoryFragment
import uz.teleagent.ai.ui.RoutinesFragment
import uz.teleagent.ai.ui.SettingsFragment

class MainActivity : AppCompatActivity() {

    private lateinit var bottomNav: BottomNavigationView
    private var pendingPrompt: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        bottomNav = findViewById(R.id.bottom_nav)
        bottomNav.setOnItemSelectedListener { item ->
            val fragment: Fragment = when (item.itemId) {
                R.id.nav_agent -> AgentFragment.newInstance(pendingPrompt).also { pendingPrompt = null }
                R.id.nav_apps -> AppsFragment()
                R.id.nav_routines -> RoutinesFragment()
                R.id.nav_memory -> MemoryFragment()
                R.id.nav_settings -> SettingsFragment()
                else -> AgentFragment()
            }
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .commit()
            true
        }

        handleSharedIntent(intent)

        if (savedInstanceState == null) {
            bottomNav.selectedItemId = R.id.nav_agent
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleSharedIntent(intent)
        if (pendingPrompt != null) {
            bottomNav.selectedItemId = R.id.nav_agent
        }
    }

    private fun handleSharedIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
            if (!shared.isNullOrBlank()) {
                pendingPrompt = "Ushbu matnni tahlil qilib yordam ber: $shared"
            }
        }
    }

    fun launchPromptInAgent(prompt: String) {
        pendingPrompt = prompt
        bottomNav.selectedItemId = R.id.nav_agent
    }
}
