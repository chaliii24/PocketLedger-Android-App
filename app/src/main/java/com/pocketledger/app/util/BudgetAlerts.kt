package com.pocketledger.app.util

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.pocketledger.app.PocketLedgerApp
import com.pocketledger.app.R
import com.pocketledger.app.data.TYPE_EXPENSE
import java.text.NumberFormat
import java.util.Locale

/**
 * Posts local (on-device) warning notices when a category budget reaches
 * the yellow (>=75%) or red (>=100%) threshold.
 *
 * Alert levels are remembered per category so the same threshold only
 * notifies once; the level resets automatically when spending drops back
 * below 75% (e.g. a new month).
 */
object BudgetAlerts {

    private const val KEY_LEVEL_PREFIX = "budget_alert_level_"
    private const val LEVEL_NONE = 0
    private const val LEVEL_WARN = 1
    private const val LEVEL_OVER = 2

    private val money: NumberFormat =
        NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-PH")).apply {
            maximumFractionDigits = 2
            minimumFractionDigits = 2
        }

    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /**
     * Call after every budget recalculation. Posts a notification only when
     * the threshold is newly crossed.
     */
    fun checkThreshold(
        context: Context,
        categoryId: Long,
        categoryName: String,
        spent: Double,
        limit: Double
    ) {
        if (limit <= 0) return
        val percent = ((spent / limit) * 100).toInt()

        val prefs = context.getSharedPreferences("pocketledger_prefs", Context.MODE_PRIVATE)
        val key = KEY_LEVEL_PREFIX + categoryId
        val previous = prefs.getInt(key, LEVEL_NONE)

        if (percent < 75) {
            if (previous != LEVEL_NONE) prefs.edit().putInt(key, LEVEL_NONE).apply()
            return
        }

        val level = if (percent >= 100) LEVEL_OVER else LEVEL_WARN
        if (level <= previous) return
        prefs.edit().putInt(key, level).apply()

        // In-app toast so the user sees the warning even when notifications
        // are disabled or the app is in the foreground.
        val toastText = if (level == LEVEL_OVER) {
            if (spent > limit)
                "Over budget: $categoryName — ${money.format(spent)} of ${money.format(limit)}"
            else
                "Budget limit reached: $categoryName — ${money.format(spent)} of ${money.format(limit)}"
        } else
            "Budget warning: $categoryName — $percent% of ${money.format(limit)} used"
        Toast.makeText(context, toastText, Toast.LENGTH_LONG).show()

        if (!canNotify(context)) return

        val title = if (level == LEVEL_OVER) {
            if (spent > limit) "Over budget: $categoryName" else "Budget limit reached: $categoryName"
        } else
            "Budget warning: $categoryName"

        val text = if (level == LEVEL_OVER) {
            if (spent > limit)
                "You've spent ${money.format(spent)} of ${money.format(limit)} ($percent%)"
            else
                "You've reached your ${money.format(limit)} cap — ${money.format(spent)} spent"
        } else
            "$percent% of your ${money.format(limit)} cap is used — ${money.format(spent)} spent"

        val notification = NotificationCompat.Builder(
            context, PocketLedgerApp.CHANNEL_BUDGET
        )
            .setSmallIcon(R.drawable.ic_warning)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context)
                .notify(categoryId.toInt(), notification)
        } catch (e: SecurityException) {
            // permission revoked between check and post — ignore
        }
    }

    fun cancelAll(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm?.cancelAll()
    }
}
