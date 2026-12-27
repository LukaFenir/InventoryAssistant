package com.lukafenir.ivy.grocery

import android.annotation.SuppressLint
import android.graphics.Paint
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.getSystemService
import androidx.core.view.ViewCompat
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.lukafenir.ivy.R

class GroceryAdapter(
    private val onCheckedChanged: (GroceryItem, Boolean) -> Unit,
    private val onStartEdit: (item: GroceryItem, unsavedName: String?) -> Unit,
    private val onDeleteItem: (GroceryItem) -> Unit,
    private val onSaveEdit: (GroceryItem, String) -> Unit,
    private val onStartDrag: (holder: ViewHolder, unsavedName: String?) -> Unit,
    private val onReorder: (orderedIds: List<Int>) -> Unit
): ListAdapter<GroceryItem, GroceryAdapter.ViewHolder>(GroceryDiffCallback()) {

    private var isInManagementMode: Boolean = false
    private var editingItemId: Int? = null

    /** The text typed so far for the item being edited. Kept here because its row can be recycled. */
    private var editingText: String? = null

    /** The ids in the order shown when a drag started, or null when nothing is being dragged. */
    private var orderBeforeDrag: List<Int>? = null

    /** The ids in the order the current drag has put them in. */
    private var dragOrder: List<Int>? = null

    /** Shows [items]. During a drag they keep the dragged order, which isn't saved until the drop. */
    fun showItems(items: List<GroceryItem>) {
        submitList(dragOrder?.let { items.inOrder(it) } ?: items)
    }

    fun startDrag() {
        orderBeforeDrag = currentList.map { it.id }
        dragOrder = orderBeforeDrag
    }

    /** Moves a row while it is dragged. Returns false if either row has gone. */
    fun moveItem(from: Int, to: Int): Boolean {
        if (from !in currentList.indices || to !in currentList.indices) return false
        val items = currentList.toMutableList()
        items.add(to, items.removeAt(from))
        dragOrder = items.map { it.id }
        submitList(items)
        return true
    }

    fun endDrag() {
        // Not currentList: it may not have caught up with the last move yet
        val newOrder = dragOrder
        val hasMoved = newOrder != orderBeforeDrag
        orderBeforeDrag = null
        dragOrder = null
        if (newOrder != null && hasMoved) onReorder(newOrder)
    }

    fun setManagementMode(inMode: Boolean){
        // Returning to the app re-sends the same mode; rebinding then would reset text being typed
        if (isInManagementMode == inMode) return
        isInManagementMode = inMode
        notifyDataSetChanged()
    }

    fun setEditingItem(id: Int?){
        if (editingItemId == id) return
        val previousId = editingItemId
        editingItemId = id
        editingText = null
        // Only rebind the rows whose editing state changed
        listOf(previousId, id).distinct().filterNotNull().forEach { changedId ->
            val position = currentList.indexOfFirst { it.id == changedId }
            // The payload keeps the same ViewHolder, which may be in the middle of a drag
            if (position != -1) notifyItemChanged(position, REBIND_IN_PLACE)
        }
    }

    @SuppressLint("ClickableViewAccessibility") // The handle has no click action
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_grocery, parent, false)
        val holder = ViewHolder(view)
        holder.groceryNameEdit.doAfterTextChanged { text ->
            val boundId = holder.editingBoundId
            if (boundId != null && boundId == editingItemId) editingText = text.toString()
        }
        holder.groceryDragHandle.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) onStartDrag(holder, editingText)
            // Consumed so that holding the handle still doesn't long-click the card and start an edit
            true
        }
        // Screen readers offer these instead of dragging. Added once per holder, not on every bind.
        holder.addMoveAction(R.string.move_up, offset = -1)
        holder.addMoveAction(R.string.move_down, offset = 1)
        return holder
    }

    private fun ViewHolder.addMoveAction(labelId: Int, offset: Int) {
        ViewCompat.addAccessibilityAction(groceryDragHandle, itemView.context.getString(labelId)) { _, _ ->
            val from = bindingAdapterPosition
            val to = from + offset
            if (from !in currentList.indices || to !in currentList.indices) return@addAccessibilityAction false
            val ids = currentList.map { it.id }.toMutableList()
            ids.add(to, ids.removeAt(from))
            onReorder(ids)
            true
        }
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = getItem(position)
        holder.groceryName.text = item.name
        // Children that handle touch themselves (checkbox, delete, open EditText) keep their own presses
        holder.groceryCard.setOnLongClickListener { onStartEdit(item, editingText); true }
        holder.showChecked(item.isChecked, isEditing = isInManagementMode && item.id == editingItemId)

        if (isInManagementMode){
            holder.groceryCheckBox.setOnCheckedChangeListener(null)
            holder.groceryCheckBox.visibility = View.INVISIBLE
            holder.groceryDeleteButton.visibility = View.VISIBLE
            holder.groceryDragHandle.visibility = View.VISIBLE
            holder.groceryDragHandle.contentDescription =
                holder.itemView.context.getString(R.string.reorder_item, item.name)
            holder.groceryDeleteButton.setOnClickListener { onDeleteItem(item) }
            // While another item is being edited, a single tap moves the edit to this one
            holder.groceryCard.setOnClickListener {
                if (editingItemId != null && editingItemId != item.id) onStartEdit(item, editingText)
            }
            if(item.id == editingItemId) {
                holder.groceryNameEdit.visibility = View.VISIBLE
                holder.groceryName.visibility = View.GONE
                // Only set up the field when editing starts, so a rebind while typing keeps the text
                if (holder.editingBoundId != item.id) {
                    holder.editingBoundId = item.id
                    holder.groceryNameEdit.setText(editingText ?: item.name)
                    holder.groceryNameEdit.post { holder.groceryNameEdit.focusAndShowKeyboard() }
                }
                holder.groceryNameEdit.setOnEditorActionListener { view, actionId, event ->
                    // IME_ACTION_DONE from the soft keyboard; Enter key event from a hardware keyboard
                    val isDone = actionId == EditorInfo.IME_ACTION_DONE
                    val isEnter = event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN
                    if (isDone || isEnter) {
                        onSaveEdit(item, view.text.toString())
                        true
                    } else {
                        false
                    }
                }
            } else {
                holder.editingBoundId = null
                holder.groceryName.visibility = View.VISIBLE
                holder.groceryNameEdit.visibility = View.GONE
                holder.groceryNameEdit.setOnEditorActionListener(null)
                holder.groceryNameEdit.setText(null)
            }
        } else {
            holder.groceryCard.setOnClickListener(null)
            holder.groceryCard.isClickable = false
            holder.editingBoundId = null
            holder.groceryCheckBox.setOnCheckedChangeListener(null)
            holder.groceryNameEdit.setOnEditorActionListener(null)
            holder.groceryNameEdit.visibility = View.GONE
            holder.groceryName.visibility = View.VISIBLE
            holder.groceryCheckBox.visibility = View.VISIBLE
            holder.groceryCheckBox.isChecked = item.isChecked
            holder.groceryCheckBox.setOnCheckedChangeListener { _, isChecked ->
                onCheckedChanged(item, isChecked)
            }
            holder.groceryDeleteButton.visibility = View.GONE
            holder.groceryDragHandle.visibility = View.GONE
        }
    }

    override fun onViewRecycled(holder: ViewHolder) {
        // Otherwise a reused row would show the discarded text the next time this item is edited
        holder.editingBoundId = null
    }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val groceryCard: MaterialCardView = itemView.findViewById(R.id.groceryCard)
        val groceryName: TextView = itemView.findViewById(R.id.groceryName)
        val groceryCheckBox: CheckBox = itemView.findViewById(R.id.groceryCheckBox)
        val groceryDeleteButton: MaterialButton = itemView.findViewById(R.id.groceryDeleteButton)
        val groceryDragHandle: ImageView = itemView.findViewById(R.id.groceryDragHandle)
        val groceryNameEdit: EditText = itemView.findViewById(R.id.groceryNameEdit)

        /** The id of the item this holder's EditText was set up for, or null when not editing. */
        var editingBoundId: Int? = null

        /** Crosses out and fades a checked item. An item being edited isn't faded, so it stays readable. */
        fun showChecked(isChecked: Boolean, isEditing: Boolean) {
            groceryName.paintFlags = if (isChecked) {
                groceryName.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            } else {
                groceryName.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
            }
            // Fade the card, not itemView: RecyclerView's item animator resets itemView's alpha to 1
            groceryCard.alpha = if (isChecked && !isEditing) CHECKED_ALPHA else 1f
        }
    }

    private companion object {
        const val CHECKED_ALPHA = 0.5f
    }

    private fun EditText.focusAndShowKeyboard() {
        if (!isAttachedToWindow || visibility != View.VISIBLE) return
        requestFocus()
        setSelection(text.length)
        context.getSystemService<InputMethodManager>()?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
    }
}

/** Payload that rebinds a row without replacing its ViewHolder. */
private val REBIND_IN_PLACE = Any()

class GroceryDiffCallback : DiffUtil.ItemCallback<GroceryItem>() {
    override fun areItemsTheSame(oldItem: GroceryItem, newItem: GroceryItem): Boolean {
        return oldItem.id == newItem.id
    }

    override fun areContentsTheSame(oldItem: GroceryItem, newItem: GroceryItem): Boolean {
        // Position isn't shown, and ignoring it saves rebinding every row after a drop
        return oldItem.copy(position = newItem.position) == newItem
    }

    // Any payload keeps the same ViewHolder, which may be in the middle of a drag
    override fun getChangePayload(oldItem: GroceryItem, newItem: GroceryItem): Any = REBIND_IN_PLACE
}
