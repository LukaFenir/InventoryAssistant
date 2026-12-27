package com.lukafenir.ivy.grocery

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GroceryDaoTest {

    private lateinit var database: GroceryDatabase
    private lateinit var dao: GroceryDao

    @Before
    fun setup() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            GroceryDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = database.groceryDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun insertItem_returnsGeneratedId() = runTest {
        val id = dao.insertItem(GroceryItem(name = "Milk"))

        assertTrue("Insert should return a positive generated ID", id > 0)
        val items = dao.getAllItems().first()
        assertEquals("The stored item should have the generated ID", id, items[0].id.toLong())
    }

    @Test
    fun getAllItemsOnEmptyDatabase_returnsEmptyList() = runTest {
        val items = dao.getAllItems().first()

        assertEquals("Should be zero items", 0, items.size)
    }

    @Test
    fun insertItem_appearsInGetAllItems() = runTest {
        dao.insertItem(GroceryItem(name = "Milk"))

        val items = dao.getAllItems().first()
        assertEquals("Should be one item", 1, items.size)
        assertEquals("The item's name should be Milk","Milk", items[0].name)
        assertEquals("The item should be unchecked", false, items[0].isChecked)
    }

    @Test
    fun insertItemWithSameName_bothAppearInGetAllItems() = runTest {
        dao.insertItem(GroceryItem(name = "Milk"))
        dao.insertItem(GroceryItem(name = "Milk"))

        val items = dao.getAllItems().first()
        assertEquals("Should be two items", 2, items.size)
        assertEquals("The first item's name should be Milk","Milk", items[0].name)
        assertEquals("The second item's name should be Milk","Milk", items[1].name)
    }

    @Test
    fun getAllItems_ordersByPositionThenId() = runTest {
        dao.insertItem(GroceryItem(name = "Milk", position = 2))
        dao.insertItem(GroceryItem(name = "Eggs", position = 1))
        dao.insertItem(GroceryItem(name = "Bread", position = 1))

        val names = dao.getAllItems().first().map { it.name }
        assertEquals(listOf("Eggs", "Bread", "Milk"), names)
    }

    @Test
    fun updateItem_changesItemName() = runTest {
        dao.insertItem(GroceryItem(name = "Milk"))
        val items = dao.getAllItems().first()
        assertEquals("Item should be named milk", "Milk", items[0].name)

        val updatedRows = dao.updateItem(items[0].copy(name = "Cheese"))
        assertEquals(1, updatedRows)

        val updatedItems = dao.getAllItems().first()
        assertEquals(1, updatedItems.size)
        assertEquals("Item should be named cheese after update", "Cheese", updatedItems[0].name)
    }

    @Test
    fun updateItemOnNonexistentItem_returnsZeroAndDoesNotUpdateExistingItem() = runTest {
        val generatedId = dao.insertItem(GroceryItem(name = "Milk"))
        val items = dao.getAllItems().first()
        assertEquals("Item should be named milk", "Milk", items[0].name)

        val differentId = generatedId.toInt() + 1
        val updatedRows = dao.updateItem(GroceryItem(id = differentId, name = "Cheese"))
        assertEquals(0, updatedRows)

        val updatedItems = dao.getAllItems().first()
        assertEquals(1, updatedItems.size)
        assertEquals("Item should still be named milk", "Milk", updatedItems[0].name)
    }

    @Test
    fun deleteItem_removesItemFromGetAllItems() = runTest {
        dao.insertItem(GroceryItem(name = "Milk"))
        dao.insertItem(GroceryItem(name = "Cheese"))

        val items = dao.getAllItems().first()
        assertEquals("There should be two items to begin with", 2, items.size)
        dao.deleteItem(items[0])

        val deletedItems = dao.getAllItems().first()
        assertEquals("There should be one item", 1, deletedItems.size)
        assertEquals("The item should be named Cheese", "Cheese", deletedItems[0].name)
    }

    @Test
    fun deletingNonexistentItem_removesNothing() = runTest {
        dao.insertItem(GroceryItem(name = "Milk"))
        dao.insertItem(GroceryItem(name = "Cheese"))

        val items = dao.getAllItems().first()
        assertEquals("There should be two items to begin with", 2, items.size)
        dao.deleteItem(GroceryItem(name = "Cake"))

        val deletedItems = dao.getAllItems().first()
        assertEquals("There should be two items still", 2, deletedItems.size)
        assertEquals("The first item should be named Milk", "Milk", deletedItems[0].name)
        assertEquals("The second item should be named Cheese", "Cheese", deletedItems[1].name)
    }

    @Test
    fun setChecked_changesItemToChecked() = runTest {
        dao.insertItem(GroceryItem(name = "Milk"))

        val items = dao.getAllItems().first()
        dao.setChecked(items[0].id, true)

        val updatedItems = dao.getAllItems().first()
        assertEquals("Item should be checked", true, updatedItems[0].isChecked)
    }

    @Test
    fun setCheckedAndUnchecked_changesItemToUnChecked() = runTest {
        dao.insertItem(GroceryItem(name = "Milk"))

        val items = dao.getAllItems().first()
        dao.setChecked(items[0].id, true)

        val updatedItems = dao.getAllItems().first()
        assertEquals("Item should be checked", true, updatedItems[0].isChecked)

        dao.setChecked(items[0].id, false)
        val finalItems = dao.getAllItems().first()
        assertEquals("Item should be unchecked", false, finalItems[0].isChecked)
    }

    @Test
    fun updatePositions_changesOrderButNotOtherFields() = runTest {
        val milkId = dao.insertItem(GroceryItem(name = "Milk", isChecked = true, position = 0)).toInt()
        val eggsId = dao.insertItem(GroceryItem(name = "Eggs", position = 1)).toInt()

        dao.updatePositions(
            listOf(
                GroceryItem(id = milkId, name = "Old name", isChecked = false, position = 1),
                GroceryItem(id = eggsId, name = "Eggs", position = 0)
            )
        )

        assertEquals(
            listOf(
                GroceryItem(id = eggsId, name = "Eggs", position = 0),
                GroceryItem(id = milkId, name = "Milk", isChecked = true, position = 1)
            ),
            dao.getAllItems().first()
        )
    }

    @Test
    fun updatePositionsWithMissingItem_throwsAndChangesNothing() = runTest {
        val milkId = dao.insertItem(GroceryItem(name = "Milk", position = 0)).toInt()

        val result = runCatching {
            dao.updatePositions(
                listOf(
                    GroceryItem(id = milkId, name = "Milk", position = 5),
                    GroceryItem(id = milkId + 1, name = "Deleted", position = 6)
                )
            )
        }

        assertTrue(result.exceptionOrNull() is ItemNotFoundException)
        assertEquals("Position should be rolled back", 0, dao.getAllItems().first()[0].position)
    }
}
