package com.lukafenir.ivy.grocery

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.forEach
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GroceryViewModel(private val repository: GroceryRepository) : ViewModel() {

    private val _isInManagementMode = MutableStateFlow<Boolean>(false)
    private val _editingItemId = MutableStateFlow<Int?>(null)

    val isInManagementMode: StateFlow<Boolean> = _isInManagementMode.asStateFlow()
    val editingItemId: StateFlow<Int?> = _editingItemId.asStateFlow()

    val allItems: StateFlow<List<GroceryItem>> = repository.allItems.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    /** Adds an item to the bottom of the list. */
    fun addItem(name: String) {
        viewModelScope.launch {
            if(name.isNotBlank()) {
                // Not allItems.value: it is still empty until the database has loaded
                val lastPosition = repository.allItems.first().maxOfOrNull { it.position } ?: -1
                repository.insert(GroceryItem(name = name.trim(), position = lastPosition + 1))
            }
        }
    }

    /**
     * Saves a new name for the item with [id] and ends editing.
     *
     * Editing ends straight away, even if the name is blank (which cancels the edit and keeps
     * the old name). The item is looked up by id so its latest state (e.g. isChecked) is kept.
     */
    fun renameItem(id: Int, newName: String) {
        _editingItemId.value = null
        saveName(id, newName)
    }

    private fun saveName(id: Int, newName: String) {
        val name = newName.trim()
        if (name.isBlank()) return

        val item = allItems.value.find { it.id == id } ?: return
        if (item.name == name) return

        viewModelScope.launch {
            try {
                repository.update(item.copy(name = name))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to rename item $id", e)
            }
        }
    }

    fun setChecked(id: Int, isChecked: Boolean){
        viewModelScope.launch {
            repository.setChecked(id, isChecked)
        }
    }

    /**
     * Saves a new list order. Only the ids are taken from the caller; everything else comes from
     * the latest items, and only items whose position changed are written.
     */
    fun reorderItems(orderedIds: List<Int>) {
        val items = allItems.value
        val reordered = items.inOrder(orderedIds)
        if (reordered == items) return

        val moved = reordered
            .mapIndexed { index, item -> item.copy(position = index) }
            .filterNot { it in items }

        viewModelScope.launch {
            try {
                repository.updatePositions(moved)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to reorder items", e)
            }
        }
    }

    fun deleteItem(item: GroceryItem) {
        viewModelScope.launch {
            repository.delete(item)
        }
    }

    /**
     * Starts editing [item]'s name. Editing always happens in management mode, so this enters it.
     * The editing id is set before the mode so management-mode observers already see the edit.
     *
     * If another item is being edited, [unsavedName] is saved to it first.
     */
    fun startEditing(item: GroceryItem, unsavedName: String? = null){
        val previousId = _editingItemId.value
        if (previousId != null && previousId != item.id && unsavedName != null) {
            saveName(previousId, unsavedName)
        }
        _editingItemId.value = item.id
        _isInManagementMode.value = true
    }

    /** Saves [unsavedName] to the item being edited, if any, and ends editing. */
    fun finishEditing(unsavedName: String?) {
        val id = _editingItemId.value ?: return
        _editingItemId.value = null
        if (unsavedName != null) saveName(id, unsavedName)
    }

    /** Ends editing without saving, and stays in management mode. */
    fun cancelEditing() {
        _editingItemId.value = null
    }

    fun enterManagementMode() {
        _isInManagementMode.value = true
    }

    fun exitManagementMode() {
        _isInManagementMode.value = false
        _editingItemId.value = null
    }

    companion object {
        private const val TAG = "GroceryViewModel"
    }

}
