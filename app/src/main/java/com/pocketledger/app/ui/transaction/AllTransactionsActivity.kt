package com.pocketledger.app.ui.transaction

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.util.Pair
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.datepicker.MaterialDatePicker
import com.pocketledger.app.adapters.TransactionAdapter
import com.pocketledger.app.data.AppDatabase
import com.pocketledger.app.data.TransactionWithCategory
import com.pocketledger.app.databinding.ActivityAllTransactionsBinding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class AllTransactionsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAllTransactionsBinding
    private lateinit var txAdapter: TransactionAdapter

    private var allTransactions: List<TransactionWithCategory> = emptyList()

    /** Active date filter as "yyyy-MM-dd" days, inclusive; null means no filter. */
    private var filterStart: String? = null
    private var filterEnd: String? = null

    private val dayFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val dayLabelFormat = SimpleDateFormat("MMM d", Locale.US)
    private val dayYearLabelFormat = SimpleDateFormat("MMM d, yyyy", Locale.US)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAllTransactionsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        filterStart = savedInstanceState?.getString(KEY_FILTER_START)
        filterEnd = savedInstanceState?.getString(KEY_FILTER_END)

        binding.backButton.setOnClickListener { finish() }

        txAdapter = TransactionAdapter(
            onClick = { t ->
                startActivity(
                    Intent(this, AddEditTransactionActivity::class.java)
                        .putExtra(AddEditTransactionActivity.EXTRA_TRANSACTION_ID, t.id)
                )
            },
            onLongClick = { t ->
                startActivity(
                    Intent(this, AddEditTransactionActivity::class.java)
                        .putExtra(AddEditTransactionActivity.EXTRA_TRANSACTION_ID, t.id)
                )
            }
        )
        binding.transactionList.apply {
            layoutManager = LinearLayoutManager(this@AllTransactionsActivity)
            adapter = txAdapter
        }

        binding.filterButton.setOnClickListener { showDateRangePicker() }
        binding.clearFilter.setOnClickListener {
            filterStart = null
            filterEnd = null
            updateFilterLabel()
            renderTransactions()
        }
        updateFilterLabel()

        lifecycleScope.launch {
            AppDatabase.getInstance(this@AllTransactionsActivity)
                .transactionDao()
                .getAllWithCategory()
                .collectLatest { list ->
                    allTransactions = list
                    renderTransactions()
                }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_FILTER_START, filterStart)
        outState.putString(KEY_FILTER_END, filterEnd)
    }

    /** Filters [allTransactions] by the active range and updates the list + empty state. */
    private fun renderTransactions() {
        val start = filterStart
        val end = filterEnd
        val filtered = if (start == null || end == null) {
            allTransactions
        } else {
            allTransactions.filter { t ->
                val day = t.date.take(DAY_LENGTH)
                day >= start && day <= end
            }
        }

        txAdapter.submitList(filtered)
        binding.emptyState.visibility =
            if (filtered.isEmpty()) View.VISIBLE else View.GONE
        binding.emptyState.text = if (allTransactions.isEmpty()) {
            "No transactions yet."
        } else {
            "No transactions in the selected date range."
        }
    }

    private fun updateFilterLabel() {
        val start = filterStart
        val end = filterEnd
        if (start == null || end == null) {
            binding.filterButton.text = "All dates"
            binding.clearFilter.visibility = View.GONE
        } else {
            binding.filterButton.text = rangeLabel(start, end)
            binding.clearFilter.visibility = View.VISIBLE
        }
    }

    private fun showDateRangePicker() {
        val builder = MaterialDatePicker.Builder.dateRangePicker()
            .setTitleText("Filter by date")

        val start = filterStart
        val end = filterEnd
        if (start != null && end != null) {
            builder.setSelection(Pair(utcMillis(start), utcMillis(end)))
        }

        val picker = builder.build()
        picker.addOnPositiveButtonClickListener { selection: Pair<Long, Long> ->
            filterStart = isoDay(selection.first)
            filterEnd = isoDay(selection.second)
            updateFilterLabel()
            renderTransactions()
            binding.transactionList.scrollToPosition(0)
        }
        picker.show(supportFragmentManager, "date-range-filter")
    }

    /** "Dec 1 – Dec 8, 2026", or both years when the range crosses one. */
    private fun rangeLabel(startIsoDay: String, endIsoDay: String): String {
        val startDate = dayFormat.parse(startIsoDay) ?: return startIsoDay
        val endDate = dayFormat.parse(endIsoDay) ?: return endIsoDay
        val sameYear = startIsoDay.take(4) == endIsoDay.take(4)
        return if (sameYear) {
            "${dayLabelFormat.format(startDate)} – ${dayYearLabelFormat.format(endDate)}"
        } else {
            "${dayYearLabelFormat.format(startDate)} – ${dayYearLabelFormat.format(endDate)}"
        }
    }

    /** MaterialDatePicker works in UTC; convert a "yyyy-MM-dd" day to its UTC midnight. */
    private fun utcMillis(isoDay: String): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.clear()
        val parts = isoDay.split("-")
        cal.set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt())
        return cal.timeInMillis
    }

    private fun isoDay(millis: Long): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.timeInMillis = millis
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    private companion object {
        const val KEY_FILTER_START = "filter_start"
        const val KEY_FILTER_END = "filter_end"
        const val DAY_LENGTH = 10
    }
}
