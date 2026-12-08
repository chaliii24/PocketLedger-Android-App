package com.pocketledger.app.ui.budgets

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.pocketledger.app.ui.theme.PocketLedgerTheme
import com.pocketledger.app.util.DateUtils

class BudgetsFragment : Fragment() {

    private val viewModel: BudgetsViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = ComposeView(requireContext()).apply {
        setContent {
            PocketLedgerTheme {
                val state by viewModel.state.collectAsState()
                BudgetsScreen(
                    state = state,
                    onPreviousMonth = {
                        viewModel.setMonth(DateUtils.shiftMonth(state.monthKey, -1))
                    },
                    onNextMonth = {
                        viewModel.setMonth(DateUtils.shiftMonth(state.monthKey, 1))
                    },
                    onSaveCap = { categoryId, monthKey, limit ->
                        viewModel.saveBudget(categoryId, monthKey, limit) {}
                    }
                )
            }
        }
    }
}
