package com.pocketledger.app.ui.transaction

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.View
import android.widget.Button
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import com.google.android.material.snackbar.Snackbar
import com.pocketledger.app.R
import com.pocketledger.app.adapters.CategoryPickerAdapter
import com.pocketledger.app.data.Category
import com.pocketledger.app.data.TYPE_EXPENSE
import com.pocketledger.app.data.TYPE_INCOME
import com.pocketledger.app.data.Transaction
import com.pocketledger.app.databinding.ActivityAddEditTransactionBinding
import com.pocketledger.app.util.DateUtils
import com.pocketledger.app.util.FormatUtils
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Calendar

class AddEditTransactionActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAddEditTransactionBinding
    private val viewModel: AddEditTransactionViewModel by viewModels()

    private var amountRaw: String = ""       // digits/decimal as typed
    private var type: String = TYPE_EXPENSE
    private var selectedCategoryId: Long? = null
    private var selectedDate: Calendar = Calendar.getInstance()
    private var editingId: Long = 0L
    private var editingTx: Transaction? = null
    private var allCategories: List<Category> = emptyList()
    private var categoriesLoaded: Boolean = false

    private lateinit var categoryAdapter: CategoryPickerAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAddEditTransactionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        editingId = intent.getLongExtra(EXTRA_TRANSACTION_ID, 0L)
        type = intent.getStringExtra(EXTRA_TYPE) ?: TYPE_EXPENSE
        selectedCategoryId = intent.getLongExtra(EXTRA_CATEGORY_ID, 0L)
            .takeIf { it > 0 }
        intent.getDoubleExtra(EXTRA_AMOUNT, -1.0).takeIf { it > 0 }?.let {
            amountRaw = trimZeros(it.toString())
        }
        intent.getStringExtra(EXTRA_NOTE)?.let { note ->
            savedNote = note
            // Pre-fill the note (quick-add templates pass a memo).
            binding.noteInput.setText(note)
        }

        if (editingId > 0) {
            binding.titleText.text = "Edit Transaction"
            binding.deleteButton.visibility = View.VISIBLE
        }

        setupKeypad()
        setupTypeToggle()
        setupCategories()
        setupDate()
        setupButtons()

        if (editingId > 0) loadExisting()
        else updateAmountDisplay()

        observeCategories()
    }

    private var savedNote: String? = null

    private fun setupKeypad() {
        val digitButtons = mapOf(
            R.id.key1 to "1", R.id.key2 to "2", R.id.key3 to "3",
            R.id.key4 to "4", R.id.key5 to "5", R.id.key6 to "6",
            R.id.key7 to "7", R.id.key8 to "8", R.id.key9 to "9",
            R.id.key0 to "0"
        )
        digitButtons.forEach { (id, digit) ->
            findViewById<Button>(id).setOnClickListener { appendDigit(digit) }
        }
        binding.keyDot.setOnClickListener {
            if (!amountRaw.contains(".")) {
                amountRaw = if (amountRaw.isEmpty()) "0." else amountRaw + "."
                updateAmountDisplay()
            }
        }
        binding.keyBack.setOnClickListener {
            if (amountRaw.isNotEmpty()) {
                amountRaw = amountRaw.dropLast(1)
                updateAmountDisplay()
            }
        }
    }

    private fun appendDigit(digit: String) {
        // Limit to 2 decimal places and reasonable magnitude.
        val parts = amountRaw.split(".")
        if (parts.size == 2 && parts[1].length >= 2) return
        if (parts.size == 1 && parts[0].replace("0", "").isEmpty() && parts[0].isNotEmpty()) {
            // "0" → replace with typed digit instead of "05"
            amountRaw = ""
        }
        if (amountRaw.replace(".", "").length >= 9) return
        amountRaw += digit
        updateAmountDisplay()
    }

    private fun amountValue(): Double = amountRaw.toDoubleOrNull() ?: 0.0

    private fun updateAmountDisplay() {
        val display = if (amountRaw.isEmpty()) "0.00" else groupDigits(amountRaw)
        binding.amountText.text = "₱$display"
    }

    /** Groups the integer part while keeping the digits exactly as typed. */
    private fun groupDigits(raw: String): String {
        val dot = raw.indexOf('.')
        val intPart = if (dot >= 0) raw.substring(0, dot) else raw
        val decimals = if (dot >= 0) raw.substring(dot) else ""
        val grouped = intPart.reversed().chunked(3).joinToString(",").reversed()
        return grouped.ifEmpty { "0" } + decimals
    }

    private fun setupTypeToggle() {
        renderType()
        binding.expenseButton.setOnClickListener {
            type = TYPE_EXPENSE
            renderType()
        }
        binding.incomeButton.setOnClickListener {
            type = TYPE_INCOME
            renderType()
        }
    }

    private fun renderType() {
        val isExpense = type == TYPE_EXPENSE
        val selected = android.content.res.ColorStateList.valueOf(
            ContextCompat.getColor(this, R.color.ivy)
        )
        val unselected = android.content.res.ColorStateList.valueOf(
            android.graphics.Color.TRANSPARENT
        )
        binding.expenseButton.backgroundTintList = if (isExpense) selected else unselected
        binding.incomeButton.backgroundTintList = if (!isExpense) selected else unselected
        binding.expenseButton.setTextColor(
            ContextCompat.getColor(this, if (isExpense) R.color.white else R.color.gray)
        )
        binding.incomeButton.setTextColor(
            ContextCompat.getColor(this, if (!isExpense) R.color.white else R.color.gray)
        )
        binding.categorySectionLabel.text =
            if (isExpense) "SELECT EXPENSE CATEGORY" else "SELECT INCOME CATEGORY"
        applyCategoryFilter()
    }

    private fun setupCategories() {
        categoryAdapter = CategoryPickerAdapter(
            initialSelectedId = selectedCategoryId ?: -1L,
            onClick = { cat ->
                selectedCategoryId = cat.id
                categoryAdapter.select(cat.id)
                binding.categoryError.visibility = View.GONE
            }
        )
        binding.categoryGrid.layoutManager = GridLayoutManager(this, 4)
        binding.categoryGrid.adapter = categoryAdapter
    }

    private fun observeCategories() {
        lifecycleScope.launch {
            viewModel.categories.collectLatest { cats ->
                allCategories = cats
                // The StateFlow starts with an empty list; only treat the
                // categories as loaded once real data arrives, otherwise the
                // pre-filled selection (quick add / edit) would be discarded.
                if (cats.isNotEmpty()) categoriesLoaded = true
                applyCategoryFilter()
            }
        }
    }

    /**
     * Shows only the categories that belong to the current [type] tab and keeps the
     * selection valid. Until the categories have loaded, the pre-filled selection
     * (edit mode / intent extras) is left untouched.
     */
    private fun applyCategoryFilter() {
        if (!::categoryAdapter.isInitialized) return
        val filtered = allCategories.filter { it.type == type }
        if (categoriesLoaded && filtered.isNotEmpty() &&
            filtered.none { it.id == selectedCategoryId }
        ) {
            selectedCategoryId = filtered.first().id
        }
        categoryAdapter.select(selectedCategoryId ?: -1L)
        categoryAdapter.submitList(filtered)
    }

    private fun setupDate() {
        selectedDate = Calendar.getInstance().apply {
            intent.getLongExtra(EXTRA_DATE_MILLIS, -1L).takeIf { it > 0 }?.let {
                timeInMillis = it
            }
        }
        renderDate()
        binding.changeDateButton.setOnClickListener {
            DatePickerDialog(
                this,
                { _, y, m, d ->
                    selectedDate.set(Calendar.YEAR, y)
                    selectedDate.set(Calendar.MONTH, m)
                    selectedDate.set(Calendar.DAY_OF_MONTH, d)
                    TimePickerDialog(
                        this,
                        { _, h, min ->
                            selectedDate.set(Calendar.HOUR_OF_DAY, h)
                            selectedDate.set(Calendar.MINUTE, min)
                            renderDate()
                        },
                        selectedDate.get(Calendar.HOUR_OF_DAY),
                        selectedDate.get(Calendar.MINUTE),
                        false
                    ).show()
                },
                selectedDate.get(Calendar.YEAR),
                selectedDate.get(Calendar.MONTH),
                selectedDate.get(Calendar.DAY_OF_MONTH)
            ).show()
        }
        binding.dateText.setOnClickListener { binding.changeDateButton.callOnClick() }
    }

    private fun renderDate() {
        binding.dateText.text = DateUtils.formatDisplayDateTime(
            DateUtils.toIso(selectedDate.time)
        )
    }

    private fun setupButtons() {
        binding.backButton.setOnClickListener { finish() }

        binding.saveButton.setOnClickListener { save() }

        binding.deleteButton.setOnClickListener {
            com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("Delete transaction?")
                .setMessage("This entry will be permanently removed.")
                .setPositiveButton("Delete") { _, _ ->
                    viewModel.delete(editingId) { finish() }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun loadExisting() {
        lifecycleScope.launch {
            val tx = viewModel.load(editingId) ?: run { finish(); return@launch }
            editingTx = tx
            type = tx.type
            amountRaw = trimZeros(tx.amount.toString())
            selectedCategoryId = tx.category_id
            binding.noteInput.setText(tx.note.orEmpty())
            savedNote = tx.note
            DateUtils.parseIso(tx.date)?.let {
                selectedDate = Calendar.getInstance().apply { timeInMillis = it.time }
            }
            renderType()
            renderDate()
            updateAmountDisplay()
        }
    }

    private fun save() {
        val amount = amountValue()
        if (amount <= 0) {
            snack("Enter an amount greater than zero")
            return
        }
        val categoryId = selectedCategoryId
        if (categoryId == null) {
            binding.categoryError.visibility = View.VISIBLE
            snack("Choose a category first")
            return
        }
        val note = binding.noteInput.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }

        viewModel.save(
            id = editingId.takeIf { it > 0 },
            categoryId = categoryId,
            amount = amount,
            type = type,
            note = note,
            date = DateUtils.toIso(selectedDate.time)
        ) { finish() }
    }

    private fun snack(msg: String) {
        Snackbar.make(binding.root, msg, Snackbar.LENGTH_SHORT).show()
    }

    private fun trimZeros(value: String): String =
        value.trimEnd('0').trimEnd('.').ifEmpty { "0" }

    companion object {
        const val EXTRA_TRANSACTION_ID = "transaction_id"
        const val EXTRA_TYPE = "type"
        const val EXTRA_CATEGORY_ID = "category_id"
        const val EXTRA_AMOUNT = "amount"
        const val EXTRA_NOTE = "note"
        const val EXTRA_DATE_MILLIS = "date_millis"
    }
}
