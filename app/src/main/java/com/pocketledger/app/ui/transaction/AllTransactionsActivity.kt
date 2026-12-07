package com.pocketledger.app.ui.transaction

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.pocketledger.app.R
import com.pocketledger.app.adapters.TransactionAdapter
import com.pocketledger.app.data.AppDatabase
import com.pocketledger.app.databinding.ActivityAllTransactionsBinding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class AllTransactionsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAllTransactionsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAllTransactionsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.backButton.setOnClickListener { finish() }

        val txAdapter = TransactionAdapter(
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

        lifecycleScope.launch {
            AppDatabase.getInstance(this@AllTransactionsActivity)
                .transactionDao()
                .getAllWithCategory()
                .collectLatest { list ->
                    txAdapter.submitList(list)
                    binding.emptyState.visibility =
                        if (list.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
                }
        }
    }
}