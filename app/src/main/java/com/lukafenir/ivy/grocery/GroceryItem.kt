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