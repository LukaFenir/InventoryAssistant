package com.lukafenir.ivy.grocery

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GroceryDao {

    @Query("SELECT * FROM grocery_items ORDER BY position, id")
    fun getAllItems(): Flow<List<GroceryItem>>

    @Insert
    suspend fun insertItem(item: GroceryItem): Long

    @Update
    suspend fun updateItem(item: GroceryItem): Int

    @Delete
    suspend fun deleteItem(item: GroceryItem)

    @Query("UPDATE grocery_items SET isChecked = :isChecked WHERE id = :id")
    suspend fun setChecked(id: Int, isChecked: Boolean)

    @Query("UPDATE grocery_items SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Int, position: Int): Int

    /**
     * Saves only the position of each item, so a newer name or isChecked isn't overwritten.
     * If any item is missing, this throws and no positions are changed.
     */
    @Transaction
    suspend fun updatePositions(items: List<GroceryItem>) {
        items.forEach { item ->
            if (setPosition(item.id, item.position) == 0) throw ItemNotFoundException(item.id)
        }
    }
}