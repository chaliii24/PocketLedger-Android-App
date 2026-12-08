package com.pocketledger.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.animation.AnimationUtils
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.pocketledger.app.R
import com.pocketledger.app.databinding.ActivityMainBinding
import com.pocketledger.app.util.ThemeTransition
import com.pocketledger.app.ui.analytics.AnalyticsFragment
import com.pocketledger.app.ui.budgets.BudgetsFragment
import com.pocketledger.app.ui.home.HomeFragment
import com.pocketledger.app.ui.settings.SettingsFragment
import com.pocketledger.app.ui.transaction.AddEditTransactionActivity

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    /** Index of the tab currently on screen; used to pick the slide direction. */
    private var currentTabPosition: Int = 0

    private val notificationPermissionLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { /* no-op: budget alerts simply stay silent if denied */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Dissolve the snapshot left by a light/dark switch, if this recreation
        // was caused by one (no-op otherwise).
        ThemeTransition.attach(this)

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
            val newPosition = tabPositionOf(item.itemId)
            val (enter, exit) = tabAnimations(newPosition)
            supportFragmentManager.beginTransaction()
                .setCustomAnimations(enter, exit)
                .replace(R.id.fragmentContainer, fragment)
                .commit()
            currentTabPosition = newPosition
            updateFabVisibility(item.itemId)
            true
        }

        if (savedInstanceState == null) {
            binding.bottomNav.selectedItemId = R.id.nav_home
        } else {
            // The fragment itself was restored by the FragmentManager — only
            // re-sync the position (for direction) and the FAB (no animation).
            currentTabPosition = tabPositionOf(binding.bottomNav.selectedItemId)
            updateFabVisibility(binding.bottomNav.selectedItemId, animate = false)
        }

        binding.fabAdd.setOnClickListener {
            startActivity(Intent(this, AddEditTransactionActivity::class.java))
        }
    }

    /** Order of the tabs in the bottom navigation, left to right. */
    private fun tabPositionOf(itemId: Int): Int = when (itemId) {
        R.id.nav_home -> 0
        R.id.nav_budgets -> 1
        R.id.nav_analytics -> 2
        else -> 3
    }

    /**
     * Enter/exit animations for a switch to [newPosition]: sliding left when
     * moving right through the tabs and vice versa, so the change of tab is
     * easy to follow. Falls back to a plain fade when there is no direction
     * (the first screen shown after a cold start).
     */
    private fun tabAnimations(newPosition: Int): Pair<Int, Int> = when {
        newPosition > currentTabPosition ->
            R.anim.tab_enter_forward to R.anim.tab_exit_forward
        newPosition < currentTabPosition ->
            R.anim.tab_enter_back to R.anim.tab_exit_back
        else ->
            R.anim.tab_fade_in to R.anim.tab_fade_out
    }

    /**
     * The floating add button belongs to the Home dashboard only; the other tabs
     * open transactions through their own lists. It scales and fades so it feels
     * like part of the tab transition instead of a hard cut.
     */
    private fun updateFabVisibility(itemId: Int, animate: Boolean = true) {
        val fab = binding.fabAdd
        val visible = itemId == R.id.nav_home
        // Same Material curve the fragment transitions use.
        val interpolator = AnimationUtils.loadInterpolator(
            this,
            android.R.interpolator.fast_out_slow_in
        )

        fab.animate().cancel()

        if (!animate) {
            fab.visibility = if (visible) View.VISIBLE else View.GONE
            fab.alpha = 1f
            fab.scaleX = 1f
            fab.scaleY = 1f
            return
        }

        if (visible) {
            if (fab.visibility != View.VISIBLE) {
                fab.visibility = View.VISIBLE
                fab.alpha = 0f
                fab.scaleX = 0.75f
                fab.scaleY = 0.75f
            }
            fab.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(220L)
                .setInterpolator(interpolator)
                .start()
        } else if (fab.visibility == View.VISIBLE) {
            fab.animate()
                .alpha(0f)
                .scaleX(0.75f)
                .scaleY(0.75f)
                .setDuration(160L)
                .setInterpolator(interpolator)
                .withEndAction {
                    // Only hide once Home is no longer the selected tab, so a
                    // fast double-tap back to Home cannot leave it invisible.
                    if (binding.bottomNav.selectedItemId != R.id.nav_home) {
                        fab.visibility = View.GONE
                    }
                }
                .start()
        }
    }
}
