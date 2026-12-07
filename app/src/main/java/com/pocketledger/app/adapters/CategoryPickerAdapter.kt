package com.pocketledger.app.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pocketledger.app.R
import com.pocketledger.app.data.Category
import com.pocketledger.app.databinding.ItemCategoryBinding
import com.pocketledger.app.util.IconUtils

/**
 * Grid adapter used for picking a category in the Add/Edit screen.
 * Tracks the selected category internally so taps re-highlight instantly.
 */
class CategoryPickerAdapter(
    initialSelectedId: Long,
    private val onClick: (Category) -> Unit
) : ListAdapter<Category, CategoryPickerAdapter.VH>(DIFF) {

    var selectedId: Long = initialSelectedId
        private set

    fun select(id: Long) {
        val old = selectedId
        if (old == id) return
        selectedId = id
        notifyItemChangedIfPresent(old)
        notifyItemChangedIfPresent(id)
    }

    private fun notifyItemChangedIfPresent(id: Long) {
        val index = currentList.indexOfFirst { it.id == id }
        if (index >= 0) notifyItemChanged(index)
    }

    inner class VH(val binding: ItemCategoryBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemCategoryBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val cat = getItem(position)
        val ctx = holder.binding.root.context
        holder.binding.apply {
            icon.setImageResource(IconUtils.resolve(cat.icon_name))
            label.text = cat.name

            val selected = cat.id == selectedId
            card.setCardBackgroundColor(
                if (selected) ContextCompat.getColor(ctx, R.color.primary_container)
                else com.google.android.material.color.MaterialColors.getColor(
                    card,
                    com.google.android.material.R.attr.colorSurface
                )
            )
            icon.setColorFilter(
                ContextCompat.getColor(
                    ctx,
                    if (selected) R.color.ivy else R.color.gray
                )
            )
            label.setTextColor(
                if (selected) ContextCompat.getColor(ctx, R.color.on_primary_container)
                else com.google.android.material.color.MaterialColors.getColor(
                    label,
                    com.google.android.material.R.attr.colorOnSurface
                )
            )
            root.setOnClickListener { onClick(cat) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Category>() {
            override fun areItemsTheSame(a: Category, b: Category) = a.id == b.id
            override fun areContentsTheSame(a: Category, b: Category) = a == b
        }
    }
}
