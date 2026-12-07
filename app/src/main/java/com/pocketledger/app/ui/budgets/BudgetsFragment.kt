package com.pocketledger.app.ui.budgets

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.pocketledger.app.adapters.BudgetDisplayItem
import com.pocketledger.app.adapters.BudgetProgressAdapter
import com.pocketledger.app.databinding.FragmentBudgetsBinding
import com.pocketledger.app.util.FormatUtils
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class BudgetsFragment : Fragment() {

    private var _binding: FragmentBudgetsBinding? = null
    private val binding get() = _binding!!
    private val viewModel: BudgetsViewModel by viewModels()

    private val adapter = BudgetProgressAdapter { item ->
        showBudgetDialog(item)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentBudgetsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.budgetList.layoutManager = LinearLayoutManager(requireContext())
        binding.budgetList.adapter = adapter

        binding.prevMonth.setOnClickListener { shiftMonth(-1) }
        binding.nextMonth.setOnClickListener { shiftMonth(+1) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.state.collectLatest { state ->
                binding.monthLabel.text =
                    com.pocketledger.app.util.DateUtils.formatMonthLabel(state.monthKey)
                binding.nextMonth.isEnabled = true // allow browsing future months too

                adapter.submitList(
                    state.rows.map { row ->
                        BudgetDisplayItem(
                            category = row.category,
                            budget = row.budget ?: com.pocketledger.app.data.Budget(
                                category_id = row.category.id,
                                monthly_limit = 0.0,
                                month_year = state.monthKey
                            ),
                            spent = row.spent
                        )
                    }
                )
            }
        }
    }

    private fun shiftMonth(delta: Int) {
        val current = viewModel.state.value.monthKey
        val parts = current.split("-")
        val cal = java.util.Calendar.getInstance().apply {
            clear()
            set(parts[0].toInt(), parts[1].toInt() - 1, 1)
            add(java.util.Calendar.MONTH, delta)
        }
        val key = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US)
            .format(cal.time)
        viewModel.setMonth(key)
    }

    private fun showBudgetDialog(item: BudgetDisplayItem) {
        val ctx = requireContext()
        val dialogView = LayoutInflater.from(ctx)
            .inflate(android.R.layout.simple_list_item_1, null, false)

        val input = TextInputEditText(ctx).apply {
            hint = "Monthly limit"
            setText(
                if (item.budget.monthly_limit > 0)
                    item.budget.monthly_limit.toString() else ""
            )
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        }
        val container = TextInputLayout(ctx).apply {
            hint = "Monthly limit for ${item.category.name}"
            addView(input)
        }
        val pad = android.widget.FrameLayout(ctx).apply {
            val h = (24 * resources.displayMetrics.density).toInt()
            setPadding(h, 0, h, 0)
            addView(container)
        }

        MaterialAlertDialogBuilder(ctx)
            .setTitle("Budget — ${item.category.name}")
            .setMessage(
                "Spent so far: ${FormatUtils.peso(item.spent)}" +
                    (if (item.budget.monthly_limit > 0)
                        "\nCurrent cap: ${FormatUtils.peso(item.budget.monthly_limit)}"
                    else "\nNo cap set yet. Enter 0 to clear.")
            )
            .setView(pad)
            .setPositiveButton("Save") { _, _ ->
                val value = input.text?.toString()?.toDoubleOrNull() ?: 0.0
                viewModel.saveBudget(
                    categoryId = item.category.id,
                    monthKey = viewModel.state.value.monthKey,
                    limit = value
                ) {}
            }
            .setNeutralButton("Remove") { _, _ ->
                viewModel.deleteBudget(
                    item.category.id,
                    viewModel.state.value.monthKey
                ) {}
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
