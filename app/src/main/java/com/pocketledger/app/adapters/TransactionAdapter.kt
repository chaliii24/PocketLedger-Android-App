package com.pocketledger.app.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pocketledger.app.R
import com.pocketledger.app.data.TransactionWithCategory
import com.pocketledger.app.data.TYPE_INCOME
import com.pocketledger.app.databinding.ItemTransactionBinding
import com.pocketledger.app.util.FormatUtils
import com.pocketledger.app.util.IconUtils

class TransactionAdapter(
    private val onClick: (TransactionWithCategory) -> Unit,
    private val onLongClick: (TransactionWithCategory) -> Unit
) : ListAdapter<TransactionWithCategory, TransactionAdapter.VH>(DIFF) {

    inner class VH(val binding: ItemTransactionBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemTransactionBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val t = getItem(position)
        val ctx = holder.binding.root.context
        holder.binding.apply {
            icon.setImageResource(IconUtils.resolve(t.icon_name))
            categoryName.text = t.category_name
            subtitle.text = buildString {
                val n = t.note?.takeIf { it.isNotBlank() }
                if (n != null) {
                    append(n)
                    append(" • ")
                }
                append(
                    com.pocketledger.app.util.DateUtils.formatDisplayDateTime(t.date)
                )
            }
            amount.text = FormatUtils.signedPeso(t.amount, t.type)

            val colorRes =
                if (t.type == TYPE_INCOME) R.color.income else R.color.expense
            amount.setTextColor(ContextCompat.getColor(ctx, colorRes))
            iconCircle.backgroundTintList = android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(
                    ctx,
                    if (t.type == TYPE_INCOME) R.color.icon_bg_green
                    else R.color.icon_bg_red
                )
            )
            icon.setColorFilter(ContextCompat.getColor(ctx, colorRes))

            root.setOnClickListener { onClick(t) }
            root.setOnLongClickListener {
                onLongClick(t)
                true
            }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<TransactionWithCategory>() {
            override fun areItemsTheSame(
                a: TransactionWithCategory, b: TransactionWithCategory
            ) = a.id == b.id

            override fun areContentsTheSame(
                a: TransactionWithCategory, b: TransactionWithCategory
            ) = a == b
        }
    }
}
