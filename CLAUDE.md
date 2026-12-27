# Inventory Assistant ("Ivy") — Claude Context

## Project overview

Android grocery list / home inventory app. Kotlin, MVVM, Room DB, Firestore sync. Built as a hands-on Android learning project.

**3 screens:** Home (hub), Grocery List (main feature), Settings (light/dark theme toggle).

## Architecture

Repository pattern — `GroceryRepository` interface with three implementations:
- `RoomGroceryRepository` — local SQLite via Room/DAO (source of truth)
- `FirestoreGroceryRepository` — remote Firestore (secondary, write-only for now)
- `SyncedGroceryRepository` — wraps both, fans out every operation to local first then remote. The ViewModel uses this one. `allItems` Flow comes only from local.

**Sync rules (keep these when changing repositories):**
- Room is the source of truth; Firestore is a copy of it.
- Local is always written before remote. If local throws, remote is not called. Every `SyncedGroceryRepository` operation is tested for this (`coVerifyOrder` on success, `coVerify(exactly = 0)` on local failure).
- `RoomGroceryRepository.update()` throws `ItemNotFoundException` when the DAO updates 0 rows, so a missing local item never reaches Firestore (prevents bringing back deleted items).
- `FirestoreGroceryRepository.update()` deliberately uses `set()` (upsert), not `update()`. If the remote insert never arrived, the document is recreated from local rather than failing with `NOT_FOUND`. It looks identical to `insert()` on purpose — don't "fix" it.
- `updatePositions()` writes only the position in Room, all or nothing: a missing item throws `ItemNotFoundException` and rolls back. In Firestore it is one batch of `set()` calls, for the same reason as `update()`.
- Changing an entity needs a new database version and a `Migration`. Commit the schema it generates in `app/schemas`.

Iteration roadmap (from `ARCHITECTURE_EVOLUTION.md`):
1. ✅ Offline-first with Room
2. 🔄 Firebase sync (in progress)
3. Custom REST API + polling + FCM
4. WebSocket for instant sync
5. Multiple lists

---

## Implemented features

- Management mode (manage button, or long-clicking an item to edit it) with per-item delete — `onDeleteItem` wired to `viewModel.deleteItem(item)`
- Checkbox toggling — `setChecked()` works end-to-end (local + remote) via `SyncedGroceryRepository`
- Each item is a rounded `MaterialCardView`. Checked items are crossed out and faded (except while being edited). The alpha is set on the card, not `itemView`, because RecyclerView's item animator resets `itemView` alpha to 1.
- Inline rename (#2):
  - Long-clicking **anywhere on an item's row** (in or out of management mode) calls `startEditing(item)`, which sets `editingItemId` and enters management mode (id first, so the management-mode collector knows an edit is starting). The `EditText` is focused and the keyboard opens.
  - While an item is being edited, a **single tap** (or long-click) on another row saves the typed name and moves the edit there. `startEditing(item, unsavedName)` does both, going straight from one id to the next so the keyboard stays open. With no edit in progress, a tap does nothing.
  - The checkbox and delete button keep their own touch handling. The manage button is the only way into management mode without starting an edit.
  - Done/Enter calls `renameItem(id, newName)`: it clears `editingItemId` immediately, trims, cancels on a blank or unchanged name, looks the item up by id (keeps the latest `isChecked`), and catches and logs repository errors.
  - The adapter only sets up the `EditText` when editing starts (`ViewHolder.editingBoundId`), and `setEditingItem` rebinds just the affected rows, so a list emission while typing keeps the text. The typed text is also kept in the adapter (`editingText`), so it survives the row being recycled.
  - Closing the keyboard (Back or its own close button) calls `cancelEditing()`: the typed text is discarded and the list stays in management mode. The keyboard consumes that Back press, so `GroceryListActivity` watches keyboard visibility through window insets instead. Switching apps doesn't cancel the edit.
  - Entering management mode without an edit closes the add-item keyboard.
- Reordering (#16):
  - Touching the 6-dot handle (management mode only) starts the drag, via `ItemTouchHelper` and `GroceryDragCallback`. Long-click still means rename, so the handle consumes its touches.
  - `GroceryItem.position` holds the order (`ORDER BY position, id`). Positions can have gaps; new items get the highest + 1.
  - Nothing is saved until the drop, which calls `reorderItems(orderedIds)`. It renumbers from 0 and writes only the items that moved.
  - During a drag the adapter keeps `dragOrder`, so a list emission (e.g. a rename being saved) doesn't undo the drag. Always give the adapter lists through `showItems()`, not `submitList()`.
  - Rows are rebound with a payload so they keep their ViewHolder; replacing it mid-drag would break the drag.
  - Starting a drag while editing saves the typed name (`finishEditing`), before the keyboard closes and cancels the edit.
  - Screen readers get "Move up" / "Move down" actions on the handle.

**To decide:** unsaved edits are also discarded on X. Decide if that's wanted (discarding on Back is, and moving to another item saves).

### Known bugs

- **Offline delete lost on app close** — if the user deletes an item while offline then force-kills the app, Firestore's queued write is not guaranteed to flush when back online. Fix requires WorkManager (see `docs/IDEAS.md` — Guaranteed remote writes). The same applies to updates.

### Tests
- Unit tests (`src/test`, JUnit 5 + MockK) are preferred. Firestore is mocked, so tests verify the calls made (document ID + data), not stored state — don't "insert first" to set up an update/delete test.
- `GroceryDaoTest` (`src/androidTest`) is the exception: it checks real Room behaviour, e.g. `updateItem` returns 0 for a missing item. Needs an emulator/device. So is `GroceryMigrationTest`, which checks that migrations keep existing data.
- **`connectedDebugAndroidTest` uninstalls the app, deleting its local list, from every connected device.** Unplug real phones first, or set `ANDROID_SERIAL` to an emulator.
- Running Gradle from a terminal needs `JAVA_HOME` set to Android Studio's bundled JDK (`C:\Program Files\Android\Android Studio\jbr`).
