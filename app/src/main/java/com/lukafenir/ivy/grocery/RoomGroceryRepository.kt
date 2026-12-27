package com.lukafenir.ivy.grocery

import kotlinx.coroutines.flow.Flow

class RoomGroceryRepository(private val groceryDao: GroceryDao) : GroceryRepository {

    override val allItems: Flow<List<GroceryItem>> = groceryDao.getAllItems()

    override suspend fun insert(item: GroceryItem): Long {
        return groceryDao.insertItem(item)
    }

    override suspend fun update(item: GroceryItem){
        val rowsUpdate = groceryDao.updateItem(item)
        if (rowsUpdate == 0) {
            throw ItemNotFoundException(item.id)
        }
    }

    override suspend fun delete(item: GroceryItem){
        groceryDao.deleteItem(item)
    }

    override suspend fun setChecked(id: Int, isChecked: Boolean){
        groceryDao.setChecked(id, isChecked)
    }

    override suspend fun updatePositions(items: List<GroceryItem>) {
        groceryDao.updatePositions(items)
    }
}