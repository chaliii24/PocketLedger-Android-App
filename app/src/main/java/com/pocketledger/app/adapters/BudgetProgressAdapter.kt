package com.pocketledger.app.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pocketledger.app.R
import com.pocketledger.app.data.Budget
import com.pocketledger.app.data.Category
import com.pocketledger.app.databinding.ItemBudgetBinding
import com.pocketledger.app.util.FormatUtils
import com.pocketledger.app.util.IconUtils

data class BudgetDisplayItem(
    val category: Category,
    val budget: Budget,
    val spent: Double
) {
    val percent: Int
        get() = if (budget.monthly_limit <= 0) 0
        else ((spent / budget.monthly_limit) * 100).toInt()

    /** Green < 75%, Yellow 75–99%, Red >= 100% */
    val state: Int
        get() = when {
            percent >= 100 -> 2
            percent >= 75 -> 1
            else -> 0
        }
}

/**
 * Progress-bar rows shown on the dashboard (and reusable on Budgets screen).
 */
class BudgetProgressAdapter(
    private val onClick: (BudgetDisplayItem) -> Unit = {}
) : ListAdapter<BudgetDisplayItem, BudgetProgressAdapter.VH>(DIFF) {

    inner class VH(val binding: ItemBudgetBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemBudgetBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = getItem(position)
        val ctx = holder.binding.root.context
        holder.binding.apply {
            icon.setImageResource(IconUtils.resolve(item.category.icon_name))
            categoryName.text = item.category.name
            amounts.text = buildString {
                append(FormatUtils.peso(item.spent))
                append(" / ")
                append(FormatUtils.peso(item.budget.monthly_limit))
            }

            val colorRes = when (item.state) {
                2 -> R.color.budget_over
                1 -> R.color.budget_warn
                else -> R.color.budget_ok
            }
            val color = ContextCompat.getColor(ctx, colorRes)
            progressBar.max = 100
            progressBar.progress = item.percent.coerceIn(0, 100)
            progressBar.progressTintList =
                android.content.res.ColorStateList.valueOf(color)

            status.text = buildString {
                append(item.percent)
                append("%")
                if (item.state == 2) {
                    if (item.spent > item.budget.monthly_limit)
                        append(" • OVER")
                    else
                        append(" • LIMIT REACHED")
                } else if (item.state == 1) append(" • Warning")
            }
            status.setTextColor(color)

            root.setOnClickListener { onClick(item) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<BudgetDisplayItem>() {
            override fun areItemsTheSame(a: BudgetDisplayItem, b: BudgetDisplayItem) =
                a.category.id == b.category.id

            override fun areContentsTheSame(a: BudgetDisplayItem, b: BudgetDisplayItem) =
                a == b
        }
    }
}
