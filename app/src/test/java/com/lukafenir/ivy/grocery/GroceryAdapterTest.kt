package com.lukafenir.ivy.grocery

import android.app.Application
import android.graphics.Paint
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView
import com.lukafenir.ivy.R
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// Test uses a plain Application so it doesn't depend on Firebase
@Config(sdk = [34], application = Application::class)
class GroceryAdapterTest {

    // groceryCard gets its theme from the main app and crashes without it.
    // The Activity would usually provide it. We add it ourselves here instead.
    private val themedContext = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_InventoryAssistant)
    private val container = FrameLayout(themedContext)

    private val milk = GroceryItem(id = 1, name = "Milk")
    private val checkedMilk = milk.copy(isChecked = true)
    private val bread = GroceryItem(id = 2, name = "Bread")

    private val onCheckedChanged = mockk<(GroceryItem, Boolean) -> Unit>(relaxed = true)
    private val onLongClick = mockk<(GroceryItem) -> Unit>(relaxed = true)
    private val onDeleteItem = mockk<(GroceryItem) -> Unit>(relaxed = true)

    private fun createAdapter() = GroceryAdapter(onCheckedChanged, onLongClick, onDeleteItem)

    /** Set the items in the list. This is only data: no rows exist yet. */
    private fun setListItems(adapter: GroceryAdapter, vararg items: GroceryItem) {
        adapter.submitList(items.toList())
        // Run any waiting main-thread work, so the list is definitely there before we bind
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Create one row on screen that isn't showing any item yet. */
    private fun createEmptyRow(adapter: GroceryAdapter): GroceryAdapter.ViewHolder =
        adapter.onCreateViewHolder(container, 0)

    /** Create one row showing the only item in the list. */
    private fun bindSingleItem(adapter: GroceryAdapter, item: GroceryItem): GroceryAdapter.ViewHolder {
        setListItems(adapter, item)
        val holder = createEmptyRow(adapter)
        adapter.onBindViewHolder(holder, 0)
        return holder
    }

    private fun isCrossedOut(holder: GroceryAdapter.ViewHolder) =
        holder.groceryName.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG != 0

    /** Alpha is how solid a view looks: 1 is fully solid, 0 is invisible. */
    private fun isFaded(holder: GroceryAdapter.ViewHolder) = holder.groceryCard.alpha < 1f

    // --- Row content ---

    @Test
    fun `binding a row shows the item name`() {
        val holder = bindSingleItem(createAdapter(), milk)

        assertEquals("Milk", holder.groceryName.text.toString())
    }

    @Test
    fun `binding a checked item crosses out and fades the row`() {
        val holder = bindSingleItem(createAdapter(), checkedMilk)

        assertTrue(isCrossedOut(holder))
        assertEquals(0.5f, holder.groceryCard.alpha, 0f)
        assertTrue(holder.groceryCheckBox.isChecked)
    }

    @Test
    fun `binding an unchecked item shows it plain`() {
        val holder = bindSingleItem(createAdapter(), milk)

        assertFalse(isCrossedOut(holder))
        assertFalse(isFaded(holder))
        assertFalse(holder.groceryCheckBox.isChecked)
    }

    // --- Reused rows ---
    // When you scroll, RecyclerView reuses a row that left the screen to show a different item.
    // These tests copy that by binding two items, one after the other, to the same row.

    @Test
    fun `reusing a checked row for an unchecked item clears the checked style`() {
        val adapter = createAdapter()
        setListItems(adapter, checkedMilk, bread)
        val reusedRow = createEmptyRow(adapter)

        adapter.onBindViewHolder(reusedRow, 0) // shows checkedMilk
        assertTrue(isCrossedOut(reusedRow))
        assertTrue(isFaded(reusedRow))
        assertTrue(reusedRow.groceryCheckBox.isChecked)

        adapter.onBindViewHolder(reusedRow, 1) // now shows bread instead

        assertFalse(isCrossedOut(reusedRow))
        assertFalse(isFaded(reusedRow))
        assertFalse(reusedRow.groceryCheckBox.isChecked)
    }

    @Test
    fun `reusing a row for another item does not invoke onCheckedChanged`() {
        val adapter = createAdapter()
        setListItems(adapter, checkedMilk, bread)
        val reusedRow = createEmptyRow(adapter)

        adapter.onBindViewHolder(reusedRow, 0) // shows checkedMilk
        assertTrue(reusedRow.groceryCheckBox.isChecked)

        adapter.onBindViewHolder(reusedRow, 1) // now shows bread instead
        assertFalse(reusedRow.groceryCheckBox.isChecked)

        // The adapter unticked the box, not the user, so the app shouldn't be told
        verify(exactly = 0) { onCheckedChanged(any(), any()) }
    }

    @Test
    fun `long click on a reused row invokes onLongClick with the item it shows now`() {
        val adapter = createAdapter()
        setListItems(adapter, milk, bread)
        val reusedRow = createEmptyRow(adapter)

        adapter.onBindViewHolder(reusedRow, 0) // shows milk
        adapter.onBindViewHolder(reusedRow, 1) // now shows bread instead
        reusedRow.groceryCard.performLongClick()

        verify { onLongClick(bread) }
        verify(exactly = 0) { onLongClick(milk) }
    }

    // --- Normal mode ---

    @Test
    fun `normal mode shows the checkbox and hides the delete button`() {
        val holder = bindSingleItem(createAdapter(), milk)

        assertEquals(View.VISIBLE, holder.groceryCheckBox.visibility)
        assertEquals(View.GONE, holder.groceryDeleteButton.visibility)
    }

    @Test
    fun `clicking the checkbox invokes onCheckedChanged with the item and new state`() {
        val adapter = createAdapter()

        val holder = bindSingleItem(adapter, milk)
        holder.groceryCheckBox.performClick()

        verify { onCheckedChanged(milk, true) }
    }

    @Test
    fun `long click in normal mode invokes onLongClick with that item`() {
        val adapter = createAdapter()

        val holder = bindSingleItem(adapter, milk)
        holder.groceryCard.performLongClick()

        verify { onLongClick(milk) }
    }

    // --- Management mode ---

    @Test
    fun `management mode hides the checkbox and shows the delete button`() {
        val adapter = createAdapter()
        adapter.setManagementMode(true)

        val holder = bindSingleItem(adapter, milk)

        assertEquals(View.INVISIBLE, holder.groceryCheckBox.visibility)
        assertEquals(View.VISIBLE, holder.groceryDeleteButton.visibility)
    }

    @Test
    fun `clicking delete in management mode invokes onDeleteItem with that item`() {
        val adapter = createAdapter()
        adapter.setManagementMode(true)

        val holder = bindSingleItem(adapter, milk)
        holder.groceryDeleteButton.performClick()

        verify { onDeleteItem(milk) }
    }

    @Test
    fun `clicking delete on a reused row invokes onDeleteItem with the item it shows now`() {
        val adapter = createAdapter()
        adapter.setManagementMode(true)
        setListItems(adapter, milk, bread)
        val reusedRow = createEmptyRow(adapter)

        adapter.onBindViewHolder(reusedRow, 0) // shows milk
        adapter.onBindViewHolder(reusedRow, 1) // now shows bread instead
        reusedRow.groceryDeleteButton.performClick()

        verify { onDeleteItem(bread) }
        verify(exactly = 0) { onDeleteItem(milk) }
    }

    @Test
    fun `clicking delete when not in management mode does not invoke onDeleteItem`() {
        val adapter = createAdapter()
        adapter.setManagementMode(true)
        val holder = bindSingleItem(adapter, milk)

        adapter.setManagementMode(false)
        adapter.onBindViewHolder(holder, 0) // redraw the row in normal mode
        holder.groceryDeleteButton.performClick()

        verify(exactly = 0) { onDeleteItem(any()) }
    }

    @Test
    fun `checked items still show as crossed out and faded in management mode`() {
        val adapter = createAdapter()
        val holder = bindSingleItem(adapter, checkedMilk)
        assertTrue(isCrossedOut(holder))
        assertTrue(isFaded(holder))

        adapter.setManagementMode(true)

        assertTrue(isCrossedOut(holder))
        assertTrue(isFaded(holder))
    }

    @Test
    fun `checkbox does not invoke onCheckedChanged after switching to management mode`() {
        val adapter = createAdapter()
        val holder = bindSingleItem(adapter, milk)

        adapter.setManagementMode(true)
        adapter.onBindViewHolder(holder, 0)
        holder.groceryCheckBox.performClick()

        verify(exactly = 0) { onCheckedChanged(any(), any()) }
    }

    @Test
    fun `leaving management mode restores the checkbox and hides the delete button`() {
        val adapter = createAdapter()
        adapter.setManagementMode(true)
        val holder = bindSingleItem(adapter, milk)

        adapter.setManagementMode(false)
        adapter.onBindViewHolder(holder, 0)

        assertEquals(View.VISIBLE, holder.groceryCheckBox.visibility)
        assertEquals(View.GONE, holder.groceryDeleteButton.visibility)
    }

    @Test
    fun `leaving management mode restores the clickability of the checkbox`() {
        val adapter = createAdapter()
        adapter.setManagementMode(true)
        val holder = bindSingleItem(adapter, milk)

        adapter.setManagementMode(false)
        adapter.onBindViewHolder(holder, 0)

        holder.groceryCheckBox.performClick()

        verify { onCheckedChanged(milk, true) }
    }

    @Test
    fun `long click in management mode invokes onLongClick with that item`() {
        val adapter = createAdapter()
        adapter.setManagementMode(true)

        val holder = bindSingleItem(adapter, milk)

        holder.groceryCard.performLongClick()

        verify { onLongClick(milk) }
    }

    @Test
    fun `setManagementMode tells the list to redraw`() {
        val listObserver = mockk<RecyclerView.AdapterDataObserver>(relaxed = true)
        val adapter = createAdapter()
        adapter.registerAdapterDataObserver(listObserver)

        adapter.setManagementMode(true)

        verify(exactly = 1) { listObserver.onChanged() }
    }
}
