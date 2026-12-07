package com.pocketledger.app.ui.settings

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pocketledger.app.R
import com.pocketledger.app.data.Category
import com.pocketledger.app.data.TYPE_INCOME
import com.pocketledger.app.databinding.ItemSettingsCategoryBinding
import com.pocketledger.app.util.IconUtils

class CategoryAdapter(
    private val onDelete: (Category) -> Unit
) : ListAdapter<Category, CategoryAdapter.VH>(DIFF) {

    inner class VH(val binding: ItemSettingsCategoryBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemSettingsCategoryBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val cat = getItem(position)
        val ctx = holder.binding.root.context
        holder.binding.apply {
            icon.setImageResource(IconUtils.resolve(cat.icon_name))
            icon.setColorFilter(
                ContextCompat.getColor(
                    ctx,
                    if (cat.is_custom) R.color.primary else R.color.chart_2
                )
            )
            name.text = cat.name
            badge.text = buildString {
                append(if (cat.is_custom) "Custom" else "Default")
                append(" · ")
                append(if (cat.type == TYPE_INCOME) "Income" else "Expense")
            }
            deleteButton.isEnabled = cat.is_custom
            deleteButton.alpha = if (cat.is_custom) 1f else 0.35f
            deleteButton.setOnClickListener { onDelete(cat) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Category>() {
            override fun areItemsTheSame(a: Category, b: Category) = a.id == b.id
            override fun areContentsTheSame(a: Category, b: Category) = a == b
        }
    }
}
