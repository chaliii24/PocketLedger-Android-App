package com.pocketledger.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

const val TYPE_EXPENSE = "EXPENSE"
const val TYPE_INCOME = "INCOME"

@Entity(tableName = "categories")
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val icon_name: String,
    val is_custom: Boolean = false,
    /** TYPE_EXPENSE or TYPE_INCOME — decides which tab the category belongs to. */
    val type: String = TYPE_EXPENSE
)

@Entity(
    tableName = "budgets",
    foreignKeys = [
        ForeignKey(
            entity = Category::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["category_id", "month_year"], unique = true)]
)
data class Budget(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category_id: Long,
    val monthly_limit: Double,
    val month_year: String
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = Category::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("category_id"), Index("date")]
)
data class Transaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category_id: Long,
    val amount: Double,
    val type: String,
    val note: String?,
    val date: String
)

/** Transactions joined with their category, for display and export. */
data class TransactionWithCategory(
    val id: Long,
    val category_id: Long,
    val amount: Double,
    val type: String,
    val note: String?,
    val date: String,
    val category_name: String,
    val icon_name: String
)

data class CategoryTotal(
    val category_id: Long,
    val category_name: String,
    val icon_name: String,
    val total: Double
)

/** Number of expense transactions recorded per category in a month. */
data class CategoryCount(
    val category_id: Long,
    val count: Int
)

data class MonthTotal(
    val month: String,
    val total: Double
)

data class DayTotal(
    val day: String,
    val total: Double
)
