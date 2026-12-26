# Ideas

## Architecture
- Dependency injection (Hilt or Koin) — right now dependencies are manually constructed. DI would make the app more testable and is a natural next step.
    - The factory pisses me off. Would Hilt be better?
    - **Pre-requisite for guaranteed deletes** — injecting repositories into a WorkManager `Worker` is awkward without Hilt; you'd have to resolve dependencies manually inside `doWork()`.
- Guaranteed remote writes (deletes and updates) — currently Firestore writes are fire-and-forget after the local write. If the app is force-killed while offline, Firestore's queued write may be lost. 
  WorkManager would persist the delete job across process death and retry with backoff until the server acknowledges. This is where architecture gets genuinely hard — conflict resolution in particular (e.g. item deleted locally but modified remotely before the delete syncs). 
  **Pre-requisite: Hilt DI migration** (see above).
- Reading from Firestore — once other devices' changes are pulled into Room, `FirestoreGroceryRepository.update()` using `set()` will overwrite every field, so an edit could undo a tick made on another device. At that point consider field-level `update()` calls (like `setChecked`) or a conflict strategy.
- Multiple lists — e.g. separate lists for different shops or weeks. Introduces relational data (one-to-many) in Room and more complex state management.
- Home screen widget — a quick-glance shopping list widget. Widgets have their own lifecycle and data access patterns, quite different from Activities.
- Multi-module project — splitting into :app, :data, :grocery, :settings modules. Enforces boundaries at the build level rather than just by convention.
- Undo/redo — undoing a checked-off or deleted item. Interesting state management challenge (command pattern or snackbar-based approach).

## Next

- Finish editing item names (#2) — see `CLAUDE.md` for the remaining steps
- Sync data between devices
- Reordering items — the 6-dot handles already show in management mode but do nothing yet. The plan:
    - Dragging a handle reorders the list (`ItemTouchHelper`, started by touching the handle, not by long-click, which means rename).
    - The order is saved: a position column on `GroceryItem`, `ORDER BY` in the DAO, and a Room migration that keeps existing items (the database is still version 1, so this is its first migration).
    - The order syncs to Firestore, local first like every other write.
    - Give the handle an accessible label and a non-drag way to move items (it is hidden from screen readers until it works).
