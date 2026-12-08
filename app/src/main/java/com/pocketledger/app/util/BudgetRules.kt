package com.pocketledger.app.util

import com.pocketledger.app.data.AppDatabase
import com.pocketledger.app.data.TYPE_INCOME
import kotlinx.coroutines.flow.first

/**
 * The rule that keeps monthly budgets funded by money the user actually earns:
 * the caps set for a month may never add up to more than that month's income.
 *
 * The ceiling is the month's income rather than the running balance, because
 * the balance shrinks every time an expense is logged — otherwise saving a
 * lunch would silently lower the cap the user is allowed to set next.
 *
 * The Compose cap sheet checks this while the user types; the ViewModels check
 * it again at save time with fresh database values, so no path can persist a
 * budget that cannot be funded.
 */
object BudgetRules {

    /**
     * Returned when the month has no income recorded: caps are then free of any
     * balance/income ceiling (the user may be budgeting before payday).
     */
    const val UNLIMITED_CAP = Double.MAX_VALUE

    /**
     * The most this category's cap may be without pushing the month's total caps
     * past the month's income.
     *
     * @param monthlyIncome total income booked for the month; `<= 0` means the
     *   month has no income yet, which leaves the cap unrestricted
     * @param totalCapsThisMonth every category cap stored for the month
     * @param currentLimit this category's cap as it stands right now, so it does
     *   not count against itself while being edited
     */
    fun maxCapFor(
        monthlyIncome: Double,
        totalCapsThisMonth: Double,
        currentLimit: Double
    ): Double {
        if (monthlyIncome <= 0.0) return UNLIMITED_CAP
        val otherCaps =
            totalCapsThisMonth.coerceAtLeast(0.0) - currentLimit.coerceAtLeast(0.0)
        return (monthlyIncome - otherCaps).coerceAtLeast(0.0)
    }

    /** The same limit, read fresh from the database (used as the save-time guard). */
    suspend fun maxCapFor(db: AppDatabase, categoryId: Long, monthKey: String): Double {
        val start = DateUtils.monthStartIso(monthKey)
        val end = DateUtils.monthEndIso(monthKey)
        val income = db.transactionDao().getSumBetweenOnce(TYPE_INCOME, start, end)
        val stored = db.budgetDao().getForMonthOnce(monthKey)
        val totalCaps = stored.sumOf { it.monthly_limit }
        val current = stored.find { it.category_id == categoryId }?.monthly_limit ?: 0.0
        return maxCapFor(income, totalCaps, current)
    }
}
