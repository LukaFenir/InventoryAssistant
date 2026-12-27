package com.lukafenir.ivy.grocery

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import org.junit.jupiter.params.provider.ValueSource

@OptIn(ExperimentalCoroutinesApi::class)
class GroceryViewModelTest {

    private lateinit var repository: FakeGroceryRepository
    private lateinit var viewModel: GroceryViewModel
    private val testDispatcher = UnconfinedTestDispatcher()

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        repository = FakeGroceryRepository()
        viewModel = GroceryViewModel(repository)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    @DisplayName("WHEN viewModel initialised THEN allItems is empty")
    fun viewModelInitialised_allItemsIsEmpty() = runTest {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }

        val items = viewModel.allItems.value
        assertEquals(0, items.size, "Should be zero items")

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN addItem called THEN inserts item into repository")
    fun addItem_insertsItemIntoRepository() = runTest {
        // Start a subscriber so WhileSubscribed activates the upstream Flow
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }

        viewModel.addItem("Milk")

        val items = viewModel.allItems.value
        assertEquals(1, items.size, "Should be one item")
        assertEquals("Milk", items[0].name, "The item's name should be Milk")
        assertEquals(false, items[0].isChecked, "The item should be unchecked")

        collectJob.cancel()
    }

    @Test
    @DisplayName("GIVEN positions with gaps WHEN addItem called THEN item is positioned after the last one")
    fun addItem_positionsItemLast() = runTest {
        repository.insert(GroceryItem(name = "Milk", position = 2))
        repository.insert(GroceryItem(name = "Eggs", position = 7))

        // No subscriber, so allItems.value is still empty, as it is just after launch
        viewModel.addItem("Bread")

        assertEquals(8, repository.allItems.first().single { it.name == "Bread" }.position)
    }

    @ParameterizedTest
    @ValueSource(strings = ["", " ", "\t", "\n"])
    @DisplayName("WHEN addItem called with empty string THEN doesn't insert into repository")
    fun addItemWithEmptyString_doesNotInsertItemIntoRepository(emptyString: String) = runTest {
        // Start a subscriber so WhileSubscribed activates the upstream Flow
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }

        viewModel.addItem(emptyString)

        val items = viewModel.allItems.value
        assertEquals(0, items.size, "Should be no items")

        collectJob.cancel()
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @MethodSource("whitespaceArguments")
    @DisplayName("WHEN addItem called with whitespace THEN insert into repository stripped of whitespace")
    fun addItemWithTrailingWhitespace_insertsIntoRepositoryStrippedOfWhitespace(withWhitespace: String, expected: String) = runTest {
        // Start a subscriber so WhileSubscribed activates the upstream Flow
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }

        viewModel.addItem(withWhitespace)

        val items = viewModel.allItems.value
        assertEquals(1, items.size, "Should be one item")
        assertEquals(expected, items[0].name, "Item name should be stripped of whitespace")

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN renameItem called THEN updates item in repository")
    fun renameItem_updatesItemInRepository() = runTest {
        // Start a subscriber so WhileSubscribed activates the upstream Flow
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        viewModel.addItem("Milk")

        viewModel.renameItem(1, "Cheese")

        val items = viewModel.allItems.value
        assertEquals(1, items.size, "Should be one item after rename")
        assertEquals("Cheese", items[0].name, "The item's name should be Cheese")
        assertEquals(false, items[0].isChecked, "The item should be unchecked")

        collectJob.cancel()
    }

    @ParameterizedTest
    @ValueSource(strings = ["", " ", "\t", "\n"])
    @DisplayName("WHEN renameItem called with empty string THEN doesn't update item in repository")
    fun renameItemWithEmptyString_doesNotUpdateItemInRepository(emptyString: String) = runTest {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        viewModel.addItem("Milk")

        viewModel.renameItem(1, emptyString)

        val items = viewModel.allItems.value
        assertEquals(1, items.size, "Should still be one item")
        assertEquals("Milk", items[0].name, "The item should keep its old name")
        assertEquals(0, repository.updateCallCount, "Repository update should not be called")

        collectJob.cancel()
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @MethodSource("whitespaceArguments")
    @DisplayName("WHEN renameItem called with whitespace THEN updates repository stripped of whitespace")
    fun renameItemWithWhitespace_updatesRepositoryStrippedOfWhitespace(withWhitespace: String, expected: String) = runTest {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        viewModel.addItem("Bread")

        viewModel.renameItem(1, withWhitespace)

        val items = viewModel.allItems.value
        assertEquals(1, items.size, "Should be one item")
        assertEquals(expected, items[0].name, "Item name should be stripped of whitespace")

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN renameItem called on checked item THEN item stays checked")
    fun renameItemOnCheckedItem_keepsItemChecked() = runTest {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        viewModel.addItem("Milk")
        viewModel.setChecked(1, true)

        viewModel.renameItem(1, "Cheese")

        val items = viewModel.allItems.value
        assertEquals("Cheese", items[0].name, "The item's name should be Cheese")
        assertEquals(true, items[0].isChecked, "The item should still be checked")

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN renameItem called THEN editingItemId is cleared")
    fun renameItem_clearsEditingItemId() = runTest {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        viewModel.addItem("Milk")
        viewModel.startEditing(viewModel.allItems.value[0])

        viewModel.renameItem(1, "Cheese")

        assertEquals(null, viewModel.editingItemId.value, "Editing should have ended")

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN renameItem called with empty string THEN editingItemId is cleared")
    fun renameItemWithEmptyString_clearsEditingItemId() = runTest {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        viewModel.addItem("Milk")
        viewModel.startEditing(viewModel.allItems.value[0])

        viewModel.renameItem(1, "  ")

        assertEquals(null, viewModel.editingItemId.value, "Editing should have been cancelled")

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN renameItem called with unchanged name THEN doesn't update item in repository")
    fun renameItemWithSameName_doesNotUpdateItemInRepository() = runTest {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        viewModel.addItem("Milk")

        viewModel.renameItem(1, " Milk ")

        assertEquals("Milk", viewModel.allItems.value[0].name, "The item should keep its name")
        assertEquals(0, repository.updateCallCount, "Repository update should not be called")

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN renameItem called on id that doesn't exist THEN no item is changed")
    fun renameItemOnNonexistentId_noItemIsChanged() = runTest {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        viewModel.addItem("Milk")

        viewModel.renameItem(77, "Cheese")

        val items = viewModel.allItems.value
        assertEquals(1, items.size, "Should still be one item")
        assertEquals("Milk", items[0].name, "The item should keep its name")
        assertEquals(0, repository.updateCallCount, "Repository update should not be called")

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN repository throws on rename THEN doesn't crash AND editingItemId is cleared")
    fun renameItemRepositoryThrows_doesNotCrashAndClearsEditingItemId() = runTest {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        viewModel.addItem("Milk")
        viewModel.startEditing(viewModel.allItems.value[0])
        repository.shouldThrowOnUpdate = true

        // An uncaught exception here would fail the test
        viewModel.renameItem(1, "Cheese")
        advanceUntilIdle()

        assertEquals(1, repository.updateCallCount, "Repository update should have been attempted")
        assertEquals("Milk", viewModel.allItems.value[0].name, "The item should keep its name")
        assertEquals(null, viewModel.editingItemId.value, "Editing should have ended")

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN startEditing called THEN editingItemId is set")
    fun startEditing_setsEditingItemId() {
        viewModel.startEditing(GroceryItem(5, "Milk"))
        assertEquals(5, viewModel.editingItemId.value)
    }

    @Test
    @DisplayName("WHEN startEditing called outside management mode THEN enters management mode")
    fun startEditingOutsideManagementMode_entersManagementMode() {
        viewModel.startEditing(GroceryItem(5, "Milk"))
        assertTrue(viewModel.isInManagementMode.value)
        assertEquals(5, viewModel.editingItemId.value)
    }

    @Test
    @DisplayName("WHEN startEditing called outside management mode AND management mode exited THEN both are cleared")
    fun startEditingThenExitManagementMode_clearsModeAndEditingItemId() {
        viewModel.startEditing(GroceryItem(5, "Milk"))
        viewModel.exitManagementMode()
        assertFalse(viewModel.isInManagementMode.value)
        assertEquals(null, viewModel.editingItemId.value)
    }

    @Test
    @DisplayName("WHEN editing AND management mode exited THEN editingItemId is cleared")
    fun startEditingThenExitManagementMode_clearsEditingItemId() {
        viewModel.enterManagementMode()
        viewModel.startEditing(GroceryItem(5, "Milk"))
        viewModel.exitManagementMode()
        assertEquals(null, viewModel.editingItemId.value)
    }

    @Test
    @DisplayName("WHEN cancelEditing called THEN editingItemId is cleared AND stays in management mode")
    fun cancelEditing_clearsEditingItemIdAndStaysInManagementMode() {
        viewModel.startEditing(GroceryItem(5, "Milk"))

        viewModel.cancelEditing()

        assertEquals(null, viewModel.editingItemId.value, "Editing should have ended")
        assertTrue(viewModel.isInManagementMode.value, "Should still be in management mode")
    }

    @Test
    @DisplayName("WHEN cancelEditing called THEN doesn't update item in repository")
    fun cancelEditing_doesNotUpdateItemInRepository() = runTest {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        viewModel.addItem("Milk")
        viewModel.startEditing(viewModel.allItems.value[0])

        viewModel.cancelEditing()

        assertEquals("Milk", viewModel.allItems.value[0].name, "The item should keep its name")
        assertEquals(0, repository.updateCallCount, "Repository update should not be called")

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN startEditing called on another item THEN unsaved name is saved AND edit moves")
    fun startEditingAnotherItem_savesUnsavedNameAndMovesEdit() = runTest {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        viewModel.addItem("Milk")
        viewModel.addItem("Eggs")
        viewModel.startEditing(viewModel.allItems.value[0])

        viewModel.startEditing(viewModel.allItems.value[1], unsavedName = "Cheese")
        advanceUntilIdle()

        assertEquals("Cheese", viewModel.allItems.value[0].name, "The first item's name should be Cheese")
        assertEquals("Eggs", viewModel.allItems.value[1].name, "The second item should keep its name")
        assertEquals(1, repository.updateCallCount, "Repository update should be called 1 times")
        assertEquals(2, viewModel.editingItemId.value, "Item 2 should be being edited")
        assertTrue(viewModel.isInManagementMode.value, "Should still be in management mode")

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN startEditing called on another item with blank unsaved name THEN name is kept AND edit moves")
    fun startEditingAnotherItemWithBlankName_keepsNameAndMovesEdit() = runTest {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        viewModel.addItem("Milk")
        viewModel.addItem("Eggs")
        viewModel.startEditing(viewModel.allItems.value[0])

        viewModel.startEditing(viewModel.allItems.value[1], unsavedName = "  ")
        advanceUntilIdle()

        assertEquals("Milk", viewModel.allItems.value[0].name, "The first item's name should be Milk")
        assertEquals("Eggs", viewModel.allItems.value[1].name, "The second item should keep its name")
        assertEquals(0, repository.updateCallCount, "Repository update should be called 0 times")
        assertEquals(2, viewModel.editingItemId.value, "Item 2 should be being edited")
        assertTrue(viewModel.isInManagementMode.value, "Should still be in management mode")

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN startEditing called on another item with unchanged name THEN doesn't update item in repository")
    fun startEditingAnotherItemWithSameName_doesNotUpdateItemInRepository() = runTest {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        viewModel.addItem("Milk")
        viewModel.addItem("Eggs")
        viewModel.startEditing(viewModel.allItems.value[0])

        viewModel.startEditing(viewModel.allItems.value[1], unsavedName = "Milk")
        advanceUntilIdle()

        assertEquals("Milk", viewModel.allItems.value[0].name, "The first item's name should be Milk")
        assertEquals("Eggs", viewModel.allItems.value[1].name, "The second item should keep its name")
        assertEquals(0, repository.updateCallCount, "Repository update should be called 0 times")
        assertEquals(2, viewModel.editingItemId.value, "Item 2 should be being edited")
        assertTrue(viewModel.isInManagementMode.value, "Should still be in management mode")

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN startEditing called on the item being edited THEN nothing is saved AND edit continues")
    fun startEditingSameItem_doesNotSaveAndKeepsEditing() = runTest {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        viewModel.addItem("Milk")
        viewModel.addItem("Eggs")
        viewModel.startEditing(viewModel.allItems.value[0])

        viewModel.startEditing(viewModel.allItems.value[0], unsavedName = "Cheese")
        advanceUntilIdle()

        assertEquals("Milk", viewModel.allItems.value[0].name, "The first item's name should be Milk")
        assertEquals("Eggs", viewModel.allItems.value[1].name, "The second item should keep its name")
        assertEquals(0, repository.updateCallCount, "Repository update should be called 0 times")
        assertEquals(1, viewModel.editingItemId.value, "Item 1 should be being edited")
        assertTrue(viewModel.isInManagementMode.value, "Should still be in management mode")

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN repository throws while moving the edit THEN doesn't crash AND edit moves")
    fun startEditingAnotherItemRepositoryThrows_doesNotCrashAndMovesEdit() = runTest {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        viewModel.addItem("Milk")
        viewModel.addItem("Eggs")
        viewModel.startEditing(viewModel.allItems.value[0])
        repository.shouldThrowOnUpdate = true

        viewModel.startEditing(viewModel.allItems.value[1], unsavedName = "Cheese")
        advanceUntilIdle()

        assertEquals("Milk", viewModel.allItems.value[0].name, "The first item's name should be Milk")
        assertEquals("Eggs", viewModel.allItems.value[1].name, "The second item should keep its name")
        assertEquals(1, repository.updateCallCount, "Repository update should be called 1 times")
        assertEquals(2, viewModel.editingItemId.value, "Item 2 should be being edited")
        assertTrue(viewModel.isInManagementMode.value, "Should still be in management mode")

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN finishEditing called THEN name is saved AND editing ends in management mode")
    fun finishEditing_savesNameAndEndsEditing() = runTest {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        viewModel.addItem("Milk")
        viewModel.startEditing(viewModel.allItems.value[0])

        viewModel.finishEditing("Cheese")

        assertEquals("Cheese", viewModel.allItems.value[0].name)
        assertEquals(null, viewModel.editingItemId.value, "Editing should have ended")
        assertTrue(viewModel.isInManagementMode.value, "Should still be in management mode")

        collectJob.cancel()
    }

    @Test
    @DisplayName("GIVEN nothing is being edited WHEN finishEditing called THEN nothing is saved")
    fun finishEditingWhenNotEditing_savesNothing() = runTest {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        viewModel.addItem("Milk")

        viewModel.finishEditing("Cheese")

        assertEquals(0, repository.updateCallCount, "Repository update should not be called")

        collectJob.cancel()
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @MethodSource("reorderArguments")
    @DisplayName("WHEN reorderItems called THEN items are in the new order")
    fun reorderItems_changesOrder(orderedIds: List<Int>, expectedNames: List<String>) = runTest {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        listOf("Milk", "Eggs", "Bread").forEach { viewModel.addItem(it) }

        viewModel.reorderItems(orderedIds)

        assertEquals(expectedNames, viewModel.allItems.value.map { it.name })

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN reorderItems called THEN only moved items are written AND they keep name and isChecked")
    fun reorderItems_writesOnlyMovedItems() = runTest {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        listOf("Milk", "Eggs", "Bread").forEach { viewModel.addItem(it) }
        viewModel.setChecked(3, true)

        viewModel.reorderItems(listOf(1, 3, 2))

        assertEquals(
            listOf(
                listOf(
                    GroceryItem(id = 3, name = "Bread", isChecked = true, position = 1),
                    GroceryItem(id = 2, name = "Eggs", position = 2)
                )
            ),
            repository.updatePositionsCalls
        )

        collectJob.cancel()
    }

    @Test
    @DisplayName("GIVEN positions with gaps WHEN reorderItems called with the same order THEN nothing is written")
    fun reorderItemsWithSameOrder_writesNothing() = runTest {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        listOf("Milk", "Eggs", "Bread").forEach { viewModel.addItem(it) }
        viewModel.deleteItem(viewModel.allItems.value[1])

        viewModel.reorderItems(listOf(1, 3))

        assertTrue(repository.updatePositionsCalls.isEmpty())

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN repository throws on reorder THEN doesn't crash AND order is kept")
    fun reorderItemsRepositoryThrows_doesNotCrash() = runTest {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        listOf("Milk", "Eggs").forEach { viewModel.addItem(it) }
        repository.shouldThrowOnUpdatePositions = true

        // An uncaught exception here would fail the test
        viewModel.reorderItems(listOf(2, 1))
        advanceUntilIdle()

        assertEquals(1, repository.updatePositionsCalls.size, "Reorder should have been attempted")
        assertEquals(listOf("Milk", "Eggs"), viewModel.allItems.value.map { it.name })

        collectJob.cancel()
    }

    companion object {
        @JvmStatic
        fun reorderArguments() = listOf(
            // Moved down, moved up
            Arguments.of(listOf(2, 3, 1), listOf("Eggs", "Bread", "Milk")),
            Arguments.of(listOf(3, 1, 2), listOf("Bread", "Milk", "Eggs")),
            // An id that no longer exists is ignored
            Arguments.of(listOf(3, 77, 2, 1), listOf("Bread", "Eggs", "Milk")),
            // An item the caller didn't know about goes last
            Arguments.of(listOf(3, 1), listOf("Bread", "Milk", "Eggs")),
        )

        @JvmStatic
        fun whitespaceArguments() = listOf(
            Arguments.of(" Milk", "Milk"),
            Arguments.of(" Cheese  ", "Cheese"),
            Arguments.of(" Banana ", "Banana"),
            Arguments.of("Cake            ", "Cake"),
        )
    }

    @Test
    @DisplayName("WHEN setChecked called THEN item is checked")
    fun setChecked_updatesItemInRepositoryToChecked() = runTest {
        // Start a subscriber so WhileSubscribed activates the upstream Flow
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }

        viewModel.addItem("Milk")

        viewModel.setChecked(viewModel.allItems.value[0].id, true)

        val items = viewModel.allItems.value
        assertEquals(1, items.size, "Should be one item")
        assertEquals(true, items[0].isChecked, "The item should be checked")

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN setChecked called on checked item THEN item is unchecked")
    fun setCheckedOnAlreadyChecked_updatesItemInRepositoryToUnchecked() = runTest {
        // Start a subscriber so WhileSubscribed activates the upstream Flow
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }

        viewModel.addItem("Milk")
        viewModel.setChecked(viewModel.allItems.value[0].id, true)

        viewModel.setChecked(viewModel.allItems.value[0].id, false)

        val items = viewModel.allItems.value
        assertEquals(1, items.size, "Should be one item")
        assertEquals(false, items[0].isChecked, "The item should be unchecked")

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN management mode entered THEN isInManagementMode is true")
    fun enterManagementMode_setsIsInManagementModeTrue() {
        viewModel.enterManagementMode()
        assertTrue(viewModel.isInManagementMode.value)
    }

    @Test
    @DisplayName("WHEN management mode is entered AND exited THEN isInManagementMode is false")
    fun enterThenExitManagementMode_setsIsInManagementModeFalse() {
        viewModel.enterManagementMode()
        viewModel.exitManagementMode()
        assertFalse(viewModel.isInManagementMode.value)
    }

    @Test
    @DisplayName("WHEN management mode exited THEN isInManagementMode is false")
    fun exitManagementMode_setsIsInManagementModeFalse() {
        viewModel.exitManagementMode()
        assertFalse(viewModel.isInManagementMode.value)
    }

    @Test
    @DisplayName("WHEN deleteItem called THEN item is deleted from repository")
    fun deleteItem_deletesItemFromRepository() = runTest {
        val collectJob = setupDeleteTests()

        viewModel.deleteItem(viewModel.allItems.value[2])

        val items = viewModel.allItems.value
        assertEquals(2, items.size, "Should be two items left after delete")
        assertEquals("Milk", items[0].name, "Should be left with Milk")
        assertEquals("Cheese", items[1].name, "Should be left with Cheese")

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN deleteItem called on all items THEN all items are deleted from repository")
    fun deleteItemOnAllItems_deletesAllItemFromRepository() = runTest {
        val collectJob = setupDeleteTests()

        //Delete the first item in the list 3 times
        viewModel.deleteItem(viewModel.allItems.value[0])
        viewModel.deleteItem(viewModel.allItems.value[0])
        viewModel.deleteItem(viewModel.allItems.value[0])

        assertEquals(0, viewModel.allItems.value.size, "Should be no items left after multiple deletes")

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN deleteItem called twice on same id THEN item is deleted once")
    fun deleteItemTwiceOnSameId_deletesItemOnce() = runTest {
        val collectJob = setupDeleteTests()

        var item = viewModel.allItems.value[0]
        viewModel.deleteItem(item)
        viewModel.deleteItem(item)

        assertEquals(2, viewModel.allItems.value.size, "Should still be 2 items after deleting same item twice")

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN deleteItem called on id that doesn't exist THEN no item is deleted")
    fun deleteItemOnNonexistentId_noItemIsDeleted() = runTest {
        val collectJob = setupDeleteTests()

        var nonexistentItem = GroceryItem(77, "Non-Existent Item")
        viewModel.deleteItem(nonexistentItem)

        assertEquals(3, viewModel.allItems.value.size, "Should still be 3 items after deleting an item that doesn't exist")

        collectJob.cancel()
    }

    @Test
    @DisplayName("WHEN deleteItem called on multiple items THEN deletes are initiated concurrently")
    fun deleteItem_multipleCallsInitiatedConcurrently() = runTest {
        val collectJob = setupDeleteTests()
        repository.shouldHangOnDelete = true
        val firstItem = viewModel.allItems.value[0]
        val secondItem = viewModel.allItems.value[2]

        viewModel.deleteItem(firstItem)
        viewModel.deleteItem(secondItem)
        advanceUntilIdle()

        assertEquals(2, repository.deleteCallCount, "Expected two calls to delete even though they hang")
        collectJob.cancel()
    }

    private fun CoroutineScope.setupDeleteTests(): Job {
        val collectJob = launch(testDispatcher) { viewModel.allItems.collect {} }
        viewModel.addItem("Milk")
        viewModel.addItem("Cheese")
        viewModel.addItem("Banana")
        assertEquals(3, viewModel.allItems.value.size, "Should be three items")
        return collectJob
    }
}
