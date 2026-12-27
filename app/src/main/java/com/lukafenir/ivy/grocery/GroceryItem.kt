package com.lukafenir.ivy.grocery

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "grocery_items")
data class GroceryItem(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val name: String,
    val isChecked: Boolean = false,
    /** Where the item sits in the list, lowest first. Can have gaps, e.g. after a delete. */
    @ColumnInfo(defaultValue = "0")
    val position: Int = 0
)

/** Sorts items to match [orderedIds]. Items it doesn't mention go last, in their current order. */
fun List<GroceryItem>.inOrder(orderedIds: List<Int>): List<GroceryItem> {
    val indexById = orderedIds.withIndex().associate { (index, id) -> id to index }
    return sortedBy { indexById[it.id] ?: Int.MAX_VALUE }
}
