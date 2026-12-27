package com.lukafenir.ivy.grocery

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class FirestoreGroceryRepository(private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
    ) : GroceryRepository {

    private val listId = "home-list"

    private val itemsCollection
        get() = firestore.collection("lists").document(listId).collection("items")

    override val allItems: Flow<List<GroceryItem>> = callbackFlow {
    }

    override suspend fun insert(item: GroceryItem) : Long {
        itemsCollection.document(item.id.toString()).set(item.toMap()).await()
        return item.id.toLong()
    }

    override suspend fun update(item: GroceryItem) {
        itemsCollection.document(item.id.toString()).set(item.toMap()).await()
    }

    override suspend fun delete(item: GroceryItem) {
        itemsCollection.document(item.id.toString()).delete().await()
    }

    override suspend fun setChecked(id: Int, isChecked: Boolean) {
        itemsCollection.document(id.toString()).update(mapOf("isChecked" to isChecked)).await()
    }

    override suspend fun updatePositions(items: List<GroceryItem>) {
        // set(), like update(): one missing document would make a whole batch of update() calls fail
        val batch = firestore.batch()
        items.forEach { batch.set(itemsCollection.document(it.id.toString()), it.toMap()) }
        batch.commit().await()
    }

    private fun GroceryItem.toMap() = mapOf(
        "name" to name,
        "isChecked" to isChecked,
        "position" to position
    )

}