package com.pocketledger.app.util

import com.pocketledger.app.data.AppDatabase
import kotlinx.coroutines.flow.first

/**
 * The rule that keeps monthly budgets funded by money the user actually has:
 * the caps set for a month may never add up to more than the account balance.
 *
 * The Compose cap sheet checks this while the user types; the ViewModels check
 * it again at save time with fresh database values, so no path can persist a
 * budget that cannot be funded.
 */
object BudgetRules {

    /**
     * The most this category's cap may be without pushing the month's total caps
     * past the account balance.
     *
     * @param balance actual account balance (income minus expenses)
     * @param totalCapsThisMonth every category cap stored for the month
     * @param currentLimit this category's cap as it stands right now, so it does
     *   not count against itself while being edited
     */
    fun maxCapFor(balance: Double, totalCapsThisMonth: Double, currentLimit: Double): Double {
        val otherCaps =
            totalCapsThisMonth.coerceAtLeast(0.0) - currentLimit.coerceAtLeast(0.0)
        return (balance - otherCaps).coerceAtLeast(0.0)
    }

    /** The same limit, read fresh from the database (used as the save-time guard). */
    suspend fun maxCapFor(db: AppDatabase, categoryId: Long, monthKey: String): Double {
        val balance = db.transactionDao().getBalance().first()
        val stored = db.budgetDao().getForMonthOnce(monthKey)
        val totalCaps = stored.sumOf { it.monthly_limit }
        val current = stored.find { it.category_id == categoryId }?.monthly_limit ?: 0.0
        return maxCapFor(balance, totalCaps, current)
    }
}
