package com.example.data

/**
 * Central configuration switches for AceYourExam v1 Local-First 100K+ Architecture.
 *
 * When [OFFLINE_CATALOG_ONLY] is true:
 * - Zero Firestore reads/writes for folder hierarchy, tests, questions, notices, banners, videos,
 *   student directory syncs, resume metadata polls, or user_attempts leaderboard scans.
 * - All exams, subjects, school classes (6-12), skills, college degrees, tests, and JSON notes
 *   are decrypted lazily from GZIP+AES-256-GCM encrypted `.bin` assets bundled inside `assets/vault/`.
 * - Firebase Auth handles Google Sign-In only (zero Firestore profile collection scans).
 * - Google Play Billing handles digital purchases; Supabase handles daily 11:59 PM batch
 *   leaderboard snapshots and ephemeral self-destructing peer chat.
 */
object LocalModeConfig {
    /** Master switch for bundled encrypted local catalog & test/note content (v1 0-read mode). */
    const val OFFLINE_CATALOG_ONLY: Boolean = true

    /** Disables startup/login/logout/resume Firestore collection reads & writes in v1. */
    const val DISABLE_FIRESTORE_CATALOG_AND_AUTH_READS: Boolean = true

    /** Routes leaderboard & peer chat through Supabase instead of Firestore full-collection scans. */
    const val USE_SUPABASE_LEADERBOARD_AND_CHAT: Boolean = true

    /** Enables Supabase ephemeral peer chat UI in FriendsScreen (graceful setup notice if keys absent). */
    const val ENABLE_SUPABASE_EPHEMERAL_CHAT: Boolean = true

    /** Relative APK asset folder storing encrypted `.bin` files. */
    const val LOCAL_VAULT_ASSET_DIR: String = "vault"

    /** Encrypted catalog index path inside APK assets. */
    const val CATALOG_INDEX_ASSET: String = "vault/catalog_index.bin"

    /** Category identifier stored in [com.example.ui.screens.TestItem.type] for JSON->PDF notes. */
    const val NOTE_TYPE: String = "Study Notes"

    /** Prefix for node/item IDs belonging to bundled JSON notes. */
    const val NOTE_ID_PREFIX: String = "note_"
}
