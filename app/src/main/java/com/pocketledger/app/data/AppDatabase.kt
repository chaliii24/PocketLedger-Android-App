package com.pocketledger.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [Category::class, Budget::class, Transaction::class],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun budgetDao(): BudgetDao
    abstract fun transactionDao(): TransactionDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val DEFAULT_CATEGORIES = listOf(
            Triple("Food", "ic_food", TYPE_EXPENSE),
            Triple("Transport", "ic_transport", TYPE_EXPENSE),
            Triple("Utilities", "ic_utilities", TYPE_EXPENSE),
            Triple("Entertainment", "ic_entertainment", TYPE_EXPENSE),
            Triple("Health", "ic_health", TYPE_EXPENSE),
            Triple("Salary", "ic_salary", TYPE_INCOME),
            Triple("Freelance", "ic_freelance", TYPE_INCOME),
            Triple("Business", "ic_business", TYPE_INCOME)
        )

        /** Existing installs: add the type column and tag the known income categories. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE categories ADD COLUMN type TEXT NOT NULL DEFAULT '$TYPE_EXPENSE'"
                )
                db.execSQL(
                    "UPDATE categories SET type = '$TYPE_INCOME' " +
                        "WHERE name IN ('Salary', 'Freelance')"
                )
            }
        }

        /** Existing installs: add the Business income category. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "INSERT INTO categories (name, icon_name, is_custom, type) " +
                        "SELECT 'Business', 'ic_business', 0, '$TYPE_INCOME' " +
                        "WHERE NOT EXISTS (" +
                        "SELECT 1 FROM categories WHERE name = 'Business' AND type = '$TYPE_INCOME'" +
                        ")"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "pocketledger.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            CoroutineScope(Dispatchers.IO).launch {
                                val dao = getInstance(context).categoryDao()
                                if (dao.count() == 0) {
                                    dao.insertAll(
                                        DEFAULT_CATEGORIES.map { (name, icon, type) ->
                                            Category(
                                                name = name,
                                                icon_name = icon,
                                                type = type
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    })
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
