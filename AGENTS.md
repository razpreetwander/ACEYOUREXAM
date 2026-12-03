# Project Engineering Rules (Read Before Editing)

0. **Strict Surgical Scope (Zero Unrequested Changes):**
   - ONLY touch the exact bug, function, or feature the user explicitly asked you to work on.
   - NEVER modify, refactor, rename, delete, or alter any unrelated function, screen, or working subsystem. Keep existing working code 100% untouched.

1. **Strict Modular Architecture:**
   - NEVER add new screens, dialogs, managers, or large feature blocks into monolithic files (`AppRepository.kt`, `MockTestScreen.kt`, `FriendsScreen.kt`, `MainActivity.kt`).
   - Every new feature, dialog, or data manager MUST live in its own focused `.kt` file (target <= 500 lines) in the appropriate package (`com.example.data.*`, `com.example.ui.components.*`, `com.example.ui.screens.*`), and only be wired with a minimal call from the parent file.
   - When modifying an existing giant file, prefer extracting the touched section into a new modular file rather than growing the monolith.

2. **Git Branch Safety:**
   - NEVER commit or push directly to `main`. Always work on `testing` or a feature branch until the user explicitly approves merging to `main`.

3. **Firebase Spark (Free Plan) Rules:**
   - NEVER attach full-collection `addSnapshotListener`s at app startup or run `.get()` across the entire `users` collection.
   - Store and read student profile/access data under `users/{uid}` only (do not duplicate to `students` or `user_access_control`).
   - Use `app_directory` as the primary folder source, and lazy-load `questionsData` cache-first (`Source.CACHE` -> `Source.SERVER`) via `FolderStructureSyncService.fetchTestDocCacheFirst()`.

4. **Preserve Working Subsystems:**
   - Keep `StreakRepository.kt` streak calculation logic isolated and intact.
   - Keep `showCalculator` per-test configurable and `resolveSupportedLanguages()` verified against actual question text.
