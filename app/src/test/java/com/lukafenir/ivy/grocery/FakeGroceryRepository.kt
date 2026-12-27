package com.lukafenir.ivy.grocery

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine

class FakeGroceryRepository : GroceryRepository {

    private val items = mutableListOf<GroceryItem>()
    private val itemsFlow = MutableStateFlow<List<GroceryItem>>(emptyList())
    private var nextId = 1
    var shouldHangOnDelete = false

    var deleteCallCount = 0
    var shouldThrowOnUpdate = false
    var updateCallCount = 0
    var shouldThrowOnUpdatePositions = false
    val updatePositionsCalls = mutableListOf<List<GroceryItem>>()

    override val allItems: Flow<List<GroceryItem>> = itemsFlow

    override suspend fun insert(item: GroceryItem): Long {
        val assignedId = nextId++
        items.add(item.copy(id = assignedId))
        emitItems()
        return assignedId.toLong()
    }

    override suspend fun update(item: GroceryItem) {
        updateCallCount++
        if (shouldThrowOnUpdate) throw ItemNotFoundException(item.id)
        val index = items.indexOfFirst { it.id == item.id }
        if (index != -1) {
            items[index] = item
            emitItems()
        }
    }

    override suspend fun delete(item: GroceryItem) {
        deleteCallCount++
        if (shouldHangOnDelete) suspendCancellableCoroutine<Unit> { /* never resumes */ }
        items.removeAll { it.id == item.id }
        emitItems()
    }

    override suspend fun setChecked(id: Int, isChecked: Boolean) {
        val index = items.indexOfFirst { it.id == id }
        if (index != -1) {
            items[index] = items[index].copy(isChecked = isChecked)
            emitItems()
        }
    }

    override suspend fun updatePositions(items: List<GroceryItem>) {
        updatePositionsCalls.add(items)
        if (shouldThrowOnUpdatePositions) throw ItemNotFoundException(items.first().id)
        items.forEach { moved ->
            val index = this.items.indexOfFirst { it.id == moved.id }
            if (index != -1) this.items[index] = this.items[index].copy(position = moved.position)
        }
        emitItems()
    }

    private fun emitItems() {
        itemsFlow.value = items.sortedWith(compareBy({ it.position }, { it.id }))
    }
}
