package com.pocketledger.app.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pocketledger.app.databinding.ItemQuickTemplateBinding

data class QuickTemplate(
    val label: String,
    val amountLabel: String,
    val onClick: () -> Unit
)

/** Horizontal chips for one-tap quick-add templates. */
class QuickAddAdapter :
    ListAdapter<QuickTemplate, QuickAddAdapter.VH>(DIFF) {

    inner class VH(val binding: ItemQuickTemplateBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemQuickTemplateBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = getItem(position)
        holder.binding.apply {
            label.text = item.label
            amount.text = item.amountLabel
            root.setOnClickListener { item.onClick() }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<QuickTemplate>() {
            override fun areItemsTheSame(a: QuickTemplate, b: QuickTemplate) =
                a.label == b.label && a.amountLabel == b.amountLabel

            override fun areContentsTheSame(a: QuickTemplate, b: QuickTemplate) =
                a == b
        }
    }
}
