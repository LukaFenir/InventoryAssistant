package com.lukafenir.ivy.grocery

import android.util.Log
import kotlinx.coroutines.flow.Flow

class SyncedGroceryRepository (
    private val local: GroceryRepository,
    private val remote: GroceryRepository
) : GroceryRepository {

    override val allItems: Flow<List<GroceryItem>>
        get() = local.allItems

    override suspend fun insert(item: GroceryItem) : Long {
        val generatedId = local.insert(item)
        remote.insert(item.copy(id = generatedId.toInt()))
        Log.d("SyncedGroceryRepository", "Item inserted in local and remote: $item")
        return generatedId
    }

    override suspend fun update(item: GroceryItem) {
        local.update(item)
        remote.update(item)
        Log.d("SyncedGroceryRepository", "Item updated in local and remote: $item")
    }

    override suspend fun delete(item: GroceryItem) {
        local.delete(item)
        remote.delete(item)
        Log.d("SyncedGroceryRepository", "Item deleted from local and remote: $item")
    }

    override suspend fun setChecked(id: Int, isChecked: Boolean) {
        local.setChecked(id, isChecked)
        remote.setChecked(id, isChecked)
        Log.d("SyncedGroceryRepository", "Item checked in local and remote: $id")
    }

    override suspend fun updatePositions(items: List<GroceryItem>) {
        local.updatePositions(items)
        remote.updatePositions(items)
        Log.d("SyncedGroceryRepository", "Positions updated in local and remote: ${items.map { it.id }}")
    }
}