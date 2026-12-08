package com.pocketledger.app.ui.budgets

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pocketledger.app.data.AppDatabase
import com.pocketledger.app.data.Budget
import com.pocketledger.app.data.Category
import com.pocketledger.app.data.TYPE_EXPENSE
import com.pocketledger.app.data.TYPE_INCOME
import com.pocketledger.app.util.BudgetRules
import com.pocketledger.app.util.DateUtils
import com.pocketledger.app.util.FormatUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BudgetRow(
    val category: Category,
    val budget: Budget?,
    val spent: Double
) {
    val limit: Double get() = budget?.monthly_limit ?: 0.0
    val percent: Int
        get() = if (limit <= 0) 0 else ((spent / limit) * 100).toInt()
}

data class BudgetsUiState(
    val monthKey: String = DateUtils.currentMonthKey(),
    val rows: List<BudgetRow> = emptyList(),
    /** Total income minus expenses across all transactions. */
    val availableBalance: Double = 0.0,
    /** Income booked for the selected month — the ceiling for its caps. */
    val monthIncome: Double = 0.0
)

@OptIn(ExperimentalCoroutinesApi::class)
class BudgetsViewModel(app: Application) : AndroidViewModel(app) {

    private val db = AppDatabase.getInstance(app)
    private val monthFlow = MutableStateFlow(DateUtils.currentMonthKey())

    val state: StateFlow<BudgetsUiState> = monthFlow.flatMapLatest { month ->
        val start = DateUtils.monthStartIso(month)
        val end = DateUtils.monthEndIso(month)
        combine(
            // Budgets only track spending, so income categories are excluded.
            db.categoryDao().getByType(TYPE_EXPENSE),
            db.budgetDao().getForMonth(month),
            db.transactionDao().getExpenseTotalsByCategory(start, end),
            db.transactionDao().getBalance(),
            db.transactionDao().getSumBetween(TYPE_INCOME, start, end)
        ) { categories, budgets, totals, balance, income ->
            val spend = totals.associateBy({ it.category_id }, { it.total })
            BudgetsUiState(
                monthKey = month,
                availableBalance = balance,
                monthIncome = income,
                rows = categories.map { cat ->
                    BudgetRow(
                        category = cat,
                        budget = budgets.find { it.category_id == cat.id },
                        spent = spend[cat.id] ?: 0.0
                    )
                }
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BudgetsUiState())

    fun setMonth(monthKey: String) {
        monthFlow.value = monthKey
    }

    fun saveBudget(categoryId: Long, monthKey: String, limit: Double, onDone: () -> Unit) {
        viewModelScope.launch {
            // The cap sheet blocks over-income caps already; this re-checks
            // against fresh values so nothing stale can slip through.
            val maxCap = BudgetRules.maxCapFor(db, categoryId, monthKey)
            if (limit > maxCap) {
                toast(
                    "That cap is beyond this month's income — " +
                        "the most you can set is ${FormatUtils.peso(maxCap)}."
                )
            } else if (limit <= 0) {
                db.budgetDao().delete(categoryId, monthKey)
            } else {
                db.budgetDao().upsert(
                    Budget(
                        category_id = categoryId,
                        monthly_limit = limit,
                        month_year = monthKey
                    )
                )
            }
            onDone()
        }
    }

    fun deleteBudget(categoryId: Long, monthKey: String, onDone: () -> Unit) {
        viewModelScope.launch {
            db.budgetDao().delete(categoryId, monthKey)
            onDone()
        }
    }

    private fun toast(message: String) {
        android.widget.Toast.makeText(
            getApplication<Application>(),
            message,
            android.widget.Toast.LENGTH_LONG
        ).show()
    }
}
