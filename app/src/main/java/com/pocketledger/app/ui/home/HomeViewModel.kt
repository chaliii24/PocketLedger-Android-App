package com.pocketledger.app.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pocketledger.app.data.AppDatabase
import com.pocketledger.app.data.Budget
import com.pocketledger.app.data.Category
import com.pocketledger.app.data.TransactionWithCategory
import com.pocketledger.app.data.TYPE_EXPENSE
import com.pocketledger.app.data.TYPE_INCOME
import com.pocketledger.app.util.BudgetRules
import com.pocketledger.app.util.DateUtils
import com.pocketledger.app.util.FormatUtils
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BudgetProgress(
    val budget: Budget,
    val category: Category?,
    val spent: Double
) {
    val percent: Int
        get() = if (budget.monthly_limit <= 0) 0
        else ((spent / budget.monthly_limit) * 100).toInt()
}

data class HomeUiState(
    val balance: Double = 0.0,
    val monthIncome: Double = 0.0,
    val monthExpense: Double = 0.0,
    val budgets: List<BudgetProgress> = emptyList(),
    val recent: List<TransactionWithCategory> = emptyList()
) {
    val netCashFlow: Double get() = monthIncome - monthExpense

    /** Every cap stored for this month — budgets may not sum past [balance]. */
    val totalCaps: Double get() = budgets.sumOf { it.budget.monthly_limit }
}

class HomeViewModel(app: Application) : AndroidViewModel(app) {

    private val db = AppDatabase.getInstance(app)
    private val monthKey = DateUtils.currentMonthKey()
    private val startIso = DateUtils.monthStartIso(monthKey)
    private val endIso = DateUtils.monthEndIso(monthKey)

    val state: StateFlow<HomeUiState> = combine(
        db.transactionDao().getBalance(),
        db.transactionDao().getSumBetween(TYPE_INCOME, startIso, endIso),
        db.transactionDao().getSumBetween(TYPE_EXPENSE, startIso, endIso),
        combine(
            db.budgetDao().getForMonth(monthKey),
            db.categoryDao().getAll(),
            db.transactionDao().getExpenseTotalsByCategory(startIso, endIso)
        ) { budgets, categories, totals ->
            val spendByCategory = totals.associateBy({ it.category_id }, { it.total })
            budgets.map { b ->
                BudgetProgress(
                    budget = b,
                    category = categories.find { it.id == b.category_id },
                    spent = spendByCategory[b.category_id] ?: 0.0
                )
            }.filter { it.category?.type == TYPE_EXPENSE }
                .sortedByDescending { it.percent }
        },
        db.transactionDao().getAllWithCategory()
    ) { balance, income, expense, budgets, recent ->
        // Post yellow/red budget alerts (once per newly crossed threshold).
        val app = getApplication<Application>()
        budgets.forEach { bp ->
            val name = bp.category?.name ?: return@forEach
            com.pocketledger.app.util.BudgetAlerts.checkThreshold(
                context = app,
                categoryId = bp.budget.category_id,
                categoryName = name,
                spent = bp.spent,
                limit = bp.budget.monthly_limit
            )
        }
        HomeUiState(
            balance = balance,
            monthIncome = income,
            monthExpense = expense,
            budgets = budgets,
            recent = recent.take(15)
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    /** Persists a monthly cap edited from the Home bento sheet (0 clears it). */
    fun saveBudget(categoryId: Long, monthKey: String, limit: Double) {
        viewModelScope.launch {
            // The cap sheet blocks over-balance caps already; this re-checks
            // against fresh values so nothing stale can slip through.
            val maxCap = BudgetRules.maxCapFor(db, categoryId, monthKey)
            if (limit > maxCap) {
                android.widget.Toast.makeText(
                    getApplication<Application>(),
                    "That cap is beyond your available balance — " +
                        "the most you can set is ${FormatUtils.peso(maxCap)}.",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            } else if (limit <= 0.0) {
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
        }
    }
}
