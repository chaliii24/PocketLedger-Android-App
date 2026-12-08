package com.pocketledger.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.pocketledger.app.R
import com.pocketledger.app.databinding.ActivityMainBinding
import com.pocketledger.app.ui.analytics.AnalyticsFragment
import com.pocketledger.app.ui.budgets.BudgetsFragment
import com.pocketledger.app.ui.home.HomeFragment
import com.pocketledger.app.ui.settings.SettingsFragment
import com.pocketledger.app.ui.transaction.AddEditTransactionActivity

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val notificationPermissionLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { /* no-op: budget alerts simply stay silent if denied */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Budget warning notifications need this on Android 13+.
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(
                android.Manifest.permission.POST_NOTIFICATIONS
            )
        }

        binding.bottomNav.setOnItemSelectedListener { item ->
            val fragment: Fragment = when (item.itemId) {
                R.id.nav_home -> HomeFragment()
                R.id.nav_budgets -> BudgetsFragment()
                R.id.nav_analytics -> AnalyticsFragment()
                else -> SettingsFragment()
            }
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragmentContainer, fragment)
                .commit()
            updateFabVisibility(item.itemId)
            true
        }

        if (savedInstanceState == null) {
            binding.bottomNav.selectedItemId = R.id.nav_home
        } else {
            updateFabVisibility(binding.bottomNav.selectedItemId)
        }

        binding.fabAdd.setOnClickListener {
            startActivity(Intent(this, AddEditTransactionActivity::class.java))
        }
    }

    /**
     * The floating add button belongs to the Home dashboard only; the other tabs
     * open transactions through their own lists.
     */
    private fun updateFabVisibility(itemId: Int) {
        val visible = itemId == R.id.nav_home
        binding.fabAdd.visibility = if (visible) View.VISIBLE else View.GONE
    }
}
