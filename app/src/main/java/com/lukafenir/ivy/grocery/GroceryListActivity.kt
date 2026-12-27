package com.lukafenir.ivy.grocery

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.getSystemService
import androidx.appcompat.app.AppCompatDelegate
import androidx.activity.OnBackPressedCallback
import androidx.activity.addCallback
import androidx.activity.viewModels
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import com.lukafenir.ivy.databinding.ActivityGroceryListBinding
import com.lukafenir.ivy.home.MainActivity
import com.lukafenir.ivy.settings.SettingsActivity
import kotlinx.coroutines.launch

class GroceryListActivity : AppCompatActivity() {

    private val viewModel: GroceryViewModel by viewModels {
        val local = RoomGroceryRepository(GroceryDatabase.getDatabase(this).groceryDao())
        val remote = FirestoreGroceryRepository()
        GroceryViewModelFactory(SyncedGroceryRepository(local, remote))
    }
    private lateinit var adapter: GroceryAdapter
    private lateinit var itemTouchHelper: ItemTouchHelper

    private lateinit var binding: ActivityGroceryListBinding

    private lateinit var exitManagementModeOnBackPressed: OnBackPressedCallback

    companion object {
        private const val PREFS_NAME = "theme_prefs"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val THEME_LIGHT = 0
        private const val THEME_DARK = 1
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        applySavedTheme()
        super.onCreate(savedInstanceState)
        binding = ActivityGroceryListBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupNavigation()
        setupRecyclerView()
        setupManagementMode()
        setupCancelEditOnKeyboardClose()
        setupAddItem()
        disableTransition()
    }

    override fun finish() {
        super.finish()
        disableTransition()
    }

    private fun setupNavigation() {
        binding.navigationBar.homeButton.setOnClickListener {
            val intent = Intent(this, MainActivity::class.java)
            startActivity(intent)
        }

        binding.navigationBar.settingsButton.setOnClickListener {
            val intent = Intent(this, SettingsActivity::class.java)
            startActivity(intent)
        }

        binding.navigationBar.listButton.isEnabled = false
    }

    private fun setupRecyclerView() {
        adapter = GroceryAdapter(
            onCheckedChanged = { item, isChecked -> viewModel.setChecked(item.id, isChecked) },
            onStartEdit = { item, unsavedName -> viewModel.startEditing(item, unsavedName) },
            onDeleteItem = { item -> viewModel.deleteItem(item) },
            onSaveEdit = { item, newName ->
                viewModel.renameItem(item.id, newName)
                hideKeyboard()
            },
            onStartDrag = { holder, unsavedName ->
                if (viewModel.editingItemId.value != null) {
                    // Save first: closing the keyboard cancels an edit that is still open
                    viewModel.finishEditing(unsavedName)
                    hideKeyboard()
                }
                itemTouchHelper.startDrag(holder)
            },
            onReorder = { orderedIds -> viewModel.reorderItems(orderedIds) }
        )
        itemTouchHelper = ItemTouchHelper(GroceryDragCallback(adapter))
        itemTouchHelper.attachToRecyclerView(binding.groceryRecyclerView)
        binding.groceryRecyclerView.layoutManager = LinearLayoutManager(this)
        binding.groceryRecyclerView.adapter = adapter

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.allItems.collect { items ->
                    adapter.showItems(items)
                }
            }
        }
    }

    private fun setupManagementMode() {
        binding.manageButton.setOnClickListener {
            viewModel.enterManagementMode()
        }

        binding.exitManagementButton.setOnClickListener {
            viewModel.exitManagementMode()
        }

        exitManagementModeOnBackPressed = onBackPressedDispatcher.addCallback(this, enabled = false) {
            // Reached mid-edit only when no keyboard is showing (e.g. a hardware keyboard)
            if (viewModel.editingItemId.value != null) {
                viewModel.cancelEditing()
            } else {
                viewModel.exitManagementMode()
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.isInManagementMode.collect { isInManagementMode ->
                    // Close the add-item keyboard, unless entering via an edit (which opens its own)
                    if (isInManagementMode && viewModel.editingItemId.value == null) {
                        binding.itemNameInput.clearFocus()
                        hideKeyboard()
                    }
                    binding.normalHeader.visibility = if (isInManagementMode) View.GONE else View.VISIBLE
                    binding.managementBar.visibility = if (isInManagementMode) View.VISIBLE else View.GONE
                    adapter.setManagementMode(isInManagementMode)
                    exitManagementModeOnBackPressed.isEnabled = isInManagementMode
                }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.editingItemId.collect { editingItemId ->
                    adapter.setEditingItem(editingItemId)
                }
            }
        }
    }

    /**
     * Cancels the edit when the user closes the keyboard. The keyboard consumes that Back press,
     * so the back callback never sees it; watching the keyboard's visibility also covers its
     * own close button.
     */
    private fun setupCancelEditOnKeyboardClose() {
        var wasKeyboardVisible = false
        // On the decor view because AppCompat consumes the insets before they reach binding.root
        ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { view, insets ->
            val isKeyboardVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
            // Without window focus the user is switching apps, which shouldn't lose the edit
            if (wasKeyboardVisible && !isKeyboardVisible && hasWindowFocus()) {
                viewModel.cancelEditing()
            }
            wasKeyboardVisible = isKeyboardVisible
            // Setting a listener replaces the default handling, so pass the insets on
            ViewCompat.onApplyWindowInsets(view, insets)
        }
    }

    private fun setupAddItem() {
        binding.addButton.setOnClickListener {
            val name = binding.itemNameInput.text.toString().trim()
            if(name.isNotBlank()) {
                viewModel.addItem(name)
                binding.itemNameInput.text.clear()
            }
        }
    }

    private fun hideKeyboard() {
        getSystemService<InputMethodManager>()?.hideSoftInputFromWindow(binding.root.windowToken, 0)
        // Clear focus so it doesn't jump to another EditText (e.g. itemNameInput)
        currentFocus?.clearFocus()
    }

    private fun disableTransition() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    private fun applySavedTheme() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedTheme = prefs.getInt(KEY_THEME_MODE, THEME_LIGHT)

        when (savedTheme) {
            THEME_LIGHT -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            THEME_DARK -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        }
    }
}
