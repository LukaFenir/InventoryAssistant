package com.lukafenir.ivy.grocery

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GroceryMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        GroceryDatabase::class.java
    )

    @Test
    fun migrate1To2_keepsItemsAndTheirOrder() {
        helper.createDatabase(TEST_DB, 1).apply {
            execSQL("INSERT INTO grocery_items (id, name, isChecked) VALUES (5, 'Bread', 0)")
            execSQL("INSERT INTO grocery_items (id, name, isChecked) VALUES (2, 'Milk', 1)")
            close()
        }

        // Also checks that the migrated table matches the version 2 schema
        val db = helper.runMigrationsAndValidate(TEST_DB, 2, true, GroceryDatabase.MIGRATION_1_2)

        val items = mutableListOf<GroceryItem>()
        db.query("SELECT id, name, isChecked, position FROM grocery_items ORDER BY position, id").use {
            while (it.moveToNext()) {
                items += GroceryItem(it.getInt(0), it.getString(1), it.getInt(2) == 1, it.getInt(3))
            }
        }
        assertEquals(
            listOf(
                GroceryItem(id = 2, name = "Milk", isChecked = true, position = 2),
                GroceryItem(id = 5, name = "Bread", isChecked = false, position = 5)
            ),
            items
        )
    }

    private companion object {
        const val TEST_DB = "migration-test"
    }
}
