package com.pocketledger.app.ui.analytics

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pocketledger.app.data.AppDatabase
import com.pocketledger.app.data.CategoryTotal
import com.pocketledger.app.data.DayTotal
import com.pocketledger.app.data.MonthTotal
import com.pocketledger.app.data.TYPE_INCOME
import com.pocketledger.app.util.DateUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class WeekTotal(
    /** Short label for the week start, e.g. "Nov 24". */
    val label: String,
    val total: Double
)

data class AnalyticsUiState(
    val monthKey: String = DateUtils.currentMonthKey(),
    val categoryTotals: List<CategoryTotal> = emptyList(),
    val transactionCounts: Map<Long, Int> = emptyMap(),
    val monthlyTotals: List<MonthTotal> = emptyList(),
    val weeklyTotals: List<WeekTotal> = emptyList(),
    val totalExpense: Double = 0.0,
    val totalIncome: Double = 0.0
) {
    val netCashFlow: Double get() = totalIncome - totalExpense
}

private data class MonthAnalytics(
    val monthKey: String,
    val categoryTotals: List<CategoryTotal>,
    val counts: Map<Long, Int>,
    val income: Double
)

@OptIn(ExperimentalCoroutinesApi::class)
class AnalyticsViewModel(app: Application) : AndroidViewModel(app) {

    private val db = AppDatabase.getInstance(app)
    private val monthFlow = MutableStateFlow(DateUtils.currentMonthKey())

    /** Six months of expense history, oldest first (for the bar chart). */
    private val historyStartIso =
        DateUtils.monthStartIso(DateUtils.lastNMonthKeys(6).first())

    /** The eight calendar weeks shown in the weekly bar chart (oldest first). */
    private val weekStarts: List<Long> = lastWeekStarts(WEEKS_SHOWN)
    private val weeklyStartIso = DateUtils.toIso(Date(weekStarts.first()))

    /** Month-independent history used by the Cash Flow bars. */
    private val history = combine(
        db.transactionDao().getMonthlyExpenseTotals(historyStartIso),
        db.transactionDao().getDailyExpenseTotals(weeklyStartIso)
    ) { byMonth, byDay -> byMonth to bucketByWeek(byDay) }

    private val monthData = monthFlow.flatMapLatest { month ->
        val start = DateUtils.monthStartIso(month)
        val end = DateUtils.monthEndIso(month)
        combine(
            db.transactionDao().getExpenseTotalsByCategory(start, end),
            db.transactionDao().getExpenseCountsByCategory(start, end),
            db.transactionDao().getSumBetween(TYPE_INCOME, start, end)
        ) { byCategory, counts, income ->
            MonthAnalytics(
                monthKey = month,
                categoryTotals = byCategory,
                counts = counts.associate { it.category_id to it.count },
                income = income
            )
        }
    }

    val state: StateFlow<AnalyticsUiState> = combine(monthData, history) { month, past ->
        AnalyticsUiState(
            monthKey = month.monthKey,
            categoryTotals = month.categoryTotals,
            transactionCounts = month.counts,
            monthlyTotals = past.first,
            weeklyTotals = past.second,
            totalExpense = month.categoryTotals.sumOf { it.total },
            totalIncome = month.income
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AnalyticsUiState())

    fun setMonth(monthKey: String) {
        monthFlow.value = monthKey
    }

    /** Monday 00:00 of the week containing [millis]. */
    private fun startOfWeek(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val daysBack = if (dow == Calendar.SUNDAY) 6 else dow - Calendar.MONDAY
        cal.add(Calendar.DAY_OF_MONTH, -daysBack)
        return cal.timeInMillis
    }

    private fun lastWeekStarts(count: Int): List<Long> {
        val currentWeek = startOfWeek(System.currentTimeMillis())
        return (count - 1 downTo 0).map { weeksAgo ->
            Calendar.getInstance().apply {
                timeInMillis = currentWeek
                add(Calendar.DAY_OF_MONTH, -7 * weeksAgo)
            }.timeInMillis
        }
    }

    private fun bucketByWeek(days: List<DayTotal>): List<WeekTotal> {
        if (days.isEmpty()) return emptyList()
        val totals = HashMap<Long, Double>()
        days.forEach { day ->
            val date = DateUtils.parseIso("${day.day}T00:00:00") ?: return@forEach
            val week = startOfWeek(date.time)
            totals[week] = (totals[week] ?: 0.0) + day.total
        }
        val labelFormat = SimpleDateFormat("MMM d", Locale.getDefault())
        return weekStarts.map { start ->
            WeekTotal(
                label = labelFormat.format(Date(start)),
                total = totals[start] ?: 0.0
            )
        }
    }

    companion object {
        const val WEEKS_SHOWN = 8
    }
}
