package com.lukafenir.ivy.grocery

import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import androidx.transition.Visibility
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.lukafenir.ivy.R

class GroceryAdapter(
    private val onCheckedChanged: (GroceryItem, Boolean) -> Unit,
    private val onLongClick: (GroceryItem) -> Unit,
    private val onDeleteItem: (GroceryItem) -> Unit
) : ListAdapter<GroceryItem, GroceryAdapter.ViewHolder>(GroceryDiffCallback()) {

    private var isInManagementMode: Boolean = false

    fun setManagementMode(inMode: Boolean){
        isInManagementMode = inMode
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_grocery, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = getItem(position)
        holder.groceryName.text = item.name
        holder.showChecked(item.isChecked)
        holder.groceryCard.setOnLongClickListener { onLongClick(item); true }

        if (isInManagementMode){
            holder.groceryCheckBox.setOnCheckedChangeListener(null)
            holder.groceryCheckBox.visibility = View.INVISIBLE
            holder.groceryDeleteButton.visibility = View.VISIBLE
            holder.groceryDeleteButton.setOnClickListener { onDeleteItem(item) }
        } else {
            holder.groceryCheckBox.visibility = View.VISIBLE
            holder.groceryCheckBox.setOnCheckedChangeListener(null)
            holder.groceryCheckBox.isChecked = item.isChecked
            holder.groceryCheckBox.setOnCheckedChangeListener { _, isChecked ->
                onCheckedChanged(item, isChecked)
            }
            holder.groceryDeleteButton.visibility = View.GONE
            holder.groceryDeleteButton.setOnClickListener(null)
        }
    }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val groceryCard: MaterialCardView = itemView.findViewById(R.id.groceryCard)
        val groceryName: TextView = itemView.findViewById(R.id.groceryName)
        val groceryCheckBox: CheckBox = itemView.findViewById(R.id.groceryCheckBox)
        val groceryDeleteButton: MaterialButton = itemView.findViewById(R.id.groceryDeleteButton)

        /** Crosses out and fades a checked item. */
        fun showChecked(isChecked: Boolean) {
            groceryName.paintFlags = if (isChecked) {
                groceryName.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            } else {
                groceryName.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
            }
            // Fade the card, not itemView: RecyclerView's item animator resets itemView's alpha to 1
            groceryCard.alpha = if (isChecked) CHECKED_ALPHA else 1f
        }
    }

    private companion object {
        const val CHECKED_ALPHA = 0.5f
    }
}

class GroceryDiffCallback : DiffUtil.ItemCallback<GroceryItem>() {
    override fun areItemsTheSame(oldItem: GroceryItem, newItem: GroceryItem): Boolean {
        return oldItem.id == newItem.id
    }

    override fun areContentsTheSame(oldItem: GroceryItem, newItem: GroceryItem): Boolean {
        return oldItem == newItem
    }
}
