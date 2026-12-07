package com.pocketledger.app.util

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.pocketledger.app.data.AppDatabase
import com.pocketledger.app.data.Budget
import com.pocketledger.app.data.Category
import com.pocketledger.app.data.Transaction
import com.pocketledger.app.data.TYPE_EXPENSE
import com.pocketledger.app.data.TYPE_INCOME
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * Full local backup / restore of the SQLite database as a readable JSON file.
 */
object BackupManager {

    private const val FORMAT_VERSION = 2

    suspend fun backup(context: Context, uri: Uri): Int {
        val db = AppDatabase.getInstance(context)
        val categories = db.categoryDao().getAllOnce()
        val budgets = db.budgetDao().getAllOnce()
        val transactions = db.transactionDao().getAllOnce()

        val root = JSONObject()
        root.put("app", "PocketLedger")
        root.put("version", FORMAT_VERSION)
        root.put("exported_at", DateUtils.nowIso())

        root.put("categories", JSONArray().apply {
            categories.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("icon_name", c.icon_name)
                    put("is_custom", c.is_custom)
                    put("type", c.type)
                })
            }
        })

        root.put("budgets", JSONArray().apply {
            budgets.forEach { b ->
                put(JSONObject().apply {
                    put("id", b.id)
                    put("category_id", b.category_id)
                    put("monthly_limit", b.monthly_limit)
                    put("month_year", b.month_year)
                })
            }
        })

        root.put("transactions", JSONArray().apply {
            transactions.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id)
                    put("category_id", t.category_id)
                    put("amount", t.amount)
                    put("type", t.type)
                    put("note", t.note ?: JSONObject.NULL)
                    put("date", t.date)
                })
            }
        })

        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(root.toString(2).toByteArray(Charsets.UTF_8))
        } ?: throw IOException("Cannot open backup output")

        return transactions.size
    }

    /**
     * Replaces ALL current data with the backup contents.
     * Returns the number of transactions restored.
     */
    suspend fun restore(context: Context, uri: Uri): Int {
        val text = context.contentResolver.openInputStream(uri)
            ?.use { it.readBytes().decodeToString() }
            ?: throw IOException("Cannot read backup file")

        val root = JSONObject(text)
        if (root.optString("app") != "PocketLedger") {
            throw IOException("Not a PocketLedger backup file")
        }

        val categories = mutableListOf<Category>()
        root.getJSONArray("categories").let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val catName = o.getString("name")
                val catType = o.optString("type", "").ifBlank {
                    // Older backups had no type: infer the built-in income categories.
                    if (catName in setOf("Salary", "Freelance", "Business")) TYPE_INCOME
                    else TYPE_EXPENSE
                }
                categories += Category(
                    id = o.getLong("id"),
                    name = catName,
                    icon_name = o.getString("icon_name"),
                    is_custom = o.optBoolean("is_custom", false),
                    type = catType
                )
            }
        }

        val budgets = mutableListOf<Budget>()
        root.getJSONArray("budgets").let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                budgets += Budget(
                    id = o.getLong("id"),
                    category_id = o.getLong("category_id"),
                    monthly_limit = o.getDouble("monthly_limit"),
                    month_year = o.getString("month_year")
                )
            }
        }

        val transactions = mutableListOf<Transaction>()
        root.getJSONArray("transactions").let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val noteRaw = o.opt("note")
                transactions += Transaction(
                    id = o.getLong("id"),
                    category_id = o.getLong("category_id"),
                    amount = o.getDouble("amount"),
                    type = o.getString("type"),
                    note = if (noteRaw == null || noteRaw == JSONObject.NULL)
                        null else noteRaw as String,
                    date = o.getString("date")
                )
            }
        }

        val db = AppDatabase.getInstance(context)
        // Clear and re-insert with explicit ids so foreign keys line up,
        // all inside a single transaction so a failure can't wipe the data.
        db.withTransaction {
            db.clearAllTables()
            categories.forEach { db.categoryDao().insert(it) }
            budgets.forEach { db.budgetDao().upsert(it) }
            transactions.forEach { db.transactionDao().insert(it) }
        }

        return transactions.size
    }
}
