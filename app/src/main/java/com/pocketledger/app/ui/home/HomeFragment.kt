package com.pocketledger.app.ui.home

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.pocketledger.app.adapters.QuickAddAdapter
import com.pocketledger.app.adapters.QuickTemplate
import com.pocketledger.app.adapters.TransactionAdapter
import com.pocketledger.app.data.TYPE_EXPENSE
import com.pocketledger.app.data.TYPE_INCOME
import com.pocketledger.app.databinding.FragmentHomeBinding
import com.pocketledger.app.ui.compose.BudgetCardModel
import com.pocketledger.app.ui.theme.PocketLedgerTheme
import com.pocketledger.app.ui.transaction.AddEditTransactionActivity
import com.pocketledger.app.ui.transaction.AllTransactionsActivity
import com.pocketledger.app.util.FormatUtils
import com.pocketledger.app.util.Prefs
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private val viewModel: HomeViewModel by viewModels()

    /** Bento grid contents; Compose observes this as snapshot state. */
    private var bentoBudgets by mutableStateOf<List<BudgetCardModel>>(emptyList())

    /** Income booked for the current month; the sheet's cap ceiling. */
    private var bentoIncome by mutableStateOf(0.0)

    /** Sum of the month's caps, so the sheet can enforce the total as well. */
    private var bentoTotalCaps by mutableStateOf(0.0)

    private val transactionAdapter = TransactionAdapter(
        onClick = { t -> openEdit(t.id) },
        onLongClick = { t -> openEdit(t.id) }
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.transactionList.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = transactionAdapter
            isNestedScrollingEnabled = false
        }

        binding.budgetBento.setContent {
            PocketLedgerTheme {
                HomeBudgetsSection(
                    cards = bentoBudgets,
                    monthlyIncome = bentoIncome,
                    totalCaps = bentoTotalCaps,
                    onSaveCap = { categoryId, monthKey, limit ->
                        viewModel.saveBudget(categoryId, monthKey, limit)
                    }
                )
            }
        }

        setupQuickAdd()
        renderGreeting()

        binding.seeAllBudgets.setOnClickListener {
            requireActivity()
                .findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(
                    com.pocketledger.app.R.id.bottomNav
                )?.selectedItemId = com.pocketledger.app.R.id.nav_budgets
        }

        binding.seeAllTransactions.setOnClickListener {
            startActivity(Intent(requireContext(), AllTransactionsActivity::class.java))
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.state.collectLatest { state ->
                binding.balanceText.text = FormatUtils.peso(state.balance)
                binding.netCashFlowText.text =
                    "Net cash flow: " + FormatUtils.peso(state.netCashFlow)
                binding.incomeText.text = FormatUtils.peso(state.monthIncome)
                binding.expenseText.text = FormatUtils.peso(state.monthExpense)

                bentoIncome = state.monthIncome
                bentoTotalCaps = state.totalCaps
                bentoBudgets = state.budgets.take(5).mapNotNull { bp ->
                    val category = bp.category ?: return@mapNotNull null
                    BudgetCardModel(
                        categoryId = category.id,
                        name = category.name,
                        iconName = category.icon_name,
                        spent = bp.spent,
                        limit = bp.budget.monthly_limit,
                        monthKey = bp.budget.month_year
                    )
                }
                binding.noBudgets.visibility =
                    if (state.budgets.isEmpty()) View.VISIBLE else View.GONE

                transactionAdapter.submitList(state.recent.take(5))
                binding.noTransactions.visibility =
                    if (state.recent.isEmpty()) View.VISIBLE else View.GONE
                binding.seeAllTransactions.visibility =
                    if (state.recent.size > 5) View.VISIBLE else View.GONE
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // The display name can be changed from Settings.
        if (_binding != null) renderGreeting()
    }

    /** "Welcome!" + the name typed on first launch (falls back to the app name). */
    private fun renderGreeting() {
        val name = Prefs.userName(requireContext())
        binding.greetingLabel.text = if (name != null) "Welcome!" else "Welcome back"
        binding.userNameText.text = name ?: "PocketLedger"
    }

    private fun setupQuickAdd() {
        val templates = listOf(
            QuickTemplate("Daily Jeepney Fare", "₱15.00") {
                openQuick(TYPE_EXPENSE, "Transport", 15.0, "Daily Jeepney Fare")
            },
            QuickTemplate("Morning Coffee", "₱60.00") {
                openQuick(TYPE_EXPENSE, "Food", 60.0, "Morning Coffee")
            },
            QuickTemplate("Lunch", "₱120.00") {
                openQuick(TYPE_EXPENSE, "Food", 120.0, "Lunch")
            },
            QuickTemplate("Salary", "—") {
                openQuick(TYPE_INCOME, "Salary", null, null)
            }
        )
        val adapter = QuickAddAdapter()
        binding.quickAddList.apply {
            layoutManager =
                LinearLayoutManager(requireContext(), RecyclerView.HORIZONTAL, false)
            this.adapter = adapter
        }
        adapter.submitList(templates)
    }

    private fun openQuick(
        type: String,
        categoryName: String,
        amount: Double?,
        note: String?
    ) {
        viewLifecycleOwner.lifecycleScope.launch {
            // Resolve the category by name (defaults are seeded at first launch).
            val cats = com.pocketledger.app.data.AppDatabase
                .getInstance(requireContext())
                .categoryDao()
                .getAllOnce()
            val match = cats.find { it.name.equals(categoryName, ignoreCase = true) }
            val intent = Intent(requireContext(), AddEditTransactionActivity::class.java)
                .putExtra(AddEditTransactionActivity.EXTRA_TYPE, type)
            amount?.let { intent.putExtra(AddEditTransactionActivity.EXTRA_AMOUNT, it) }
            note?.let { intent.putExtra(AddEditTransactionActivity.EXTRA_NOTE, it) }
            if (match != null) {
                intent.putExtra(AddEditTransactionActivity.EXTRA_CATEGORY_ID, match.id)
            }
            startActivity(intent)
        }
    }

    private fun openEdit(id: Long) {
        startActivity(
            Intent(requireContext(), AddEditTransactionActivity::class.java)
                .putExtra(AddEditTransactionActivity.EXTRA_TRANSACTION_ID, id)
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
