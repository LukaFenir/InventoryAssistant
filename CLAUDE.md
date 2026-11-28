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

Iteration roadmap (from `ARCHITECTURE_EVOLUTION.md`):
1. ✅ Offline-first with Room
2. 🔄 Firebase sync (in progress)
3. Custom REST API + polling + FCM
4. WebSocket for instant sync
5. Multiple lists

---

## Implemented features

- Management mode (long-click or manage button) with per-item delete — `onDeleteItem` wired to `viewModel.deleteItem(item)`
- Checkbox toggling — `setChecked()` works end-to-end (local + remote) via `SyncedGroceryRepository`

## In-progress work: editing an item's name (#2, branch `edit_items`)

**Done:**
- Long-clicking an item's name in management mode swaps the `TextView` for an inline `EditText` (`groceryNameEdit`) pre-filled with the name. Driven by `GroceryViewModel.editingItemId` / `startEditing(item)`; `exitManagementMode()` clears it.
- Repository layer: `update()` is implemented and tested in Room, Firestore and Synced repositories (see sync rules above). `GroceryDao.updateItem` returns the number of rows updated.

**Next steps (UI and ViewModel — nothing saves an edit yet):**
1. ViewModel save method (e.g. `saveEdit(item, newName)`): trim, ignore blank names (like `addItem`), call `repository.update(item.copy(name = ...))`, clear `editingItemId`.
   - Must catch exceptions (`ItemNotFoundException`, and Firestore errors that aren't retried) — nothing in the ViewModel catches repository exceptions yet, so an uncaught one would crash the app.
2. `GroceryAdapter`: add an `onSaveEdit` callback and a `setOnEditorActionListener` for `IME_ACTION_DONE` on `groceryNameEdit` (layout already sets `imeOptions="actionDone"`). Wire it in `GroceryListActivity`, hide the keyboard after saving.
3. Unit tests in `GroceryViewModelTest`: name saved, blank ignored, editing state cleared, repository exception doesn't crash.

**Keyboard behaviour to fix (found in UI testing):**
- **Keyboard should open when editing starts.** Long-clicking an item in management mode shows the `EditText`, but it isn't focused, so there's no cursor or keyboard until the user taps it. Fix in the editing branch of `GroceryAdapter.onBindViewHolder`: `groceryNameEdit.post { requestFocus(); setSelection(text.length); InputMethodManager.showSoftInput(...) }`.
- **Keyboard should close when entering management mode.** If the keyboard is still open from adding an item (`itemNameInput`) and the user enters management mode (long-click or manage button), it stays open. Fix in `GroceryListActivity`'s `isInManagementMode` collector: when it becomes `true`, clear focus from `itemNameInput` and call `InputMethodManager.hideSoftInputFromWindow(...)`.

**To decide / watch out for:**
- Unsaved edits are currently discarded on Back / X / long-clicking another item — decide if that's wanted.
- `onBindViewHolder` calls `setText(item.name)` on every bind and `setEditingItem` uses `notifyDataSetChanged()`, so a list emission while typing would reset the text. Consider `notifyItemChanged` for just the affected rows.
### Known bugs

- **Offline delete lost on app close** — if the user deletes an item while offline then force-kills the app, Firestore's queued write is not guaranteed to flush when back online. Fix requires WorkManager (see `docs/IDEAS.md` — Guaranteed remote writes). The same applies to updates.

### Tests
- Unit tests (`src/test`, JUnit 5 + MockK) are preferred. Firestore is mocked, so tests verify the calls made (document ID + data), not stored state — don't "insert first" to set up an update/delete test.
- `GroceryDaoTest` (`src/androidTest`) is the exception: it checks real Room behaviour, e.g. `updateItem` returns 0 for a missing item. Needs an emulator/device.
- Running Gradle from a terminal needs `JAVA_HOME` set to Android Studio's bundled JDK (`C:\Program Files\Android\Android Studio\jbr`).
