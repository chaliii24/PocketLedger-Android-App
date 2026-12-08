package com.pocketledger.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY is_custom ASC, name ASC")
    fun getAll(): Flow<List<Category>>

    @Query("SELECT * FROM categories WHERE type = :type ORDER BY is_custom ASC, name ASC")
    fun getByType(type: String): Flow<List<Category>>

    @Query("SELECT * FROM categories WHERE type = :type ORDER BY is_custom ASC, name ASC")
    suspend fun getByTypeOnce(type: String): List<Category>

    @Query("SELECT * FROM categories ORDER BY is_custom ASC, name ASC")
    suspend fun getAllOnce(): List<Category>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getById(id: Long): Category?

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(category: Category): Long

    @Insert
    suspend fun insertAll(categories: List<Category>)

    @Update
    suspend fun update(category: Category)

    @Delete
    suspend fun delete(category: Category)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets WHERE month_year = :monthYear")
    fun getForMonth(monthYear: String): Flow<List<Budget>>

    @Query("SELECT * FROM budgets WHERE month_year = :monthYear")
    suspend fun getForMonthOnce(monthYear: String): List<Budget>

    @Query("SELECT * FROM budgets WHERE category_id = :categoryId AND month_year = :monthYear")
    suspend fun get(categoryId: Long, monthYear: String): Budget?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(budget: Budget)

    @Query("DELETE FROM budgets WHERE category_id = :categoryId AND month_year = :monthYear")
    suspend fun delete(categoryId: Long, monthYear: String)

    @Query("SELECT * FROM budgets")
    suspend fun getAllOnce(): List<Budget>

    @Insert
    suspend fun insertAll(budgets: List<Budget>)
}

@Dao
interface TransactionDao {
    @Query(
        """SELECT t.id, t.category_id, t.amount, t.type, t.note, t.date,
           c.name AS category_name, c.icon_name
           FROM transactions t JOIN categories c ON c.id = t.category_id
           ORDER BY t.date DESC"""
    )
    fun getAllWithCategory(): Flow<List<TransactionWithCategory>>

    @Query(
        """SELECT t.id, t.category_id, t.amount, t.type, t.note, t.date,
           c.name AS category_name, c.icon_name
           FROM transactions t JOIN categories c ON c.id = t.category_id
           WHERE t.date >= :startIso AND t.date < :endIso
           ORDER BY t.date DESC"""
    )
    fun getBetweenWithCategory(startIso: String, endIso: String): Flow<List<TransactionWithCategory>>

    @Query(
        """SELECT t.id, t.category_id, t.amount, t.type, t.note, t.date,
           c.name AS category_name, c.icon_name
           FROM transactions t JOIN categories c ON c.id = t.category_id
           WHERE t.date >= :startIso AND t.date < :endIso
           ORDER BY t.date DESC"""
    )
    suspend fun getBetweenOnce(startIso: String, endIso: String): List<TransactionWithCategory>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): Transaction?

    @Insert
    suspend fun insert(transaction: Transaction): Long

    @Update
    suspend fun update(transaction: Transaction)

    @Delete
    suspend fun delete(transaction: Transaction)

    // ---- Aggregations ----

    @Query(
        """SELECT COALESCE(SUM(CASE WHEN type = 'INCOME' THEN amount ELSE 0 END), 0) -
           COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN amount ELSE 0 END), 0)
           FROM transactions"""
    )
    fun getBalance(): Flow<Double>

    @Query(
        """SELECT COALESCE(SUM(amount), 0) FROM transactions
           WHERE type = :type AND date >= :startIso AND date < :endIso"""
    )
    fun getSumBetween(type: String, startIso: String, endIso: String): Flow<Double>

    /** One-shot twin of [getSumBetween], for save-time budget checks. */
    @Query(
        """SELECT COALESCE(SUM(amount), 0) FROM transactions
           WHERE type = :type AND date >= :startIso AND date < :endIso"""
    )
    suspend fun getSumBetweenOnce(type: String, startIso: String, endIso: String): Double

    @Query(
        """SELECT COALESCE(SUM(amount), 0) FROM transactions
           WHERE type = 'EXPENSE' AND category_id = :categoryId
           AND date >= :startIso AND date < :endIso"""
    )
    fun getCategorySpend(categoryId: Long, startIso: String, endIso: String): Flow<Double>

    @Query(
        """SELECT c.id AS category_id, c.name AS category_name, c.icon_name,
           COALESCE(SUM(t.amount), 0) AS total
           FROM transactions t JOIN categories c ON c.id = t.category_id
           WHERE t.type = 'EXPENSE' AND t.date >= :startIso AND t.date < :endIso
           GROUP BY c.id ORDER BY total DESC"""
    )
    fun getExpenseTotalsByCategory(startIso: String, endIso: String): Flow<List<CategoryTotal>>

    @Query(
        """SELECT category_id, COUNT(*) AS count FROM transactions
           WHERE type = 'EXPENSE' AND date >= :startIso AND date < :endIso
           GROUP BY category_id"""
    )
    fun getExpenseCountsByCategory(startIso: String, endIso: String): Flow<List<CategoryCount>>

    @Query(
        """SELECT substr(date, 1, 7) AS month, COALESCE(SUM(amount), 0) AS total
           FROM transactions WHERE type = 'EXPENSE' AND date >= :startIso
           GROUP BY month ORDER BY month ASC"""
    )
    fun getMonthlyExpenseTotals(startIso: String): Flow<List<MonthTotal>>

    @Query(
        """SELECT COALESCE(SUM(amount), 0) FROM transactions
           WHERE type = 'EXPENSE' AND category_id = :categoryId
           AND date >= :startIso AND date < :endIso"""
    )
    suspend fun getCategorySpendOnce(categoryId: Long, startIso: String, endIso: String): Double

    /** Daily expense totals, used to bucket spending into weeks. */
    @Query(
        """SELECT substr(date, 1, 10) AS day, COALESCE(SUM(amount), 0) AS total
           FROM transactions WHERE type = 'EXPENSE' AND date >= :startIso
           GROUP BY day ORDER BY day ASC"""
    )
    fun getDailyExpenseTotals(startIso: String): Flow<List<DayTotal>>

    @Query("SELECT * FROM transactions")
    suspend fun getAllOnce(): List<Transaction>
}
