package com.pocketledger.app.ui.transaction

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pocketledger.app.data.AppDatabase
import com.pocketledger.app.data.Category
import com.pocketledger.app.data.Transaction
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AddEditTransactionViewModel(app: Application) : AndroidViewModel(app) {

    private val db = AppDatabase.getInstance(app)

    val categories: StateFlow<List<Category>> = db.categoryDao().getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var editing: Transaction? = null

    val isEditing: Boolean get() = editing != null

    suspend fun load(id: Long): Transaction? {
        val tx = db.transactionDao().getById(id)
        editing = tx
        return tx
    }

    fun save(
        id: Long?,
        categoryId: Long,
        amount: Double,
        type: String,
        note: String?,
        date: String,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            if (id != null && id > 0) {
                db.transactionDao().update(
                    Transaction(
                        id = id,
                        category_id = categoryId,
                        amount = amount,
                        type = type,
                        note = note,
                        date = date
                    )
                )
            } else {
                db.transactionDao().insert(
                    Transaction(
                        category_id = categoryId,
                        amount = amount,
                        type = type,
                        note = note,
                        date = date
                    )
                )
            }
            onDone()
        }
    }

    fun delete(id: Long, onDone: () -> Unit) {
        viewModelScope.launch {
            editing?.let { db.transactionDao().delete(it) }
            onDone()
        }
    }

    fun addCategory(name: String, iconName: String, onDone: (Category) -> Unit) {
        viewModelScope.launch {
            val newId = db.categoryDao().insert(
                Category(name = name, icon_name = iconName, is_custom = true)
            )
            onDone(Category(id = newId, name = name, icon_name = iconName, is_custom = true))
        }
    }

    fun deleteCategory(category: Category, onDone: () -> Unit) {
        viewModelScope.launch {
            db.categoryDao().delete(category)
            onDone()
        }
    }
}
