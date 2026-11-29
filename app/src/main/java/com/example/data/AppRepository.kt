package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.util.NotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

fun DocumentSnapshot.getSafeTimestamp(fieldName: String): Long {
    return try {
        val raw = get(fieldName)
        when (raw) {
            is Timestamp -> raw.toDate().time
            is Number -> raw.toLong()
            is String -> raw.trim().toLongOrNull() ?: 0L
            is Date -> raw.time
            else -> 0L
        }
    } catch (_: Throwable) {
        0L
    }
}

class AppRepository(private val context: Context) {
    val db: com.google.firebase.firestore.FirebaseFirestore by lazy {
        try {
            val dbId = context.applicationContext.getString(com.example.R.string.firestore_database_id)
            if (dbId.isNotBlank() && dbId != "(default)") {
                com.google.firebase.firestore.FirebaseFirestore.getInstance(dbId)
            } else {
                com.google.firebase.firestore.FirebaseFirestore.getInstance()
            }
        } catch (_: Throwable) {
            com.google.firebase.firestore.FirebaseFirestore.getInstance()
        }
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences("ace_your_exam_prefs", Context.MODE_PRIVATE)

    private val repoScope = CoroutineScope(Dispatchers.Default + kotlinx.coroutines.SupervisorJob())

    // User Profile & Authentication State
    private val _accessControlState = MutableStateFlow(AccessControlState())
    val accessControlState: StateFlow<AccessControlState> = _accessControlState.asStateFlow()

    private val accessControlListeners = mutableMapOf<String, com.google.firebase.firestore.ListenerRegistration>()
    private val accessControlSnapshots = java.util.concurrent.ConcurrentHashMap<String, DocumentSnapshot>()
    private var activeMonitoredEmailKey: String = ""
    private var activeMonitoredUid: String = ""

    private val _isGuestMode = MutableStateFlow(
        run {
            com.example.util.GoogleAuthHelper.initSession(context)
            prefs.getBoolean("is_guest_mode", !com.example.util.GoogleAuthHelper.isLoggedIn)
        }
    )
    val isGuestMode: StateFlow<Boolean> = _isGuestMode.asStateFlow()

    fun setIsGuestMode(isGuest: Boolean) {
        _isGuestMode.value = isGuest
        prefs.edit().putBoolean("is_guest_mode", isGuest).apply()
    }

    private val _userName = MutableStateFlow(prefs.getString("user_name", "Student") ?: "Student")
    val userName: StateFlow<String> = _userName.asStateFlow()

    private val _userHandle = MutableStateFlow(prefs.getString("user_handle", "@student_aye") ?: "@student_aye")
    val userHandle: StateFlow<String> = _userHandle.asStateFlow()

    private val _userPhone = MutableStateFlow(prefs.getString("user_phone", "") ?: "")
    val userPhone: StateFlow<String> = _userPhone.asStateFlow()

    private val _isPhoneVerified = MutableStateFlow(prefs.getBoolean("user_phone_verified", false))
    val isPhoneVerified: StateFlow<Boolean> = _isPhoneVerified.asStateFlow()

    fun setUserPhone(phone: String, verified: Boolean = true) {
        val cleanPhone = phone.trim()
        _userPhone.value = cleanPhone
        _isPhoneVerified.value = verified
        prefs.edit()
            .putString("user_phone", cleanPhone)
            .putBoolean("user_phone_verified", verified)
            .apply()
        syncUserDataToFirestore()
    }

    private val _userGoal = MutableStateFlow(prefs.getString("user_goal", "UPSC") ?: "UPSC")
    val userGoal: StateFlow<String> = _userGoal.asStateFlow()

    private val _userMedium = MutableStateFlow(prefs.getString("user_medium", "Hinglish") ?: "Hinglish")
    val userMedium: StateFlow<String> = _userMedium.asStateFlow()

    // Sequential numeric UID starting from 1 (1, 2, 3, ...)
    private val _userDigit = MutableStateFlow(
        prefs.getString("local_user_uid", null)?.toLongOrNull()?.takeIf { it > 0L }
            ?: prefs.getLong("user_digit", 1L).takeIf { it in 1L..999L }
            ?: 1L
    )
    val userDigit: StateFlow<Long> = _userDigit.asStateFlow()

    private fun setSequentialUid(numericId: Long) {
        val safeId = numericId.coerceAtLeast(1L)
        val newUid = safeId.toString()
        val uidChanged = (_userDigit.value != safeId) || (activeStreakUid != newUid)
        _userDigit.value = safeId
        prefs.edit()
            .putString("local_user_uid", newUid)
            .putLong("user_digit", safeId)
            .putBoolean("has_assigned_sequential_uid", true)
            .apply()
        if (uidChanged) {
            reloadScopedStreakForUid(newUid)
            if (!isRestoringUserSession) {
                reloadScopedDiamondsForAccount(uid = newUid, email = resolveCurrentEmailKey("", newUid))
            }
        }
    }

    // Profile Background Theme Color (e.g. 0xFF6366F1, soft purple, coral, pastel teal, mint, etc.)
    private val _userProfileBgColor = MutableStateFlow(
        prefs.getLong("user_profile_bg_color", 0xFFF7F8FAL)
    )
    val userProfileBgColor: StateFlow<Long> = _userProfileBgColor.asStateFlow()

    @Volatile
    private var lastLocalAppearanceMutationMs: Long = 0L

    fun setUserProfileBgColor(colorLong: Long) {
        lastLocalAppearanceMutationMs = System.currentTimeMillis()
        _userProfileBgColor.value = colorLong
        prefs.edit().putLong("user_profile_bg_color", colorLong).apply()
        syncUserDataToFirestore()
    }

    // Background Theme Index (1..6 corresponding to BC 1 to BC 6)
    private val _userBgThemeIndex = MutableStateFlow(
        prefs.getInt("user_bg_theme_index", 1).coerceIn(1, 6)
    )
    val userBgThemeIndex: StateFlow<Int> = _userBgThemeIndex.asStateFlow()

    fun setUserBgThemeIndex(index: Int) {
        lastLocalAppearanceMutationMs = System.currentTimeMillis()
        val safeIndex = index.coerceIn(1, 6)
        _userBgThemeIndex.value = safeIndex
        prefs.edit().putInt("user_bg_theme_index", safeIndex).apply()
        syncUserDataToFirestore()
    }

    // Avatar Crop Mode ("full", "half", "face")
    private val _userAvatarCropMode = MutableStateFlow(
        prefs.getString("user_avatar_crop_mode", "full") ?: "full"
    )
    val userAvatarCropMode: StateFlow<String> = _userAvatarCropMode.asStateFlow()

    fun setUserAvatarCropMode(mode: String) {
        lastLocalAppearanceMutationMs = System.currentTimeMillis()
        val clean = when (mode.lowercase()) {
            "half" -> "half"
            "face" -> "face"
            else -> "full"
        }
        _userAvatarCropMode.value = clean
        prefs.edit().putString("user_avatar_crop_mode", clean).apply()
        syncUserDataToFirestore()
    }

    // Dino Character (1..4, 0 = default bush placeholder)
    private val _userCharId = MutableStateFlow(
        if (!prefs.getBoolean("diamonds_v3_zero_reset_done", false)) 0 else prefs.getInt("user_char_id", 0)
    )
    val userCharId: StateFlow<Int> = _userCharId.asStateFlow()

    // Dino Pose Index (1..4, default 1)
    private val _userPoseIndex = MutableStateFlow(
        prefs.getInt("user_pose_index", 1)
    )
    val userPoseIndex: StateFlow<Int> = _userPoseIndex.asStateFlow()

    // Purchased / Unlocked Dino Characters (1 = Dino Explorer, 2 = Dino Scholar, 3 = Dino Hero, 4 = Dino Champ)
    private val _unlockedDinoCharIds = MutableStateFlow<Set<Int>>(
        if (!prefs.getBoolean("diamonds_v3_zero_reset_done", false)) {
            emptySet()
        } else {
            prefs.getStringSet("unlocked_dino_char_ids", emptySet())
                ?.mapNotNull { it.toIntOrNull() }
                ?.toSet() ?: emptySet()
        }
    )
    val unlockedDinoCharIds: StateFlow<Set<Int>> = _unlockedDinoCharIds.asStateFlow()

    fun isDinoCharacterUnlocked(charId: Int): Boolean {
        return charId in _unlockedDinoCharIds.value
    }

    fun setDinoCharacterAndPose(charId: Int, poseIndex: Int) {
        if (charId > 0 && charId !in _unlockedDinoCharIds.value) {
            return
        }
        lastLocalAppearanceMutationMs = System.currentTimeMillis()
        _userCharId.value = charId
        _userPoseIndex.value = poseIndex
        prefs.edit()
            .putInt("user_char_id", charId)
            .putInt("user_pose_index", poseIndex)
            .apply()
        syncUserDataToFirestore()
    }

    fun setDinoPoseIndex(poseIndex: Int) {
        lastLocalAppearanceMutationMs = System.currentTimeMillis()
        _userPoseIndex.value = poseIndex
        prefs.edit().putInt("user_pose_index", poseIndex).apply()
        syncUserDataToFirestore()
    }

    // User Bio
    private val _userBio = MutableStateFlow(
        prefs.getString("user_bio", "Studying hard for my dream goal 🚀") ?: "Studying hard for my dream goal 🚀"
    )
    val userBio: StateFlow<String> = _userBio.asStateFlow()

    fun setUserBio(bio: String) {
        val clean = bio.trim()
        _userBio.value = clean
        prefs.edit().putString("user_bio", clean).apply()
        syncUserDataToFirestore()
    }

    // User Joined Date (e.g. "10 Sept 2026")
    private val _joinedDate = MutableStateFlow(
        prefs.getString("user_joined_date", null) ?: run {
            val sdf = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH)
            val formatted = sdf.format(Date())
            prefs.edit().putString("user_joined_date", formatted).apply()
            formatted
        }
    )
    val joinedDate: StateFlow<String> = _joinedDate.asStateFlow()

    fun setJoinedDate(dateStr: String) {
        if (dateStr.isNotBlank()) {
            _joinedDate.value = dateStr
            prefs.edit().putString("user_joined_date", dateStr).apply()
            syncUserDataToFirestore()
        }
    }

    // Avatar selection (char_a, char_b, char_c, char_steve, char_alex, char_ninja, char_scholar, char_wizard, char_cat, char_robot, char_custom)
    private val _userAvatarId = MutableStateFlow(
        prefs.getString("user_avatar_id", "char_a") ?: "char_a"
    )
    val userAvatarId: StateFlow<String> = _userAvatarId.asStateFlow()

    private val _userAvatarUrl = MutableStateFlow(
        prefs.getString("user_avatar_url", null)
    )
    val userAvatarUrl: StateFlow<String?> = _userAvatarUrl.asStateFlow()

    fun setUserAvatar(avatarId: String, avatarUrl: String? = null) {
        _userAvatarId.value = avatarId
        _userAvatarUrl.value = avatarUrl
        prefs.edit().putString("user_avatar_id", avatarId)
            .putString("user_avatar_url", avatarUrl)
            .apply()
        syncUserDataToFirestore()
    }

    private val _onboardingCompleted = MutableStateFlow(prefs.getBoolean("onboarding_completed", false))
    val onboardingCompleted: StateFlow<Boolean> = _onboardingCompleted.asStateFlow()

    fun setOnboardingCompleted(completed: Boolean = true) {
        _onboardingCompleted.value = completed
        prefs.edit().putBoolean("onboarding_completed", completed).apply()
    }

    // Synced with onboarding goal selection (Competitive, Skills, School, College)
    private val _selectedGoalCategory = MutableStateFlow(
        try {
            val savedName = prefs.getString("selected_goal_category", MainExamSection.COMPETITIVE.name)
            MainExamSection.valueOf(savedName ?: MainExamSection.COMPETITIVE.name)
        } catch (_: Exception) {
            MainExamSection.COMPETITIVE
        }
    )
    val selectedGoalCategory: StateFlow<MainExamSection> = _selectedGoalCategory.asStateFlow()

    fun setSelectedGoalCategory(section: MainExamSection) {
        _selectedGoalCategory.value = section
        prefs.edit().putString("selected_goal_category", section.name).apply()
        repoScope.launch(Dispatchers.Default) {
            updateActiveExamCategories(_fileSystemNodes.value, section)
        }
    }

    // Selected Widgets on Home Screen (motivation, timer, daily_challenge, rank_history)
    private val _selectedWidgets = MutableStateFlow<Set<String>>(
        prefs.getStringSet("selected_widgets_set", null)
            ?: setOf("motivation", "timer", "daily_challenge", "rank_history")
    )
    val selectedWidgets: StateFlow<Set<String>> = _selectedWidgets.asStateFlow()

    fun setSelectedWidgets(widgets: Set<String>) {
        _selectedWidgets.value = widgets
        prefs.edit().putStringSet("selected_widgets_set", widgets).apply()
    }

    fun toggleWidget(widgetId: String) {
        val current = _selectedWidgets.value.toMutableSet()
        if (current.contains(widgetId)) {
            current.remove(widgetId)
        } else {
            current.add(widgetId)
        }
        setSelectedWidgets(current)
    }

    // Global Selected Language for Mock Tests & Exam Preparation
    private val _selectedLanguage = MutableStateFlow(
        prefs.getString("global_selected_language", "English") ?: "English"
    )
    val selectedLanguage: StateFlow<String> = _selectedLanguage.asStateFlow()

    // Per-Account Streak Isolation Helpers (Duolingo / Snapchat Grade - Zero Multi-Account Leakage)
    fun getStreakKey(base: String, uid: String = getEffectiveUserId()): String = "${uid.trim().ifBlank { "1" }}_$base"
    private fun streakCountKey(uid: String = getEffectiveUserId()): String = "streak_count_${uid.trim().ifBlank { "1" }}"
    private fun streakHighestKey(uid: String = getEffectiveUserId()): String = "streak_highest_${uid.trim().ifBlank { "1" }}"
    private fun streakDatesKey(uid: String = getEffectiveUserId()): String = "streak_dates_${uid.trim().ifBlank { "1" }}"
    private fun streakRestDatesKey(uid: String = getEffectiveUserId()): String = "streak_rest_dates_${uid.trim().ifBlank { "1" }}"
    private fun lastClaimKey(uid: String = getEffectiveUserId()): String = "last_claim_${uid.trim().ifBlank { "1" }}"
    private fun streakProtectorKey(uid: String = getEffectiveUserId()): String = "streak_protector_${uid.trim().ifBlank { "1" }}"

    @Volatile
    private var activeStreakUid: String = getEffectiveUserId()

    private fun readScopedStreakCount(uid: String = getEffectiveUserId()): Int {
        val cleanUid = uid.trim().ifBlank { "1" }
        return prefs.getInt(
            streakCountKey(cleanUid),
            prefs.getInt(getStreakKey("streak_count", cleanUid), 1)
        ).coerceAtLeast(1)
    }

    private fun readScopedHighestStreak(uid: String = getEffectiveUserId()): Int {
        val cleanUid = uid.trim().ifBlank { "1" }
        val current = readScopedStreakCount(cleanUid)
        return maxOf(
            prefs.getInt(
                streakHighestKey(cleanUid),
                prefs.getInt(getStreakKey("streak_highest", cleanUid), current)
            ),
            current
        ).coerceAtLeast(1)
    }

    private fun readScopedProtectorCount(uid: String = getEffectiveUserId()): Int {
        val cleanUid = uid.trim().ifBlank { "1" }
        return prefs.getInt(
            streakProtectorKey(cleanUid),
            prefs.getInt(getStreakKey("streak_protector", cleanUid), 1)
        ).coerceAtLeast(0)
    }

    private fun readScopedStreakDates(uid: String = getEffectiveUserId()): Set<String> {
        val cleanUid = uid.trim().ifBlank { "1" }
        return prefs.getStringSet(streakDatesKey(cleanUid), null)?.toSet()
            ?: prefs.getStringSet(getStreakKey("streak_dates", cleanUid), null)?.toSet()
            ?: emptySet()
    }

    private fun readScopedRestDates(uid: String = getEffectiveUserId()): Set<String> {
        val cleanUid = uid.trim().ifBlank { "1" }
        return prefs.getStringSet(streakRestDatesKey(cleanUid), null)?.toSet()
            ?: prefs.getStringSet(getStreakKey("streak_rest_dates", cleanUid), null)?.toSet()
            ?: emptySet()
    }

    private fun getScopedLastClaimDate(uid: String = getEffectiveUserId()): String? {
        val cleanUid = uid.trim().ifBlank { "1" }
        return prefs.getString(lastClaimKey(cleanUid), null)?.takeIf { it.isNotBlank() }
            ?: prefs.getString(getStreakKey("last_claim", cleanUid), null)?.takeIf { it.isNotBlank() }
    }

    private fun saveScopedStreakState(
        uid: String = getEffectiveUserId(),
        streak: Int = _userStreak.value,
        highest: Int = _highestStreak.value,
        dates: Set<String> = _streakDates.value,
        restDates: Set<String> = _restDates.value,
        lastClaimDate: String? = getScopedLastClaimDate(uid),
        protectors: Int = _streakProtectorCount.value
    ) {
        val cleanUid = uid.trim().ifBlank { "1" }
        val safeStreak = streak.coerceAtLeast(1)
        val safeHighest = maxOf(highest, safeStreak).coerceAtLeast(1)
        val safeProtectors = protectors.coerceAtLeast(0)
        val datesCopy = java.util.HashSet(dates)
        val restCopy = java.util.HashSet(restDates)
        val editor = prefs.edit()
            .putInt(streakCountKey(cleanUid), safeStreak)
            .putInt(getStreakKey("streak_count", cleanUid), safeStreak)
            .putInt(streakHighestKey(cleanUid), safeHighest)
            .putInt(getStreakKey("streak_highest", cleanUid), safeHighest)
            .putInt(streakProtectorKey(cleanUid), safeProtectors)
            .putInt(getStreakKey("streak_protector", cleanUid), safeProtectors)
            .putStringSet(streakDatesKey(cleanUid), datesCopy)
            .putStringSet(getStreakKey("streak_dates", cleanUid), java.util.HashSet(dates))
            .putStringSet(streakRestDatesKey(cleanUid), restCopy)
            .putStringSet(getStreakKey("streak_rest_dates", cleanUid), java.util.HashSet(restDates))
            .putInt("user_streak", safeStreak)
        if (!lastClaimDate.isNullOrBlank()) {
            editor.putString(lastClaimKey(cleanUid), lastClaimDate)
            editor.putString(getStreakKey("last_claim", cleanUid), lastClaimDate)
        }
        editor.apply()
    }

    private fun reloadScopedStreakForUid(uid: String) {
        val cleanUid = uid.trim().ifBlank { "1" }
        activeStreakUid = cleanUid
        val savedStreak = readScopedStreakCount(cleanUid)
        val savedHighest = readScopedHighestStreak(cleanUid)
        val savedProtectors = readScopedProtectorCount(cleanUid)
        val savedDates = readScopedStreakDates(cleanUid)
        val savedRest = readScopedRestDates(cleanUid)

        _userStreak.value = savedStreak
        _highestStreak.value = savedHighest
        _streakProtectorCount.value = savedProtectors
        _streakDates.value = savedDates
        _restDates.value = savedRest
    }

    private val _userStreak = MutableStateFlow(readScopedStreakCount())
    val userStreak: StateFlow<Int> = _userStreak.asStateFlow()

    private val _highestStreak = MutableStateFlow(readScopedHighestStreak())
    val highestStreak: StateFlow<Int> = _highestStreak.asStateFlow()

    private val _streakProtectorCount = MutableStateFlow(readScopedProtectorCount())
    val streakProtectorCount: StateFlow<Int> = _streakProtectorCount.asStateFlow()

    private val _studyMedium = MutableStateFlow(prefs.getString("study_medium", "Hinglish") ?: "Hinglish")
    val studyMedium: StateFlow<String> = _studyMedium.asStateFlow()

    private val _referralCode = MutableStateFlow(prefs.getString("referral_code", "") ?: "")
    val referralCode: StateFlow<String> = _referralCode.asStateFlow()

    fun getOrGenerateReferralCode(): String {
        var code = _referralCode.value
        if (code.isBlank()) {
            val digit = _userDigit.value.toString()
            val randomSuffix = (1000..9999).random()
            code = "AYX-${digit.takeLast(4)}$randomSuffix"
            _referralCode.value = code
            prefs.edit().putString("referral_code", code).apply()
        }
        return code
    }

    fun setStudyMedium(medium: String) {
        _studyMedium.value = medium
        prefs.edit().putString("study_medium", medium).apply()
        syncUserDataToFirestore()
    }

    fun addStreakProtector(count: Int = 1) {
        val uid = getEffectiveUserId()
        val newCount = (_streakProtectorCount.value + count).coerceAtLeast(0)
        _streakProtectorCount.value = newCount
        saveScopedStreakState(uid = uid, protectors = newCount)
        syncUserDataToFirestore()
    }

    fun useStreakProtector(): Boolean {
        val uid = getEffectiveUserId()
        return if (_streakProtectorCount.value > 0) {
            val newCount = (_streakProtectorCount.value - 1).coerceAtLeast(0)
            _streakProtectorCount.value = newCount
            saveScopedStreakState(uid = uid, protectors = newCount)
            syncUserDataToFirestore()
            true
        } else false
    }

    fun redeemReferralCode(inputCode: String, onResult: (Boolean, String) -> Unit) {
        val cleanCode = inputCode.trim().uppercase()
        if (cleanCode.isBlank()) {
            onResult(false, "Please enter a referral code!")
            return
        }
        val myCode = getOrGenerateReferralCode().uppercase()
        if (cleanCode == myCode) {
            onResult(false, "You cannot redeem your own referral code!")
            return
        }
        if (prefs.getBoolean("redeemed_ref_$cleanCode", false)) {
            onResult(false, "You have already redeemed this referral code!")
            return
        }

        repoScope.launch(Dispatchers.IO) {
            try {
                val query = db.collection("users").whereEqualTo("referralCode", cleanCode).get().await()
                if (!query.isEmpty) {
                    val referrerDoc = query.documents.first()
                    val referrerUid = referrerDoc.id
                    val currentProtectors = referrerDoc.getLong("streakProtectorCount")?.toInt() ?: 1
                    
                    // Award 1 Streak Protector to referrer on Firestore
                    db.collection("users").document(referrerUid)
                        .update("streakProtectorCount", currentProtectors + 1)
                }
                
                withContext(Dispatchers.Main) {
                    addStreakProtector(1)
                    prefs.edit().putBoolean("redeemed_ref_$cleanCode", true).apply()
                    onResult(true, "Referral successful! 1 FREE Streak Protector added 🛡️")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    if (cleanCode.startsWith("AYX-") || cleanCode.length >= 4) {
                        addStreakProtector(1)
                        prefs.edit().putBoolean("redeemed_ref_$cleanCode", true).apply()
                        onResult(true, "Referral code applied! 1 FREE Streak Protector added 🛡️")
                    } else {
                        onResult(false, "Invalid referral code! Verification failed.")
                    }
                }
            }
        }
    }

    private val _streakDates = MutableStateFlow<Set<String>>(
        readScopedStreakDates()
    )
    val streakDates: StateFlow<Set<String>> = _streakDates.asStateFlow()

    private val _restDates = MutableStateFlow<Set<String>>(
        readScopedRestDates()
    )
    val restDates: StateFlow<Set<String>> = _restDates.asStateFlow()

    private val _dailyNotes = MutableStateFlow<Map<String, String>>(loadSavedDailyNotes())
    val dailyNotes: StateFlow<Map<String, String>> = _dailyNotes.asStateFlow()

    private val _dailyStudyMinutesMap = MutableStateFlow<Map<String, Int>>(loadSavedDailyStudyMinutes())
    val dailyStudyMinutesMap: StateFlow<Map<String, Int>> = _dailyStudyMinutesMap.asStateFlow()

    private fun loadSavedDailyNotes(): Map<String, String> {
        val json = prefs.getString("user_daily_notes_json", null) ?: return emptyMap()
        return try {
            val map = mutableMapOf<String, String>()
            val obj = org.json.JSONObject(json)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                map[key] = obj.optString(key, "")
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun loadSavedDailyStudyMinutes(): Map<String, Int> {
        val json = prefs.getString("daily_study_mins_map_json", null) ?: return emptyMap()
        return try {
            val map = mutableMapOf<String, Int>()
            val obj = org.json.JSONObject(json)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                map[key] = obj.optInt(key, 0)
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun calculateDaysDifference(startDateStr: String, endDateStr: String): Long {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val start = sdf.parse(startDateStr) ?: return 1L
            val end = sdf.parse(endDateStr) ?: return 1L
            val diff = end.time - start.time
            (diff / (1000 * 60 * 60 * 24)).coerceAtLeast(0L)
        } catch (_: Exception) {
            1L
        }
    }

    /**
     * Duolingo/Snapchat Daily Continuity Rules:
     * - If the previous active date was yesterday (1 day difference, or intermediate day is already a rest/claimed date) -> continuous (increment by 1).
     * - If 1 day was missed (2 days difference) -> check if user has `streakProtectorCount > 0`.
     *   If yes, consume 1 protector (Duolingo streak freeze / Snapchat restore), preserve the streak, and mark the missed date as a rest date.
     * - If more than 1 day was missed without protectors -> return false (reset streak to 1, while preserving `highestStreak` permanently).
     */
    private fun isStreakContinuousBetween(
        lastDateStr: String,
        todayDateStr: String,
        consumeProtectorsIfNeeded: Boolean = false
    ): Boolean {
        return try {
            if (lastDateStr == todayDateStr) return true
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val lastDate = sdf.parse(lastDateStr) ?: return false
            val todayDate = sdf.parse(todayDateStr) ?: return false
            if (!todayDate.after(lastDate)) return true

            val cal = Calendar.getInstance().apply { time = lastDate }
            val endCal = Calendar.getInstance().apply { time = todayDate }
            cal.add(Calendar.DAY_OF_YEAR, 1)

            var totalDaysBetween = 0
            var unexcusedMissedDays = 0
            val unexcusedDates = mutableListOf<String>()

            while (cal.before(endCal)) {
                totalDaysBetween++
                if (totalDaysBetween > 14) return false
                val missedDateStr = sdf.format(cal.time)
                val isRest = _restDates.value.contains(missedDateStr)
                val isClaimed = _streakDates.value.contains(missedDateStr)
                if (!isRest && !isClaimed) {
                    unexcusedMissedDays++
                    unexcusedDates.add(missedDateStr)
                }
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }

            // Yesterday was active (0 missed days between lastDateStr and todayDateStr)
            if (unexcusedMissedDays == 0) {
                return true
            }

            // 1 day missed (2 days difference) or missed days covered by available Streak Protectors
            val protectorsNeeded = unexcusedMissedDays
            val availableProtectors = _streakProtectorCount.value
            if (protectorsNeeded == 1 && availableProtectors > 0) {
                if (consumeProtectorsIfNeeded) {
                    val uid = getEffectiveUserId()
                    val remaining = (availableProtectors - 1).coerceAtLeast(0)
                    _streakProtectorCount.value = remaining
                    val updatedRest = _restDates.value.toMutableSet()
                    unexcusedDates.forEach { updatedRest.add(it) }
                    _restDates.value = updatedRest
                    saveScopedStreakState(
                        uid = uid,
                        restDates = updatedRest,
                        protectors = remaining
                    )
                }
                return true
            } else if (protectorsNeeded > 1 && availableProtectors >= protectorsNeeded) {
                if (consumeProtectorsIfNeeded) {
                    val uid = getEffectiveUserId()
                    val remaining = (availableProtectors - protectorsNeeded).coerceAtLeast(0)
                    _streakProtectorCount.value = remaining
                    val updatedRest = _restDates.value.toMutableSet()
                    unexcusedDates.take(protectorsNeeded).forEach { updatedRest.add(it) }
                    _restDates.value = updatedRest
                    saveScopedStreakState(
                        uid = uid,
                        restDates = updatedRest,
                        protectors = remaining
                    )
                }
                return true
            }

            false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Recomputes the active unbroken streak count from `datesSet` and `restSet` so
     * local scoped SharedPreferences and Firestore stay 100% synchronized.
     */
    private fun computeActiveStreakFromDates(datesSet: Set<String>, restSet: Set<String>): Int {
        if (datesSet.isEmpty()) return 1
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val sortedDates = datesSet.mapNotNull { dStr ->
                try { sdf.parse(dStr)?.let { dStr to it } } catch (_: Exception) { null }
            }.sortedBy { it.second.time }

            if (sortedDates.isEmpty()) return 1

            var activeStreak = 1
            var peakStreak = 1

            for (i in 1 until sortedDates.size) {
                val prevStr = sortedDates[i - 1].first
                val currStr = sortedDates[i].first
                if (prevStr == currStr) continue

                if (isStreakContinuousBetween(prevStr, currStr, consumeProtectorsIfNeeded = false)) {
                    activeStreak++
                } else {
                    activeStreak = 1
                }
                if (activeStreak > peakStreak) {
                    peakStreak = activeStreak
                }
            }

            val latestClaimStr = sortedDates.last().first
            val todayStr = sdf.format(Date())
            if (latestClaimStr != todayStr && !isStreakContinuousBetween(latestClaimStr, todayStr, consumeProtectorsIfNeeded = false)) {
                return 1
            }

            activeStreak.coerceAtLeast(1)
        } catch (_: Exception) {
            _userStreak.value.coerceAtLeast(1)
        }
    }

    fun checkAndEvaluateStreak() {
        try {
            val uid = getEffectiveUserId()
            if (activeStreakUid != uid) {
                reloadScopedStreakForUid(uid)
            }
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val lastClaim = getScopedLastClaimDate(uid)
                ?: _streakDates.value.maxOrNull()
            if (lastClaim != null && lastClaim != today) {
                if (!isStreakContinuousBetween(lastClaim, today, consumeProtectorsIfNeeded = true)) {
                    val prev = _userStreak.value
                    val preservedHighest = maxOf(_highestStreak.value, prev).coerceAtLeast(1)
                    _highestStreak.value = preservedHighest
                    _userStreak.value = 1
                    saveScopedStreakState(
                        uid = uid,
                        streak = 1,
                        highest = preservedHighest
                    )
                }
            }
        } catch (_: Exception) {}
    }

    fun ensureHistoricalStreakDatesForHighest() {
        // Keep only genuine user-claimed streak dates; never inject synthetic past dates.
    }

    fun recordDailyLogin() {
        val uid = getEffectiveUserId()
        if (activeStreakUid != uid) {
            reloadScopedStreakForUid(uid)
        }
        checkAndEvaluateStreak()
        claimDailyStreak()
    }

    fun isTodayStreakClaimed(): Boolean {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return _streakDates.value.contains(today)
    }

    fun isDateStreakClaimed(date: String): Boolean {
        return _streakDates.value.contains(date)
    }

    fun isDateRestDay(date: String): Boolean {
        return _restDates.value.contains(date)
    }

    fun getRemainingGraceDaysInWeek(): Int {
        return _streakProtectorCount.value.coerceIn(0, 2)
    }

    fun toggleRestDay(date: String): Boolean {
        val uid = getEffectiveUserId()
        val current = _restDates.value.toMutableSet()
        val isRest = if (current.contains(date)) {
            current.remove(date)
            false
        } else {
            current.add(date)
            true
        }
        _restDates.value = current
        saveScopedStreakState(uid = uid, restDates = current)
        syncUserDataToFirestore()
        syncDailyRecordToFirestore(date)
        return isRest
    }

    fun getDailyNote(date: String): String {
        return _dailyNotes.value[date].orEmpty()
    }

    fun saveDailyNote(date: String, note: String) {
        val current = _dailyNotes.value.toMutableMap()
        if (note.isBlank()) {
            current.remove(date)
        } else {
            current[date] = note.trim()
        }
        _dailyNotes.value = current
        try {
            val obj = org.json.JSONObject()
            current.forEach { (k, v) -> obj.put(k, v) }
            prefs.edit().putString("user_daily_notes_json", obj.toString()).apply()
        } catch (_: Exception) {}
        syncUserDataToFirestore()
        syncDailyRecordToFirestore(date)
    }

    fun getDailyStudyMinutes(date: String): Int {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return if (date == today) {
            _todayStudyMinutes.value
        } else {
            _dailyStudyMinutesMap.value[date] ?: if (_streakDates.value.contains(date)) 45 else 0
        }
    }

    fun recordDailyStudyMinutes(date: String, mins: Int) {
        val current = _dailyStudyMinutesMap.value.toMutableMap()
        current[date] = (current[date] ?: 0) + mins
        _dailyStudyMinutesMap.value = current
        try {
            val obj = org.json.JSONObject()
            current.forEach { (k, v) -> obj.put(k, v) }
            prefs.edit().putString("daily_study_mins_map_json", obj.toString()).apply()
        } catch (_: Exception) {}
        syncDailyRecordToFirestore(date)
    }

    fun syncDailyRecordToFirestore(date: String) {
        try {
            val uid = getEffectiveUserId()
            val note = _dailyNotes.value[date].orEmpty()
            val isClaimed = _streakDates.value.contains(date)
            val isRest = _restDates.value.contains(date)
            val mins = getDailyStudyMinutes(date)
            val subjMap = _subjectMinutesMap.value

            val recordData = hashMapOf<String, Any>(
                "date" to date,
                "minutesStudied" to mins,
                "totalStudyMinutes" to mins,
                "subjectMinutes" to subjMap,
                "isStreakClaimed" to isClaimed,
                "streakActive" to isClaimed,
                "isRestDay" to isRest,
                "note" to note,
                "updatedAt" to System.currentTimeMillis()
            )

            db.collection("users").document(uid)
                .collection("daily_records").document(date)
                .set(recordData, SetOptions.merge())

            db.collection("users").document(uid)
                .collection("daily_study").document(date)
                .set(recordData, SetOptions.merge())
        } catch (e: Exception) {
            android.util.Log.w("AppRepository", "syncDailyRecordToFirestore error: ${e.message}")
        }
    }

    fun freezeStreakForToday() {
        val count = _streakFreezesUsed.value
        if (count < 2) {
            val newCount = count + 1
            _streakFreezesUsed.value = newCount
            prefs.edit().putInt("streak_freezes_used", newCount).apply()
            claimDailyStreak()
        }
    }

    private val _streakFreezesUsed = MutableStateFlow(prefs.getInt("streak_freezes_used", 0))
    val streakFreezesUsed: StateFlow<Int> = _streakFreezesUsed.asStateFlow()

    private val _userDiamondsExact = MutableStateFlow(
        if (!prefs.getBoolean("diamonds_v3_zero_reset_done", false)) {
            prefs.edit()
                .putBoolean("diamonds_v3_zero_reset_done", true)
                .putInt("user_diamonds", 0)
                .putFloat("user_diamonds_exact", 0f)
                .putStringSet("unlocked_dino_char_ids", emptySet())
                .putInt("user_char_id", 0)
                .putLong("diamonds_updated_at_ms", 0L)
                .apply()
            0.0
        } else {
            val initUid = prefs.getString("local_user_uid", "")?.trim().orEmpty()
            val initEmail = (prefs.getString("google_signed_in_email", null)
                ?: prefs.getString("user_email", null)
                ?: prefs.getString("last_access_control_email", null)
                ?: "").trim().lowercase(Locale.ROOT)
            val scopedEmailExact = if (initEmail.isNotBlank() && initEmail.contains("@")) {
                prefs.getFloat("diamonds_exact_email_$initEmail", -1f).toDouble()
            } else -1.0
            val scopedUidExact = if (initUid.isNotBlank()) {
                prefs.getFloat("diamonds_exact_uid_$initUid", -1f).toDouble()
            } else -1.0
            val globalExact = prefs.getFloat("user_diamonds_exact", prefs.getInt("user_diamonds", 0).toFloat()).toDouble()
            maxOf(0.0, scopedEmailExact, scopedUidExact, globalExact)
        }
    )

    // Displayed integer diamonds (never shows decimal points in UI, e.g. 12.5 shows as 12)
    private val _userDiamonds = MutableStateFlow(_userDiamondsExact.value.toInt().coerceAtLeast(0))
    val userDiamonds: StateFlow<Int> = _userDiamonds.asStateFlow()
    @Volatile private var lastLocalDiamondMutationMs: Long = 0L
    @Volatile private var isRestoringUserSession: Boolean = false

    private fun diamondsExactUidKey(uid: String): String = "diamonds_exact_uid_${uid.trim()}"
    private fun diamondsIntUidKey(uid: String): String = "diamonds_int_uid_${uid.trim()}"
    private fun diamondsTsUidKey(uid: String): String = "diamonds_ts_uid_${uid.trim()}"
    private fun diamondsSpentZeroUidKey(uid: String): String = "diamonds_spent_zero_uid_${uid.trim()}"

    private fun diamondsExactEmailKey(email: String): String = "diamonds_exact_email_${email.trim().lowercase(Locale.ROOT)}"
    private fun diamondsIntEmailKey(email: String): String = "diamonds_int_email_${email.trim().lowercase(Locale.ROOT)}"
    private fun diamondsTsEmailKey(email: String): String = "diamonds_ts_email_${email.trim().lowercase(Locale.ROOT)}"
    private fun diamondsSpentZeroEmailKey(email: String): String = "diamonds_spent_zero_email_${email.trim().lowercase(Locale.ROOT)}"

    private fun saveScopedDiamondsState(
        exact: Double,
        updatedAtMs: Long = System.currentTimeMillis(),
        uid: String = getEffectiveUserId(),
        email: String = resolveCurrentEmailKey(),
        spentToZero: Boolean = false
    ) {
        val cleanExact = exact.coerceAtLeast(0.0)
        val cleanInt = cleanExact.toInt().coerceAtLeast(0)
        _userDiamondsExact.value = cleanExact
        _userDiamonds.value = cleanInt

        val cleanUid = uid.trim()
        val cleanEmail = email.trim().lowercase(Locale.ROOT)
        val editor = prefs.edit()
            .putFloat("user_diamonds_exact", cleanExact.toFloat())
            .putInt("user_diamonds", cleanInt)
            .putLong("diamonds_updated_at_ms", updatedAtMs)

        if (cleanUid.isNotBlank() && (cleanExact > 0.0 || spentToZero || !prefs.contains(diamondsExactUidKey(cleanUid)))) {
            editor.putFloat(diamondsExactUidKey(cleanUid), cleanExact.toFloat())
                .putInt(diamondsIntUidKey(cleanUid), cleanInt)
                .putLong(diamondsTsUidKey(cleanUid), updatedAtMs)
                .putBoolean(diamondsSpentZeroUidKey(cleanUid), spentToZero && cleanInt == 0)
        }
        if (isValidRealEmail(cleanEmail) && (cleanExact > 0.0 || spentToZero || !prefs.contains(diamondsExactEmailKey(cleanEmail)))) {
            editor.putFloat(diamondsExactEmailKey(cleanEmail), cleanExact.toFloat())
                .putInt(diamondsIntEmailKey(cleanEmail), cleanInt)
                .putLong(diamondsTsEmailKey(cleanEmail), updatedAtMs)
                .putBoolean(diamondsSpentZeroEmailKey(cleanEmail), spentToZero && cleanInt == 0)
        }
        editor.apply()
    }

    private fun readScopedDiamondsExact(uid: String = getEffectiveUserId(), email: String = resolveCurrentEmailKey()): Double {
        val cleanUid = uid.trim()
        val cleanEmail = email.trim().lowercase(Locale.ROOT)
        val emailExact = if (isValidRealEmail(cleanEmail) && prefs.contains(diamondsExactEmailKey(cleanEmail))) {
            prefs.getFloat(diamondsExactEmailKey(cleanEmail), 0f).toDouble().coerceAtLeast(0.0)
        } else -1.0
        val uidExact = if (cleanUid.isNotBlank() && prefs.contains(diamondsExactUidKey(cleanUid))) {
            prefs.getFloat(diamondsExactUidKey(cleanUid), 0f).toDouble().coerceAtLeast(0.0)
        } else -1.0
        return maxOf(0.0, emailExact, uidExact)
    }

    private fun readScopedDiamondsUpdatedAt(uid: String = getEffectiveUserId(), email: String = resolveCurrentEmailKey()): Long {
        val cleanUid = uid.trim()
        val cleanEmail = email.trim().lowercase(Locale.ROOT)
        val emailTs = if (isValidRealEmail(cleanEmail)) prefs.getLong(diamondsTsEmailKey(cleanEmail), 0L) else 0L
        val uidTs = if (cleanUid.isNotBlank()) prefs.getLong(diamondsTsUidKey(cleanUid), 0L) else 0L
        return maxOf(emailTs, uidTs, prefs.getLong("diamonds_updated_at_ms", 0L))
    }

    private fun wasScopedDiamondsSpentToZero(uid: String = getEffectiveUserId(), email: String = resolveCurrentEmailKey()): Boolean {
        val cleanUid = uid.trim()
        val cleanEmail = email.trim().lowercase(Locale.ROOT)
        val byEmail = isValidRealEmail(cleanEmail) && prefs.getBoolean(diamondsSpentZeroEmailKey(cleanEmail), false)
        val byUid = cleanUid.isNotBlank() && prefs.getBoolean(diamondsSpentZeroUidKey(cleanUid), false)
        return byEmail || byUid
    }

    private fun reloadScopedDiamondsForAccount(uid: String, email: String) {
        val scopedExact = readScopedDiamondsExact(uid = uid, email = email)
        val scopedTs = readScopedDiamondsUpdatedAt(uid = uid, email = email)
        if (scopedExact > 0.0) {
            _userDiamondsExact.value = scopedExact
            _userDiamonds.value = scopedExact.toInt().coerceAtLeast(0)
            prefs.edit()
                .putFloat("user_diamonds_exact", scopedExact.toFloat())
                .putInt("user_diamonds", _userDiamonds.value)
                .putLong("diamonds_updated_at_ms", scopedTs)
                .apply()
            com.example.widget.WidgetHelper.updateAllWidgets(context)
        } else {
            // New student or zero-balance account: strictly reset in-memory and local state to 0 💎
            _userDiamondsExact.value = 0.0
            _userDiamonds.value = 0
            prefs.edit()
                .putFloat("user_diamonds_exact", 0f)
                .putInt("user_diamonds", 0)
                .putLong("diamonds_updated_at_ms", scopedTs)
                .apply()
            com.example.widget.WidgetHelper.updateAllWidgets(context)
        }
    }

    private fun parseDocDiamondsExact(doc: DocumentSnapshot?): Double? {
        if (doc == null || !doc.exists()) return null
        val rawExact = doc.get("diamondsExact")
        val rawInt = doc.get("diamonds") ?: doc.get("coins")
        val exactVal: Double? = when (rawExact) {
            is Number -> rawExact.toDouble()
            is String -> rawExact.trim().toDoubleOrNull()
            else -> null
        }
        val intVal: Double? = when (rawInt) {
            is Number -> rawInt.toDouble()
            is String -> rawInt.trim().toDoubleOrNull()
            else -> null
        }
        if (exactVal == null && intVal == null) return null
        return maxOf(exactVal ?: 0.0, intVal ?: 0.0).coerceAtLeast(0.0)
    }

    /**
     * Resolves an existing user's diamond balance across Firestore (`users/{uid}`, `students/{uid}`,
     * `user_access_control/{email}`) and scoped device preferences so logging out and logging back in
     * with the same Gmail ID / UID ALWAYS restores the user's true diamond balance (e.g. 100 💎),
     * while brand-new users with no prior balance start at 0 💎.
     */
    private fun resolveRestoredDiamonds(
        uid: String,
        email: String,
        vararg docs: DocumentSnapshot?
    ): Pair<Double, Long> {
        val existingDocs = docs.filterNotNull().filter { it.exists() }
        if (existingDocs.any { it.getBoolean("adminResetDiamonds") == true }) {
            val resetTs = existingDocs.maxOfOrNull { it.getSafeTimestamp("diamondsUpdatedAt") } ?: System.currentTimeMillis()
            return 0.0 to resetTs
        }

        val scopedLocalExact = readScopedDiamondsExact(uid = uid, email = email)
        val scopedLocalTs = readScopedDiamondsUpdatedAt(uid = uid, email = email)
        val spentToZeroLocally = wasScopedDiamondsSpentToZero(uid = uid, email = email)

        data class DiamondCandidate(val exact: Double, val updatedAt: Long, val spentToZero: Boolean)
        val candidates = mutableListOf<DiamondCandidate>()

        for (d in existingDocs) {
            val dExact = parseDocDiamondsExact(d) ?: continue
            val dTs = d.getSafeTimestamp("diamondsUpdatedAt").takeIf { it > 0L } ?: d.getSafeTimestamp("updatedAt")
            val dSpentZero = d.getBoolean("diamondsSpentToZero") == true
            candidates.add(DiamondCandidate(dExact, dTs, dSpentZero))
        }

        if (scopedLocalExact > 0.0 || (spentToZeroLocally && scopedLocalTs > 0L)) {
            candidates.add(DiamondCandidate(scopedLocalExact, scopedLocalTs, spentToZeroLocally))
        }

        if (candidates.isEmpty()) {
            return 0.0 to System.currentTimeMillis()
        }

        val positiveCandidates = candidates.filter { it.exact > 0.0 }
        if (positiveCandidates.isEmpty()) {
            val maxTs = candidates.maxOfOrNull { it.updatedAt } ?: System.currentTimeMillis()
            return 0.0 to maxTs
        }

        // Check if user explicitly spent their diamonds down to 0 more recently than the highest positive timestamp
        val latestPositiveByTs = positiveCandidates.maxWithOrNull(compareBy<DiamondCandidate> { it.updatedAt }.thenBy { it.exact })!!
        val explicitZeroSpendAfterPositive = candidates.any {
            it.exact == 0.0 && it.spentToZero && it.updatedAt > latestPositiveByTs.updatedAt && latestPositiveByTs.updatedAt > 0L
        }
        if (explicitZeroSpendAfterPositive) {
            val zeroTs = candidates.filter { it.exact == 0.0 && it.spentToZero }.maxOf { it.updatedAt }
            return 0.0 to zeroTs
        }

        // If any candidate has a positive balance, pick the one with the newest timestamp, or highest positive value if timestamps are 0/equal
        val bestPositive = if (positiveCandidates.any { it.updatedAt > 0L }) {
            val maxPositiveExact = positiveCandidates.maxOf { it.exact }
            // If a stale 0 or partial doc had an older/equal timestamp, ensure we never lose earned/purchased diamonds
            maxOf(latestPositiveByTs.exact, maxPositiveExact) to maxOf(latestPositiveByTs.updatedAt, System.currentTimeMillis())
        } else {
            positiveCandidates.maxOf { it.exact } to System.currentTimeMillis()
        }
        return bestPositive
    }

    /**
     * Purchases a Dino character (Dino Explorer, Dino Scholar, Dino Hero, Dino Champ) using Diamonds.
     * Deducts the required diamond price immediately and equips the character.
     */
    fun purchaseDinoCharacter(charId: Int, price: Int, initialPoseIndex: Int = 0): Boolean {
        if (charId in _unlockedDinoCharIds.value) {
            setDinoCharacterAndPose(charId, initialPoseIndex)
            return true
        }
        val currentIntDiamonds = _userDiamonds.value
        if (currentIntDiamonds < price) {
            return false
        }
        val nowMs = System.currentTimeMillis()
        lastLocalDiamondMutationMs = nowMs
        lastLocalAppearanceMutationMs = nowMs
        val baseExact = maxOf(_userDiamondsExact.value, _userDiamonds.value.toDouble())
        val newExact = (baseExact - price.toDouble()).coerceAtLeast(0.0)
        val newInt = newExact.toInt().coerceAtLeast(0)
        val newUnlocked = _unlockedDinoCharIds.value + charId

        _unlockedDinoCharIds.value = newUnlocked
        _userCharId.value = charId
        _userPoseIndex.value = initialPoseIndex

        saveScopedDiamondsState(
            exact = newExact,
            updatedAtMs = nowMs,
            spentToZero = (newInt == 0)
        )
        prefs.edit()
            .putStringSet("unlocked_dino_char_ids", newUnlocked.map { it.toString() }.toSet())
            .putInt("user_char_id", charId)
            .putInt("user_pose_index", initialPoseIndex)
            .apply()

        com.example.widget.WidgetHelper.updateAllWidgets(context)
        syncUserDataToFirestore()
        return true
    }

    fun spendDiamonds(amount: Int): Boolean {
        if (amount <= 0) return true
        if (_userDiamonds.value < amount) return false
        val nowMs = System.currentTimeMillis()
        lastLocalDiamondMutationMs = nowMs
        lastLocalAppearanceMutationMs = nowMs
        val baseExact = maxOf(_userDiamondsExact.value, _userDiamonds.value.toDouble())
        val newExact = (baseExact - amount.toDouble()).coerceAtLeast(0.0)
        val newInt = newExact.toInt().coerceAtLeast(0)
        saveScopedDiamondsState(
            exact = newExact,
            updatedAtMs = nowMs,
            spentToZero = (newInt == 0)
        )
        syncUserDataToFirestore()
        com.example.widget.WidgetHelper.updateAllWidgets(context)
        return true
    }

    fun addDiamonds(amount: Int): Boolean {
        if (amount <= 0) return true
        val nowMs = System.currentTimeMillis()
        lastLocalDiamondMutationMs = nowMs
        lastLocalAppearanceMutationMs = nowMs
        val baseExact = maxOf(_userDiamondsExact.value, _userDiamonds.value.toDouble())
        val newExact = baseExact + amount.toDouble()
        saveScopedDiamondsState(
            exact = newExact,
            updatedAtMs = nowMs,
            spentToZero = false
        )
        syncUserDataToFirestore()
        com.example.widget.WidgetHelper.updateAllWidgets(context)
        return true
    }

    // Advertisement Carousel Banners (Admin configurable / linkable)
    private val _adBanners = MutableStateFlow<List<AdBanner>>(loadInitialAdBanners())
    val adBanners: StateFlow<List<AdBanner>> = _adBanners.asStateFlow()

    private fun loadInitialAdBanners(): List<AdBanner> {
        val savedJson = prefs.getString("custom_ad_banners_json", null)
        if (!savedJson.isNullOrBlank()) {
            try {
                val list = mutableListOf<AdBanner>()
                val arr = org.json.JSONArray(savedJson)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    list.add(
                        AdBanner(
                            id = obj.optString("id", "banner_$i"),
                            title = obj.optString("title", "Announcement"),
                            subtitle = obj.optString("subtitle", ""),
                            imageUrl = if (obj.has("imageUrl") && !obj.isNull("imageUrl")) obj.optString("imageUrl").takeIf { it.isNotBlank() } else null,
                            actionUrl = obj.optString("actionUrl", "mock_tests"),
                            badgeText = obj.optString("badgeText", "FEATURED"),
                            bgGradientStart = obj.optLong("bgGradientStart", 0xFF0F4739),
                            bgGradientEnd = obj.optLong("bgGradientEnd", 0xFF10392D)
                        )
                    )
                }
                if (list.isNotEmpty()) return list
            } catch (e: Exception) {
                // Fallback to defaults
            }
        }
        return listOf(
            AdBanner(
                id = "b1",
                title = "All India Mega Scholarship Test 2026",
                subtitle = "Attempt Free Live Test • Win 100% Course Fee Waivers & Cash Awards",
                badgeText = "LIVE NOW",
                actionUrl = "mock_tests",
                bgGradientStart = 0xFF0F4739,
                bgGradientEnd = 0xFF10392D
            ),
            AdBanner(
                id = "b2",
                title = "UPSC CSE 2026 Prelims Fast-Track Series",
                subtitle = "Complete NCERTs + Current Affairs Mocks with Detailed Explanations",
                badgeText = "NEW BATCH",
                actionUrl = "courses",
                bgGradientStart = 0xFF15803D,
                bgGradientEnd = 0xFF166534
            ),
            AdBanner(
                id = "b3",
                title = "SSC CGL & Railway Speed Test Drills",
                subtitle = "Boost Calculation Speed & Accuracy with Daily 15-Minute Sprints",
                badgeText = "POPULAR",
                actionUrl = "tests",
                bgGradientStart = 0xFFB45309,
                bgGradientEnd = 0xFF78350F
            )
        )
    }

    private fun persistAdBanners(banners: List<AdBanner>) {
        try {
            val arr = org.json.JSONArray()
            banners.forEach { b ->
                val obj = org.json.JSONObject()
                obj.put("id", b.id)
                obj.put("title", b.title)
                obj.put("subtitle", b.subtitle)
                obj.put("imageUrl", b.imageUrl ?: "")
                obj.put("actionUrl", b.actionUrl)
                obj.put("badgeText", b.badgeText)
                obj.put("bgGradientStart", b.bgGradientStart)
                obj.put("bgGradientEnd", b.bgGradientEnd)
                arr.put(obj)
            }
            prefs.edit().putString("custom_ad_banners_json", arr.toString()).apply()
        } catch (e: Exception) {
            // Log notice
        }
    }

    fun addAdBanner(banner: AdBanner) {
        _adBanners.update { current ->
            val updated = current + banner
            persistAdBanners(updated)
            updated
        }
    }

    fun updateAdBanner(banner: AdBanner) {
        _adBanners.update { current ->
            val updated = current.map { if (it.id == banner.id) banner else it }
            persistAdBanners(updated)
            updated
        }
    }

    fun deleteAdBanner(bannerId: String) {
        _adBanners.update { current ->
            val updated = current.filterNot { it.id == bannerId }
            persistAdBanners(updated)
            updated
        }
    }

    fun updateAdBannerSlot(slotIndex: Int, banner: AdBanner) {
        _adBanners.update { current ->
            val mutable = current.toMutableList()
            if (slotIndex in mutable.indices) {
                mutable[slotIndex] = banner
            } else {
                mutable.add(banner)
            }
            persistAdBanners(mutable)
            mutable
        }
    }

    // School Education Classes 1 to 12
    val schoolClasses: List<ExamCategory> = (1..12).map { grade ->
        ExamCategory(
            id = "class_$grade",
            name = "Class $grade",
            subtitle = "CBSE & State Board Syllabus",
            iconType = "book",
            questionCount = 40 + grade * 5,
            timeMinutes = 45 + grade * 5
        )
    }

    // Passkey State
    private val _passkey = MutableStateFlow(prefs.getString("passkey", "") ?: "")
    val passkey: StateFlow<String> = _passkey.asStateFlow()

    fun hasPasskey(): Boolean {
        val p = prefs.getString("passkey", "") ?: ""
        return p.isNotBlank() && p.length == 6
    }

    fun setPasskey(newPasskey: String) {
        val clean = newPasskey.filter { it.isDigit() }.take(6)
        if (clean.length != 6) return
        _passkey.value = clean
        prefs.edit().putString("passkey", clean).putBoolean("passkey_verified", true).apply()
        _isPasskeyVerified.value = true
        syncUserDataToFirestore()
    }

    fun resetPasskey(newPasskey: String): Boolean {
        val clean = newPasskey.filter { it.isDigit() }.take(6)
        if (clean.length != 6) return false
        setPasskey(clean)
        try {
            val uid = getEffectiveUserId()
            if (uid.isNotBlank()) {
                db.collection("users").document(uid)
                    .set(mapOf("passkey" to clean), SetOptions.merge())
            }
        } catch (_: Exception) {}
        return true
    }

    private val _isPasskeyVerified = MutableStateFlow(prefs.getBoolean("passkey_verified", true))
    val isPasskeyVerified: StateFlow<Boolean> = _isPasskeyVerified.asStateFlow()

    fun getEffectiveUserId(): String {
        val savedLocal = prefs.getString("local_user_uid", null)
        val numericId = savedLocal?.toLongOrNull()?.takeIf { it > 0L }
            ?: _userDigit.value.takeIf { it in 1L..999999L }
            ?: 1L
        if (savedLocal != numericId.toString()) {
            prefs.edit()
                .putString("local_user_uid", numericId.toString())
                .putLong("user_digit", numericId)
                .apply()
        }
        if (_userDigit.value != numericId) {
            _userDigit.value = numericId
        }
        return numericId.toString()
    }

    /**
     * Deletes all documents inside the redundant 'usernames' collection so it disappears from Firestore,
     * migrates any legacy long-UID documents in 'users' to sequential numeric IDs ("1", "2", "3", ...),
     * and resolves or assigns the current user's sequential numeric UID starting from 1.
     */
    fun isValidRealEmail(raw: String?): Boolean {
        val clean = raw?.trim()?.lowercase(Locale.ROOT) ?: return false
        if (clean.isBlank() || !clean.contains("@") || !clean.contains(".")) return false
        val localPart = clean.substringBefore("@")
        val domainPart = clean.substringAfter("@")
        if (localPart.isBlank() || domainPart.isBlank()) return false
        // Reject previously auto-generated fake emails like "1@gmail.com", "student_aye@gmail.com", "student@gmail.com"
        if (localPart.all { it.isDigit() }) return false
        if (localPart in setOf("student_aye", "student", "guest", "local_user", "anonymous", "unknown")) return false
        return true
    }

    /**
     * Cleans up bogus/fake documents in 'user_access_control', 'users', and 'students',
     * and resolves or assigns the current student's sequential UID while preserving their real Gmail & Firebase Auth UID.
     */
    private suspend fun resolveAndMigrateSequentialUid(
        email: String? = null,
        authUid: String? = null,
        handle: String? = null,
        preferredUid: String? = null
    ): String {
        return try {
            // 1. Delete all documents in redundant 'usernames' collection
            try {
                val usernamesSnap = db.collection("usernames").get().await()
                for (uDoc in usernamesSnap.documents) {
                    try {
                        uDoc.reference.delete()
                    } catch (_: Exception) {}
                }
            } catch (_: Exception) {}

            // 1b. Clean up bogus non-email or fake-email documents in 'user_access_control'
            val uacSnap = try { db.collection("user_access_control").get().await() } catch (_: Exception) { null }
            val uidOwnedByOtherEmail = mutableMapOf<String, String>()
            var uacUidForThisEmail: String? = null
            val cleanEmail = email?.trim()?.lowercase(Locale.ROOT)?.takeIf { isValidRealEmail(it) } ?: ""
            val cleanHandle = handle?.trim()?.lowercase(Locale.ROOT) ?: ""
            val cleanAuthUid = authUid?.trim() ?: ""

            if (uacSnap != null) {
                for (uDoc in uacSnap.documents) {
                    val docId = uDoc.id.trim().lowercase(Locale.ROOT)
                    val docEmail = (uDoc.getString("lowercaseEmail") ?: uDoc.getString("email") ?: docId)
                        .trim().lowercase(Locale.ROOT)
                    if (!isValidRealEmail(docId) || !isValidRealEmail(docEmail)) {
                        try {
                            uDoc.reference.delete()
                        } catch (_: Exception) {}
                        continue
                    }
                    val uUid = uDoc.getString("uid")?.trim() ?: ""
                    if (uUid.isNotBlank()) {
                        if (docEmail == cleanEmail) {
                            uacUidForThisEmail = uUid
                        } else {
                            uidOwnedByOtherEmail[uUid] = docEmail
                        }
                    }
                }
            }

            // 2. Fetch all documents in 'users' collection and remove bogus guest/fake-email records
            val usersSnap = db.collection("users").get().await()
            val validDocs = mutableListOf<DocumentSnapshot>()
            for (doc in usersSnap.documents) {
                val docEmail = (doc.getString("lowercaseEmail") ?: doc.getString("email") ?: "").trim().lowercase(Locale.ROOT)
                val docHandle = (doc.getString("handle") ?: "").trim().lowercase(Locale.ROOT)
                val docName = (doc.getString("name") ?: "").trim()
                val hasFakeEmail = docEmail.isNotBlank() && !isValidRealEmail(docEmail)
                val isBogusUnauthenticatedGuest = docEmail.isBlank() &&
                    (docHandle == "@student_aye" || docHandle == "student_aye" || docHandle.isBlank()) &&
                    (docName.equals("Student", ignoreCase = true) || docName.isBlank())
                if (hasFakeEmail || isBogusUnauthenticatedGuest) {
                    try {
                        db.collection("users").document(doc.id).delete()
                        db.collection("students").document(doc.id).delete()
                    } catch (_: Exception) {}
                    continue
                }
                validDocs.add(doc)
            }

            val numericDocs = mutableMapOf<Long, DocumentSnapshot>()
            val legacyDocs = mutableListOf<DocumentSnapshot>()

            for (doc in validDocs) {
                val idNum = doc.id.toLongOrNull()
                if (idNum != null && idNum > 0L) {
                    numericDocs[idNum] = doc
                } else {
                    legacyDocs.add(doc)
                }
            }

            var maxId = numericDocs.keys.maxOrNull() ?: 0L
            val previousLocalUid = prefs.getString("local_user_uid", null)

            // 3. Migrate any legacy non-numeric documents for real users to sequential numeric IDs (1, 2, 3...)
            for (legacyDoc in legacyDocs) {
                val legEmail = (legacyDoc.getString("lowercaseEmail") ?: legacyDoc.getString("email") ?: "")
                    .trim().lowercase(Locale.ROOT)
                val legHandle = legacyDoc.getString("handle")?.trim()?.lowercase(Locale.ROOT) ?: ""
                val legAuthUid = legacyDoc.getString("authUid") ?: legacyDoc.id

                val existingNumericMatch = numericDocs.entries.firstOrNull { (_, nDoc) ->
                    val nEmail = (nDoc.getString("lowercaseEmail") ?: nDoc.getString("email") ?: "")
                        .trim().lowercase(Locale.ROOT)
                    val nHandle = nDoc.getString("handle")?.trim()?.lowercase(Locale.ROOT) ?: ""
                    val nAuthUid = nDoc.getString("authUid") ?: ""
                    (isValidRealEmail(legEmail) && legEmail == nEmail) ||
                        (legAuthUid.isNotBlank() && legAuthUid == nAuthUid) ||
                        (legHandle.isNotBlank() && legHandle != "@student_aye" && legHandle != "@student" && legHandle == nHandle)
                }

                if (existingNumericMatch != null) {
                    val matchedId = existingNumericMatch.key
                    if (previousLocalUid == legacyDoc.id) {
                        setSequentialUid(matchedId)
                    }
                    try {
                        db.collection("users").document(legacyDoc.id).delete().await()
                    } catch (_: Exception) {}
                } else {
                    maxId += 1L
                    val newIdStr = maxId.toString()
                    val migratedData = HashMap<String, Any>()
                    legacyDoc.data?.forEach { (k, v) ->
                        if (v != null) migratedData[k] = v
                    }
                    migratedData["uid"] = newIdStr
                    migratedData["userDigit"] = maxId
                    if (!migratedData.containsKey("authUid")) {
                        migratedData["authUid"] = legAuthUid
                    }
                    try {
                        db.collection("users").document(newIdStr).set(migratedData, SetOptions.merge()).await()
                        db.collection("users").document(legacyDoc.id).delete().await()
                        if (previousLocalUid == legacyDoc.id) {
                            setSequentialUid(maxId)
                        }
                    } catch (_: Exception) {}
                }
            }

            // 4. Re-check preferredUid or match by real email / authUid / handle
            val refreshedDocs = if (legacyDocs.isNotEmpty()) {
                try { db.collection("users").get().await().documents } catch (_: Exception) { validDocs }
            } else {
                validDocs
            }

            var currentMax = 0L
            for (doc in refreshedDocs) {
                val idNum = doc.id.toLongOrNull() ?: continue
                if (idNum > currentMax) currentMax = idNum
            }

            // First priority: if real email is known, match strictly by email or authUid
            if (cleanEmail.isNotBlank()) {
                for (doc in refreshedDocs) {
                    val idNum = doc.id.toLongOrNull() ?: continue
                    val idStr = idNum.toString()
                    val docEmail = (doc.getString("lowercaseEmail") ?: doc.getString("email") ?: "")
                        .trim().lowercase(Locale.ROOT)
                    val docAuthUid = (doc.getString("authUid") ?: "").trim()
                    if (docEmail == cleanEmail || (cleanAuthUid.isNotBlank() && docAuthUid == cleanAuthUid && (docEmail.isBlank() || docEmail == cleanEmail))) {
                        val rightfulOwnerEmail = uidOwnedByOtherEmail[idStr]
                        if (rightfulOwnerEmail != null && rightfulOwnerEmail != cleanEmail) {
                            try {
                                db.collection("users").document(idStr).set(
                                    mapOf("email" to rightfulOwnerEmail, "lowercaseEmail" to rightfulOwnerEmail),
                                    SetOptions.merge()
                                )
                                db.collection("students").document(idStr).set(
                                    mapOf("email" to rightfulOwnerEmail, "lowercaseEmail" to rightfulOwnerEmail),
                                    SetOptions.merge()
                                )
                            } catch (_: Exception) {}
                            continue
                        }
                        setSequentialUid(idNum)
                        return idStr
                    }
                }

                // If user_access_control already has a valid uncollided UID for this email, use it
                val existingUacNum = uacUidForThisEmail?.toLongOrNull()
                if (existingUacNum != null && existingUacNum > 0L && !uidOwnedByOtherEmail.containsKey(existingUacNum.toString())) {
                    setSequentialUid(existingUacNum)
                    return existingUacNum.toString()
                }

                // Assign a brand-new sequential UID (currentMax + 1) for a new email
                val nextId = (currentMax + 1L).coerceAtLeast(1L)
                setSequentialUid(nextId)
                return nextId.toString()
            }

            val prefNum = preferredUid?.toLongOrNull()?.takeIf { it > 0L }
            if (prefNum != null) {
                val existingPrefDoc = refreshedDocs.firstOrNull { it.id == prefNum.toString() }
                val existingPrefEmail = (existingPrefDoc?.getString("lowercaseEmail") ?: existingPrefDoc?.getString("email") ?: "")
                    .trim().lowercase(Locale.ROOT)
                if (existingPrefEmail.isBlank()) {
                    setSequentialUid(prefNum)
                    return prefNum.toString()
                }
            }

            // When email is blank (e.g. Username & Passkey login): match by authUid or handle
            for (doc in refreshedDocs) {
                val idNum = doc.id.toLongOrNull() ?: continue
                val docHandle = doc.getString("handle")?.trim()?.lowercase(Locale.ROOT) ?: ""
                val docAuthUid = doc.getString("authUid")?.trim() ?: ""

                if ((cleanAuthUid.isNotBlank() && cleanAuthUid == docAuthUid) ||
                    (cleanHandle.isNotBlank() && cleanHandle != "@student_aye" && cleanHandle != "@student" && cleanHandle == docHandle)
                ) {
                    setSequentialUid(idNum)
                    return idNum.toString()
                }
            }

            // If already assigned a valid sequential UID on this device and no email conflict, keep it
            val alreadyAssigned = prefs.getBoolean("has_assigned_sequential_uid", false)
            val savedNum = prefs.getString("local_user_uid", null)?.toLongOrNull()
            if (alreadyAssigned && savedNum != null && savedNum > 0L) {
                setSequentialUid(savedNum)
                return savedNum.toString()
            }

            val nextId = (currentMax + 1L).coerceAtLeast(1L)
            setSequentialUid(nextId)
            nextId.toString()
        } catch (e: Exception) {
            getEffectiveUserId()
        }
    }

    fun resolveCurrentEmailKey(explicitEmail: String = "", explicitUid: String = ""): String {
        val candidates = listOf(
            explicitEmail.trim(),
            com.example.util.GoogleAuthHelper.currentUser?.email?.trim() ?: "",
            com.example.util.GoogleAuthHelper.signedInEmailState.value?.trim() ?: "",
            prefs.getString("google_signed_in_email", "")?.trim() ?: "",
            prefs.getString("user_email", "")?.trim() ?: "",
            prefs.getString("last_access_control_email", "")?.trim() ?: ""
        )
        for (raw in candidates) {
            if (isValidRealEmail(raw)) {
                return raw.lowercase(Locale.ROOT)
            }
        }
        return ""
    }

    private fun listTargetsAceYourExam(list: List<*>?): Boolean {
        if (list == null) return false
        return list.any { item ->
            val v = item?.toString()?.trim() ?: ""
            v.equals("AceYourExam", ignoreCase = true) ||
                v.equals("Ace Your Exam", ignoreCase = true) ||
                v.equals("All", ignoreCase = true) ||
                v.equals("ALL_APPS", ignoreCase = true)
        }
    }

    private fun extractTimestampMillis(snapshot: DocumentSnapshot, vararg keys: String): Long {
        for (key in keys) {
            val raw = snapshot.get(key) ?: continue
            when (raw) {
                is Number -> {
                    val v = raw.toLong()
                    if (v > 0L) return v
                }
                is Timestamp -> {
                    val v = raw.toDate().time
                    if (v > 0L) return v
                }
                is String -> {
                    val v = raw.trim().toLongOrNull()
                    if (v != null && v > 0L) return v
                }
            }
        }
        return 0L
    }

    private fun parseSingleDocAccessState(
        sourceKey: String,
        snapshot: DocumentSnapshot,
        targetEmailKey: String
    ): AccessControlState {
        if (!snapshot.exists()) return AccessControlState(emailKey = targetEmailKey)

        val cleanTargetEmail = targetEmailKey.trim().lowercase(Locale.ROOT)
        val rawDocEmail = (snapshot.getString("lowercaseEmail")
            ?: snapshot.getString("email")
            ?: "").trim().lowercase(Locale.ROOT)

        // Supreme Super Owner Immunity: Never allow any ban, temp-block, or account deletion
        if (isImmuneSuperOwner(cleanTargetEmail) || isImmuneSuperOwner(rawDocEmail)) {
            return AccessControlState(
                emailKey = cleanTargetEmail.ifBlank { rawDocEmail },
                isDeleted = false,
                isBanned = false,
                isTempBlocked = false,
                isRestricted = false,
                canAttemptExams = true
            )
        }

        // Strict Account Isolation:
        // 1) If this is an email-keyed collection (user_access_control, banned_users, suspended_users),
        //    its document ID MUST match cleanTargetEmail when cleanTargetEmail is known.
        if (sourceKey.startsWith("user_access_control:") ||
            sourceKey.startsWith("banned_users:") ||
            sourceKey.startsWith("suspended_users:")
        ) {
            val keyEmail = sourceKey.substringAfter(":").trim().lowercase(Locale.ROOT)
            if (cleanTargetEmail.isNotBlank() && keyEmail.isNotBlank() && keyEmail != cleanTargetEmail) {
                return AccessControlState(emailKey = cleanTargetEmail)
            }
        }

        // 2) If this is a UID-keyed collection (students/{uid} or users/{uid}),
        //    and cleanTargetEmail is known, the document's email MUST be non-blank and MUST match cleanTargetEmail!
        //    Never allow another user's UID document to ban/block a different email.
        if (sourceKey.startsWith("students:") || sourceKey.startsWith("users:")) {
            if (cleanTargetEmail.isNotBlank() && (rawDocEmail.isBlank() || rawDocEmail != cleanTargetEmail)) {
                return AccessControlState(emailKey = cleanTargetEmail)
            }
        }

        val effectiveEmailKey = rawDocEmail.ifBlank { cleanTargetEmail }

        val statusStr = (snapshot.getString("aceYourExamStatus")
            ?: snapshot.getString("status")
            ?: "").trim().uppercase(Locale.ROOT)
        val banTypeStr = (snapshot.getString("banType")
            ?: snapshot.getString("aceYourExamBanType")
            ?: "").trim().uppercase(Locale.ROOT)

        val reason = (snapshot.getString("aceYourExamBanReason")
            ?: snapshot.getString("banReason")
            ?: snapshot.getString("suspensionReason")
            ?: snapshot.getString("reason")
            ?: "").trim().ifBlank { "Policy Violation" }

        // (A) ACCOUNT DELETED check
        val aceYourExamDeleted = snapshot.getBoolean("aceYourExamDeleted") == true
        val deletedApps = snapshot.get("deletedApps") as? List<*>
        val deletedForAce = listTargetsAceYourExam(deletedApps)
        val explicitlyNotDeletedForAce = snapshot.getBoolean("aceYourExamDeleted") == false && !deletedForAce
        val globalAccountDeleted = (snapshot.getBoolean("isAccountDeleted") == true || snapshot.getBoolean("isDeleted") == true) &&
            (deletedApps.isNullOrEmpty() || deletedForAce) && !explicitlyNotDeletedForAce
        val statusDeleted = statusStr == "DELETED" || statusStr == "ACCOUNT_DELETED"
        val isDeleted = aceYourExamDeleted || deletedForAce || globalAccountDeleted || statusDeleted

        // (C) TEMPORARY BLOCK check
        val aceYourExamTempBlocked = snapshot.getBoolean("aceYourExamTempBlocked") == true
        val tempBlockedApps = snapshot.get("tempBlockedApps") as? List<*>
        val suspendedApps = snapshot.get("suspendedApps") as? List<*>
        val tempBlockedForAce = listTargetsAceYourExam(tempBlockedApps) || listTargetsAceYourExam(suspendedApps)
        val explicitlyNotTempBlockedForAce = snapshot.getBoolean("aceYourExamTempBlocked") == false && !tempBlockedForAce
        val isOtherAppOnlyTempBlock = !tempBlockedApps.isNullOrEmpty() && !tempBlockedForAce

        val rawTempBlockFlag = aceYourExamTempBlocked ||
            tempBlockedForAce ||
            statusStr == "TEMP_BLOCKED" ||
            statusStr == "SUSPENDED" ||
            statusStr == "TEMP_BLOCK" ||
            ((snapshot.getBoolean("isSuspended") == true ||
                snapshot.getBoolean("isTempBlocked") == true ||
                (snapshot.getBoolean("isBanned") == true && (banTypeStr == "TEMP_BLOCK" || banTypeStr == "TEMPORARY" || banTypeStr == "SUSPENDED")) ||
                sourceKey.startsWith("suspended_users")) &&
                !isOtherAppOnlyTempBlock && !explicitlyNotTempBlockedForAce)

        val untilMillis = extractTimestampMillis(
            snapshot,
            "suspendedUntilMillis",
            "aceYourExamSuspendedUntilMillis",
            "tempBlockUntilMillis",
            "untilMillis",
            "suspendedUntil",
            "tempBlockUntil",
            "blockedUntilMillis",
            "unblockAtMillis"
        )
        val durationLabel = (snapshot.getString("suspensionDurationLabel")
            ?: snapshot.getString("aceYourExamSuspensionDurationLabel")
            ?: snapshot.getString("durationLabel")
            ?: snapshot.getString("tempBlockDuration")
            ?: "Temporary").trim().ifBlank { "Temporary" }

        val now = System.currentTimeMillis()
        // If untilMillis is specified, temp block is ONLY active while untilMillis > now.
        // If untilMillis > 0 and now >= untilMillis, the temporary block has expired!
        val isTempBlockedActive = if (!rawTempBlockFlag) {
            false
        } else if (untilMillis > 0L) {
            untilMillis > now
        } else {
            true
        }
        val effectiveUntilMillis = if (isTempBlockedActive && untilMillis <= 0L) {
            now + 3600_000L
        } else {
            untilMillis
        }

        // (B) PERMANENT BAN check
        val aceYourExamBanned = snapshot.getBoolean("aceYourExamBanned") == true
        val bannedApps = snapshot.get("bannedApps") as? List<*>
        val bannedForAce = listTargetsAceYourExam(bannedApps)
        val isOtherAppOnlyBan = (!bannedApps.isNullOrEmpty() && !bannedForAce) ||
            (snapshot.getBoolean("aceYourExamBanned") == false &&
                (snapshot.getBoolean("makerXBanned") == true || snapshot.getBoolean("adminXBanned") == true) &&
                !bannedForAce)

        val globalPermanentBan = snapshot.getBoolean("isBanned") == true &&
            banTypeStr != "TEMP_BLOCK" &&
            banTypeStr != "TEMPORARY" &&
            banTypeStr != "SUSPENDED" &&
            bannedApps.isNullOrEmpty() &&
            !isOtherAppOnlyBan &&
            !rawTempBlockFlag

        val fromBannedCollection = sourceKey.startsWith("banned_users") &&
            (bannedApps.isNullOrEmpty() || bannedForAce) &&
            banTypeStr != "TEMP_BLOCK"

        val isPermanentBanned = !isOtherAppOnlyBan && (
            aceYourExamBanned ||
                statusStr == "BANNED" ||
                statusStr == "PERMANENT_BAN" ||
                statusStr == "PERMANENTLY_BANNED" ||
                bannedForAce ||
                globalPermanentBan ||
                fromBannedCollection
            )

        // Exam Restriction (without logout)
        val aceYourExamRestricted = snapshot.getBoolean("aceYourExamRestricted") == true
        val restrictedApps = snapshot.get("restrictedApps") as? List<*>
        val isRestrictedInApps = listTargetsAceYourExam(restrictedApps)
        val canAttemptExamsDoc = snapshot.getBoolean("canAttemptExams") ?: true
        val isRestricted = aceYourExamRestricted || isRestrictedInApps || !canAttemptExamsDoc

        return AccessControlState(
            emailKey = effectiveEmailKey,
            isDeleted = isDeleted,
            deletedMessage = "Your AceYourExam account has been permanently deleted by Admin. You cannot log in or create an account with this Gmail ID.",
            isBanned = isPermanentBanned,
            banReason = reason,
            isTempBlocked = isTempBlockedActive,
            suspensionUntilMillis = if (isTempBlockedActive) effectiveUntilMillis else 0L,
            suspensionDurationLabel = durationLabel,
            isRestricted = isRestricted,
            canAttemptExams = canAttemptExamsDoc && !isRestricted,
            restrictedReason = if (isRestricted) reason else null
        )
    }

    private fun combineAccessControlStates(
        states: Collection<AccessControlState>,
        targetEmailKey: String
    ): AccessControlState {
        val cleanTarget = targetEmailKey.trim().lowercase(Locale.ROOT)
        if (isImmuneSuperOwner(cleanTarget)) {
            return AccessControlState(
                emailKey = cleanTarget,
                isDeleted = false,
                isBanned = false,
                isTempBlocked = false,
                isRestricted = false,
                canAttemptExams = true
            )
        }
        var deleted = false
        var banned = false
        var banReason = "Policy Violation"
        var tempBlocked = false
        var maxUntilMillis = 0L
        var durationLabel = "Temporary"
        var restricted = false
        var canAttempt = true
        var restrictedReason: String? = null
        var blockedEmail = cleanTarget

        for (st in states) {
            // Only combine states that match targetEmailKey (if targetEmailKey is known)
            val stEmail = st.emailKey.trim().lowercase(Locale.ROOT)
            if (cleanTarget.isNotBlank() && stEmail.isNotBlank() && stEmail != cleanTarget) {
                continue
            }

            if (st.isDeleted) {
                deleted = true
                if (stEmail.isNotBlank()) blockedEmail = stEmail
            }
            if (st.isBanned) {
                banned = true
                if (stEmail.isNotBlank()) blockedEmail = stEmail
                if (st.banReason.isNotBlank() && st.banReason != "Policy Violation") {
                    banReason = st.banReason
                }
            }
            if (st.isTempBlocked && st.isActivelyTempBlocked()) {
                tempBlocked = true
                if (stEmail.isNotBlank()) blockedEmail = stEmail
                if (st.suspensionUntilMillis > maxUntilMillis) {
                    maxUntilMillis = st.suspensionUntilMillis
                }
                if (st.suspensionDurationLabel.isNotBlank() && st.suspensionDurationLabel != "Temporary") {
                    durationLabel = st.suspensionDurationLabel
                }
                if (st.banReason.isNotBlank() && st.banReason != "Policy Violation") {
                    banReason = st.banReason
                }
            }
            if (st.isRestricted || !st.canAttemptExams) {
                restricted = true
                canAttempt = false
                if (!st.restrictedReason.isNullOrBlank()) {
                    restrictedReason = st.restrictedReason
                }
            }
        }

        return AccessControlState(
            emailKey = blockedEmail,
            isDeleted = deleted,
            deletedMessage = "Your AceYourExam account has been permanently deleted by Admin. You cannot log in or create an account with this Gmail ID.",
            isBanned = banned,
            banReason = banReason,
            isTempBlocked = tempBlocked,
            suspensionUntilMillis = if (tempBlocked) maxUntilMillis else 0L,
            suspensionDurationLabel = durationLabel,
            isRestricted = restricted,
            canAttemptExams = canAttempt,
            restrictedReason = restrictedReason
        )
    }

    /**
     * Pre-Login Gate (Rule 4):
     * Strictly verifies ONLY the account currently attempting to log in:
     * 1) user_access_control/{emailKey}
     * 2) banned_users/{emailKey}
     * 3) suspended_users/{emailKey}
     * 4) students/{uid} and users/{uid} (ONLY if that uid legitimately belongs to this email/user)
     */
    suspend fun checkUserAccessGateFromServer(
        rawEmail: String = "",
        rawUid: String = "",
        rawHandle: String = ""
    ): AccessControlState = withContext(Dispatchers.IO) {
        try {
            // First, stop any listeners/snapshots from a previous account so they never leak into this login attempt
            stopUserAccessControlListeners(preserveBlockState = false)

            val cleanHandle = rawHandle.removePrefix("@").trim().lowercase(Locale.ROOT)
            var emailKey = rawEmail.trim().lowercase(Locale.ROOT)
            var matchedUid = rawUid.trim()

            // If email is unknown, look up email from users/{matchedUid}
            if ((emailKey.isBlank() || !emailKey.contains("@")) && matchedUid.isNotBlank()) {
                val userDoc = try {
                    kotlinx.coroutines.withTimeoutOrNull(2000L) {
                        db.collection("users").document(matchedUid).get().await()
                    }
                } catch (_: Exception) { null }
                val docEmail = userDoc?.getString("lowercaseEmail") ?: userDoc?.getString("email")
                if (!docEmail.isNullOrBlank() && docEmail.contains("@")) {
                    emailKey = docEmail.trim().lowercase(Locale.ROOT)
                } else if (cleanHandle.isNotBlank()) {
                    emailKey = if (cleanHandle.contains("@")) cleanHandle else "$cleanHandle@gmail.com"
                }
            } else if (emailKey.isBlank() && cleanHandle.isNotBlank()) {
                emailKey = if (cleanHandle.contains("@")) cleanHandle else "$cleanHandle@gmail.com"
            }

            if (isImmuneSuperOwner(emailKey)) {
                val cleanOwnerState = AccessControlState(
                    emailKey = emailKey,
                    isDeleted = false,
                    isBanned = false,
                    isTempBlocked = false,
                    isRestricted = false,
                    canAttemptExams = true
                )
                _accessControlState.value = cleanOwnerState
                return@withContext cleanOwnerState
            }

            val states = mutableListOf<AccessControlState>()
            var uacExistsForEmail = false
            var uacStateForEmail: AccessControlState? = null
            var bannedUsersStateForEmail: AccessControlState? = null
            var suspendedUsersStateForEmail: AccessControlState? = null

            if (emailKey.isNotBlank()) {
                try {
                    val uacSnap = kotlinx.coroutines.withTimeoutOrNull(2000L) {
                        db.collection("user_access_control").document(emailKey).get().await()
                    }
                    if (uacSnap != null && uacSnap.exists()) {
                        uacExistsForEmail = true
                        val st = parseSingleDocAccessState("user_access_control:$emailKey", uacSnap, emailKey)
                        uacStateForEmail = st
                        states.add(st)
                        val uacUid = uacSnap.getString("uid")?.trim() ?: ""
                        if (uacUid.isNotBlank() && matchedUid.isBlank()) {
                            matchedUid = uacUid
                        }
                    }
                } catch (_: Exception) {}

                try {
                    val banSnap = kotlinx.coroutines.withTimeoutOrNull(2000L) {
                        db.collection("banned_users").document(emailKey).get().await()
                    }
                    if (banSnap != null && banSnap.exists()) {
                        val st = parseSingleDocAccessState("banned_users:$emailKey", banSnap, emailKey)
                        bannedUsersStateForEmail = st
                        states.add(st)
                    }
                } catch (_: Exception) {}

                try {
                    val suspSnap = kotlinx.coroutines.withTimeoutOrNull(2000L) {
                        db.collection("suspended_users").document(emailKey).get().await()
                    }
                    if (suspSnap != null && suspSnap.exists()) {
                        val st = parseSingleDocAccessState("suspended_users:$emailKey", suspSnap, emailKey)
                        suspendedUsersStateForEmail = st
                        states.add(st)
                    }
                } catch (_: Exception) {}
            }

            val emailCollectionsBlock = (uacStateForEmail?.isBlockedFromApp() == true) ||
                (bannedUsersStateForEmail?.isBlockedFromApp() == true) ||
                (suspendedUsersStateForEmail?.isBlockedFromApp() == true)

            if (matchedUid.isNotBlank() && (!uacExistsForEmail || emailCollectionsBlock)) {
                val otherOwnerSnap = try {
                    kotlinx.coroutines.withTimeoutOrNull(2000L) {
                        db.collection("user_access_control")
                            .whereEqualTo("uid", matchedUid)
                            .get()
                            .await()
                    }
                } catch (_: Exception) { null }
                val ownedByDifferentEmail = otherOwnerSnap?.documents?.any { doc ->
                    val docEm = (doc.getString("lowercaseEmail") ?: doc.getString("email") ?: doc.id)
                        .trim().lowercase(Locale.ROOT)
                    emailKey.isNotBlank() && docEm.isNotBlank() && docEm != emailKey
                } ?: false

                if (!ownedByDifferentEmail) {
                    try {
                        val stSnap = kotlinx.coroutines.withTimeoutOrNull(2000L) {
                            db.collection("students").document(matchedUid).get().await()
                        }
                        if (stSnap != null && stSnap.exists()) {
                            states.add(parseSingleDocAccessState("students:$matchedUid", stSnap, emailKey))
                        }
                    } catch (_: Exception) {}
                    try {
                        val usSnap = kotlinx.coroutines.withTimeoutOrNull(2000L) {
                            db.collection("users").document(matchedUid).get().await()
                        }
                        if (usSnap != null && usSnap.exists()) {
                            states.add(parseSingleDocAccessState("users:$matchedUid", usSnap, emailKey))
                        }
                    } catch (_: Exception) {}
                }
            }

            val combined = combineAccessControlStates(states, emailKey)
            if (combined.isBlockedFromApp()) {
                _accessControlState.value = combined
                performImmediateAdminAutoLogout(combined, emailKey, matchedUid)
            } else {
                // Explicitly clear any previous account's block state so this valid account can log in cleanly!
                _accessControlState.value = combined
            }
            combined
        } catch (e: Exception) {
            android.util.Log.w("AppRepository", "checkUserAccessGateFromServer error: ${e.message}")
            AccessControlState()
        }
    }

    private fun performImmediateAdminAutoLogout(
        blockState: AccessControlState,
        emailKeyInput: String = "",
        uidInput: String = ""
    ) {
        val emailKey = emailKeyInput.ifBlank { blockState.emailKey }.trim().lowercase(Locale.ROOT)
        if (isImmuneSuperOwner(emailKey)) {
            return
        }
        val uid = uidInput.trim()
        val authUid = com.example.util.GoogleAuthHelper.currentUser?.uid ?: ""

        // Detach all listeners and cached snapshots from the blocked account immediately
        // so that if the user tries to log in with a DIFFERENT account next, the old account's snapshots are gone!
        accessControlListeners.values.forEach {
            try { it.remove() } catch (_: Exception) {}
        }
        accessControlListeners.clear()
        accessControlSnapshots.clear()
        activeMonitoredEmailKey = ""
        activeMonitoredUid = ""

        // Lock the block state with the banned account's own emailKey for the Login screen banner
        _accessControlState.value = blockState.copy(emailKey = emailKey)

        // Immediately mark user logged out locally and clear all saved session IDs of the banned account
        _isGuestMode.value = true
        _isPasskeyVerified.value = false
        prefs.edit()
            .putBoolean("is_guest_mode", true)
            .putBoolean("has_assigned_sequential_uid", false)
            .remove("local_user_uid")
            .remove("google_signed_in_email")
            .remove("google_signed_in_name")
            .remove("last_access_control_email")
            .apply()

        try {
            com.google.firebase.auth.FirebaseAuth.getInstance().signOut()
        } catch (_: Throwable) {}

        com.example.util.GoogleAuthHelper.forceSignOutPreservingBlockState(context, this)

        repoScope.launch(Dispatchers.IO) {
            try {
                val logoutData = hashMapOf<String, Any>(
                    "aceYourExamLoggedIn" to false,
                    "isLoggedIn" to false,
                    "loggedInApps" to com.google.firebase.firestore.FieldValue.arrayRemove("AceYourExam"),
                    "lastLogoutAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                    "updatedAt" to System.currentTimeMillis()
                )
                if (emailKey.isNotBlank()) {
                    db.collection("user_access_control").document(emailKey).set(logoutData, SetOptions.merge())
                }
                if (uid.isNotBlank()) {
                    db.collection("students").document(uid).set(logoutData, SetOptions.merge())
                    db.collection("users").document(uid).set(logoutData, SetOptions.merge())
                }
                if (authUid.isNotBlank() && authUid != uid) {
                    db.collection("students").document(authUid).set(logoutData, SetOptions.merge())
                    db.collection("users").document(authUid).set(logoutData, SetOptions.merge())
                }
            } catch (e: Exception) {
                android.util.Log.w("AppRepository", "performImmediateAdminAutoLogout sync error: ${e.message}")
            }
        }
    }

    fun clearAccessControlBlockNotice() {
        _accessControlState.value = AccessControlState()
    }

    fun syncUserAccessControlOnLogin(
        uid: String,
        email: String,
        displayName: String,
        photoUrl: String? = null
    ) {
        repoScope.launch(Dispatchers.IO) {
            try {
                val cleanEmail = email.trim()
                val lowercaseEmail = if (cleanEmail.isNotBlank() && cleanEmail.contains("@")) {
                    cleanEmail.lowercase(Locale.ROOT)
                } else {
                    resolveCurrentEmailKey(cleanEmail, uid)
                }

                // Check server gate before writing loggedIn = true so we never overwrite a ban/delete
                val gateState = checkUserAccessGateFromServer(
                    rawEmail = lowercaseEmail,
                    rawUid = uid,
                    rawHandle = _userHandle.value
                )
                if (gateState.isBlockedFromApp()) {
                    return@launch
                }

                if (lowercaseEmail.isNotBlank()) {
                    prefs.edit().putString("last_access_control_email", lowercaseEmail).apply()
                }

                // Attach real-time listeners for this verified logged-in account
                startUserAccessControlRealtimeListener(lowercaseEmail, uid)

                val accessData = hashMapOf<String, Any>(
                    "uid" to uid,
                    "email" to (if (cleanEmail.isNotBlank()) cleanEmail else lowercaseEmail),
                    "lowercaseEmail" to lowercaseEmail,
                    "name" to displayName,
                    "displayName" to displayName,
                    "photoUrl" to (photoUrl ?: ""),
                    "appName" to "AceYourExam",
                    "isAceYourExamRegistered" to true,
                    "aceYourExamRegistered" to true,
                    "aceYourExamLoggedIn" to true,
                    "isLoggedIn" to true,
                    "registeredApps" to com.google.firebase.firestore.FieldValue.arrayUnion("AceYourExam"),
                    "loggedInApps" to com.google.firebase.firestore.FieldValue.arrayUnion("AceYourExam"),
                    "lastLoginAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                    "updatedAt" to System.currentTimeMillis()
                )

                if (lowercaseEmail.isNotBlank()) {
                    db.collection("user_access_control").document(lowercaseEmail).set(accessData, SetOptions.merge())
                }
                if (uid.isNotBlank()) {
                    db.collection("students").document(uid).set(accessData, SetOptions.merge())
                    db.collection("users").document(uid).set(accessData, SetOptions.merge())
                }
            } catch (e: Exception) {
                android.util.Log.w("AppRepository", "syncUserAccessControlOnLogin error: ${e.message}")
            }
        }
    }

    fun syncUserAccessControlOnLogout(uid: String, email: String, onComplete: (() -> Unit)? = null) {
        repoScope.launch(Dispatchers.IO) {
            try {
                val lowercaseEmail = resolveCurrentEmailKey(email, uid)

                val logoutData = hashMapOf<String, Any>(
                    "aceYourExamLoggedIn" to false,
                    "isLoggedIn" to false,
                    "loggedInApps" to com.google.firebase.firestore.FieldValue.arrayRemove("AceYourExam"),
                    "lastLogoutAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                )

                if (lowercaseEmail.isNotBlank()) {
                    db.collection("user_access_control").document(lowercaseEmail).set(logoutData, SetOptions.merge())
                }
                if (uid.isNotBlank()) {
                    db.collection("students").document(uid).set(logoutData, SetOptions.merge())
                    db.collection("users").document(uid).set(logoutData, SetOptions.merge())
                }
            } catch (e: Exception) {
                android.util.Log.w("AppRepository", "syncUserAccessControlOnLogout error: ${e.message}")
            } finally {
                stopUserAccessControlListeners(preserveBlockState = true)
                withContext(Dispatchers.Main) {
                    onComplete?.invoke()
                }
            }
        }
    }

    fun stopUserAccessControlListeners(preserveBlockState: Boolean = false) {
        accessControlListeners.values.forEach {
            try { it.remove() } catch (_: Exception) {}
        }
        accessControlListeners.clear()
        accessControlSnapshots.clear()
        activeMonitoredEmailKey = ""
        activeMonitoredUid = ""
        if (!preserveBlockState) {
            _accessControlState.value = AccessControlState()
        }
    }

    private fun reevaluateAllAccessControlSnapshots() {
        val currentEmailKey = activeMonitoredEmailKey.ifBlank { resolveCurrentEmailKey() }
        if (isImmuneSuperOwner(currentEmailKey)) {
            _accessControlState.value = AccessControlState(emailKey = currentEmailKey, canAttemptExams = true)
            return
        }
        // Check if primary user_access_control:{currentEmailKey} exists and is NOT blocked
        val uacKey = "user_access_control:$currentEmailKey"
        val uacSnap = accessControlSnapshots[uacKey]
        val uacState = if (uacSnap != null && uacSnap.exists()) {
            parseSingleDocAccessState(uacKey, uacSnap, currentEmailKey)
        } else null
        val banSnap = accessControlSnapshots["banned_users:$currentEmailKey"]
        val banState = if (banSnap != null && banSnap.exists()) {
            parseSingleDocAccessState("banned_users:$currentEmailKey", banSnap, currentEmailKey)
        } else null
        val suspSnap = accessControlSnapshots["suspended_users:$currentEmailKey"]
        val suspState = if (suspSnap != null && suspSnap.exists()) {
            parseSingleDocAccessState("suspended_users:$currentEmailKey", suspSnap, currentEmailKey)
        } else null

        val emailDocsExplicitlyUnblocked = uacState != null &&
            !uacState.isBlockedFromApp() &&
            banState?.isBlockedFromApp() != true &&
            suspState?.isBlockedFromApp() != true

        val states = accessControlSnapshots.entries.mapNotNull { (key, snap) ->
            if (emailDocsExplicitlyUnblocked && (key.startsWith("students:") || key.startsWith("users:"))) {
                // If user_access_control/{emailKey} exists and explicitly shows this email is NOT blocked,
                // ignore any stale/collided ban flags on students/{uid} or users/{uid}.
                null
            } else {
                parseSingleDocAccessState(key, snap, currentEmailKey)
            }
        }
        val combined = combineAccessControlStates(states, currentEmailKey)
        _accessControlState.value = combined

        if (combined.isBlockedFromApp()) {
            val isCurrentlyActiveSession = !_isGuestMode.value ||
                com.example.util.GoogleAuthHelper.isLoggedIn ||
                com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null
            if (isCurrentlyActiveSession) {
                performImmediateAdminAutoLogout(
                    blockState = combined,
                    emailKeyInput = combined.emailKey.ifBlank { currentEmailKey },
                    uidInput = activeMonitoredUid.ifBlank { getEffectiveUserId() }
                )
            }
        }
    }

    private fun attachSingleAccessDocListener(
        key: String,
        docRef: com.google.firebase.firestore.DocumentReference
    ) {
        if (accessControlListeners.containsKey(key)) return
        val reg = docRef.addSnapshotListener { snapshot, error ->
            if (error != null) return@addSnapshotListener
            if (snapshot != null && snapshot.exists()) {
                accessControlSnapshots[key] = snapshot
                syncEntitlementsFromDocSnapshot(snapshot)

                // If users/{uid} or students/{uid} reveals the user's email, dynamically attach email listeners too
                val discoveredEmail = (snapshot.getString("lowercaseEmail") ?: snapshot.getString("email"))
                    ?.trim()?.lowercase(Locale.ROOT)
                if (!discoveredEmail.isNullOrBlank() && discoveredEmail.contains("@")) {
                    if (activeMonitoredEmailKey.isBlank()) {
                        activeMonitoredEmailKey = discoveredEmail
                        attachEmailBasedAccessListeners(discoveredEmail)
                    }
                }
            } else {
                accessControlSnapshots.remove(key)
            }
            reevaluateAllAccessControlSnapshots()
        }
        accessControlListeners[key] = reg
    }

    private fun attachEmailBasedAccessListeners(emailKey: String) {
        val clean = emailKey.trim().lowercase(Locale.ROOT)
        if (clean.isBlank()) return
        attachSingleAccessDocListener(
            "user_access_control:$clean",
            db.collection("user_access_control").document(clean)
        )
        attachSingleAccessDocListener(
            "banned_users:$clean",
            db.collection("banned_users").document(clean)
        )
        attachSingleAccessDocListener(
            "suspended_users:$clean",
            db.collection("suspended_users").document(clean)
        )
    }

    fun startUserAccessControlRealtimeListener(rawEmail: String = "", rawUid: String = "") {
        val explicitUid = rawUid.trim()
        val hasAssignedUid = prefs.getBoolean("has_assigned_sequential_uid", false)
        val resolvedUid = if (explicitUid.isNotBlank()) {
            explicitUid
        } else if (hasAssignedUid) {
            getEffectiveUserId().trim()
        } else {
            ""
        }
        val authUid = com.example.util.GoogleAuthHelper.currentUser?.uid?.trim() ?: ""
        val resolvedEmail = resolveCurrentEmailKey(rawEmail, resolvedUid)

        // If switching to a different email or UID, clear previous account's listeners & snapshots first!
        val emailChanged = resolvedEmail.isNotBlank() &&
            activeMonitoredEmailKey.isNotBlank() &&
            resolvedEmail != activeMonitoredEmailKey
        val uidChanged = resolvedUid.isNotBlank() &&
            activeMonitoredUid.isNotBlank() &&
            resolvedUid != activeMonitoredUid
        if (emailChanged || uidChanged) {
            stopUserAccessControlListeners(preserveBlockState = false)
        }

        if (resolvedEmail.isNotBlank()) {
            activeMonitoredEmailKey = resolvedEmail
            prefs.edit().putString("last_access_control_email", resolvedEmail).apply()
            attachEmailBasedAccessListeners(resolvedEmail)
        }

        if (resolvedUid.isNotBlank()) {
            activeMonitoredUid = resolvedUid
            attachSingleAccessDocListener(
                "students:$resolvedUid",
                db.collection("students").document(resolvedUid)
            )
            attachSingleAccessDocListener(
                "users:$resolvedUid",
                db.collection("users").document(resolvedUid)
            )
        }

        if (authUid.isNotBlank() && authUid != resolvedUid) {
            attachSingleAccessDocListener(
                "students:$authUid",
                db.collection("students").document(authUid)
            )
            attachSingleAccessDocListener(
                "users:$authUid",
                db.collection("users").document(authUid)
            )
        }
    }

    fun syncUserDataToFirestore() {
        repoScope.launch(Dispatchers.IO) {
            try {
                // Never sync or overwrite if blocked by Admin or while restoring an existing user's session on login!
                if (_accessControlState.value.isBlockedFromApp() || isRestoringUserSession) return@launch

                val cleanHandle = _userHandle.value.trim()
                val email = resolveCurrentEmailKey()
                val authUid = (com.example.util.GoogleAuthHelper.currentUser?.uid
                    ?: prefs.getString("authenticated_user_uid", "")
                    ?: "").trim()

                // Never create fake unauthenticated guest records in Firestore when user has not signed in
                val hasVerifiedProfile = !_isGuestMode.value ||
                    com.example.util.GoogleAuthHelper.isLoggedIn ||
                    email.isNotBlank() ||
                    _isPhoneVerified.value ||
                    (cleanHandle.isNotBlank() && cleanHandle != "@student_aye" && cleanHandle != "@student")
                if (!hasVerifiedProfile) return@launch

                val uid = if (!prefs.getBoolean("has_assigned_sequential_uid", false)) {
                    resolveAndMigrateSequentialUid(
                        email = email,
                        authUid = authUid,
                        handle = cleanHandle
                    )
                } else {
                    getEffectiveUserId()
                }
                val numericUid = uid.toLongOrNull() ?: 1L
                setSequentialUid(numericUid)

                // Safeguard: If in-memory diamonds is 0 (e.g., right after login) but scoped prefs for this UID/email has > 0
                // and user did NOT spend down to 0, restore the scoped balance before syncing so we NEVER overwrite cloud diamonds with 0!
                if (_userDiamonds.value == 0 && !wasScopedDiamondsSpentToZero(uid, email)) {
                    val savedScopedExact = readScopedDiamondsExact(uid, email)
                    if (savedScopedExact > 0.0) {
                        saveScopedDiamondsState(
                            exact = savedScopedExact,
                            updatedAtMs = readScopedDiamondsUpdatedAt(uid, email).takeIf { it > 0L } ?: System.currentTimeMillis(),
                            uid = uid,
                            email = email
                        )
                    }
                }

                val allAttempts = _testAttempts.value.filter { !it.isSuspectedCheat }
                val totalTestPointsInt = allAttempts.sumOf { (it.totalQuestions * 25.0) / 100.0 }.toInt()
                val totalQuestionsCount = allAttempts.sumOf { it.totalQuestions }
                val totalAttemptedCount = allAttempts.sumOf { (it.correctCount + it.incorrectCount).coerceIn(0, it.totalQuestions) }
                val totalUnattemptedCount = allAttempts.sumOf { (it.totalQuestions - (it.correctCount + it.incorrectCount)).coerceAtLeast(0) }
                val avgAccInt = if (allAttempts.isNotEmpty()) {
                    allAttempts.map { it.accuracyPercentage }.average().toInt().coerceIn(0, 100)
                } else 92

                val myBlockedSet = prefs.getStringSet("blocked_users_set_$uid", emptySet()) ?: emptySet()
                val nowMs = System.currentTimeMillis()
                val diamondsUpdatedAtMs = readScopedDiamondsUpdatedAt(uid, email).takeIf { it > 0L } ?: nowMs

                val docData = hashMapOf<String, Any>(
                    "uid" to uid,
                    "userId" to uid,
                    "studentId" to uid,
                    "userDigit" to numericUid,
                    "name" to _userName.value,
                    "displayName" to _userName.value,
                    "handle" to _userHandle.value,
                    "handleLower" to _userHandle.value.removePrefix("@").trim().lowercase(),
                    "email" to email,
                    "emailLower" to email.trim().lowercase(Locale.ROOT),
                    "phone" to _userPhone.value,
                    "phoneNumber" to _userPhone.value,
                    "phoneVerified" to _isPhoneVerified.value,
                    "passkey" to _passkey.value,
                    "targetExam" to _userGoal.value,
                    "streak" to _userStreak.value,
                    "highestStreak" to _highestStreak.value,
                    "bestStreak" to _highestStreak.value,
                    "streakDates" to _streakDates.value.toList(),
                    "lastStreakClaimDate" to (getScopedLastClaimDate(uid) ?: _streakDates.value.maxOrNull() ?: ""),
                    "restDates" to _restDates.value.toList(),
                    "dailyNotes" to _dailyNotes.value,
                    "diamonds" to _userDiamonds.value,
                    "diamondsExact" to _userDiamondsExact.value,
                    "diamondsSpentToZero" to wasScopedDiamondsSpentToZero(uid, email),
                    "diamondsV3Reset" to true,
                    "diamondsUpdatedAt" to diamondsUpdatedAtMs,
                    "unlockedDinoChars" to _unlockedDinoCharIds.value.toList(),
                    "testPoints" to totalTestPointsInt,
                    "points" to totalTestPointsInt,
                    "totalTestScore" to allAttempts.sumOf { it.score.coerceAtLeast(0.0) },
                    "totalTestsAttempted" to allAttempts.size,
                    "totalQuestionsInTests" to totalQuestionsCount,
                    "totalAttemptedQuestions" to totalAttemptedCount,
                    "totalUnattemptedQuestions" to totalUnattemptedCount,
                    "accuracyPercentage" to avgAccInt,
                    "profileBgColor" to _userProfileBgColor.value,
                    "bgThemeIndex" to _userBgThemeIndex.value,
                    "avatarCropMode" to _userAvatarCropMode.value,
                    "userCharId" to _userCharId.value,
                    "userPoseIndex" to _userPoseIndex.value,
                    "bio" to _userBio.value,
                    "joinedDate" to _joinedDate.value,
                    "avatarId" to _userAvatarId.value,
                    "avatarUrl" to (_userAvatarUrl.value ?: ""),
                    "photoUrl" to (_userAvatarUrl.value ?: ""),
                    "streakProtectorCount" to _streakProtectorCount.value,
                    "studyMedium" to _studyMedium.value,
                    "referralCode" to getOrGenerateReferralCode(),
                    "dailyStudyTargetMinutes" to _dailyStudyTargetMinutes.value,
                    "todayStudyDate" to SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
                    "todayStudySeconds" to _todayStudySeconds.value,
                    "todayStudyMinutes" to _todayStudyMinutes.value,
                    "subjectMinutes" to _subjectMinutesMap.value,
                    "blockedUsers" to myBlockedSet.toList(),
                    "isOnline" to _isAppInForeground.value,
                    "isLoggedIn" to !_isGuestMode.value,
                    "aceYourExamLoggedIn" to !_isGuestMode.value,
                    "app" to "AceYourExam",
                    "appName" to "AceYourExam",
                    "loggedInApps" to com.google.firebase.firestore.FieldValue.arrayUnion("AceYourExam"),
                    "unlockedFolderIds" to _unlockedFolderIds.value.toList(),
                    "purchasedTestIds" to _purchasedTestIds.value.toList(),
                    "revokedTestIds" to _revokedTestIds.value.toList(),
                    "revokedFolderIds" to _revokedFolderIds.value.toList(),
                    "accessExpiryTimestamps" to _accessExpiryTimestamps.value,
                    "isTakingTest" to isUserInDoNotDisturbTestMode(),
                    "lastSeenAt" to nowMs,
                    "lastLoginAt" to nowMs,
                    "lastActive" to Timestamp.now(),
                    "updatedAt" to nowMs
                )
                if (email.isNotBlank()) {
                    docData["email"] = email
                    docData["lowercaseEmail"] = email
                    docData["gmail"] = email
                }
                if (authUid.isNotBlank()) {
                    docData["authUid"] = authUid
                }

                db.collection("users").document(uid)
                    .set(docData, SetOptions.merge())
                db.collection("students").document(uid)
                    .set(docData, SetOptions.merge())

                if (isValidRealEmail(email)) {
                    val cleanEmail = email.trim().lowercase(Locale.ROOT)
                    val uacData = hashMapOf<String, Any>(
                        "email" to cleanEmail,
                        "lowercaseEmail" to cleanEmail,
                        "gmail" to cleanEmail,
                        "uid" to uid,
                        "userId" to uid,
                        "studentId" to uid,
                        "userDigit" to numericUid,
                        "authUid" to authUid,
                        "name" to _userName.value,
                        "displayName" to _userName.value,
                        "handle" to _userHandle.value,
                        "phone" to _userPhone.value,
                        "diamonds" to _userDiamonds.value,
                        "diamondsExact" to _userDiamondsExact.value,
                        "diamondsUpdatedAt" to diamondsUpdatedAtMs,
                        "isLoggedIn" to !_isGuestMode.value,
                        "aceYourExamLoggedIn" to !_isGuestMode.value,
                        "loggedInApps" to com.google.firebase.firestore.FieldValue.arrayUnion("AceYourExam"),
                        "lastSeenAt" to nowMs,
                        "lastLoginAt" to nowMs,
                        "lastActive" to Timestamp.now(),
                        "updatedAt" to nowMs
                    )
                    db.collection("user_access_control").document(cleanEmail).set(uacData, SetOptions.merge())
                }

                if (!_isGuestMode.value) {
                    startUserAccessControlRealtimeListener(email, uid)
                }
            } catch (e: Exception) {
                android.util.Log.w("AppRepository", "syncUserDataToFirestore: ${e.message}")
            }
        }
    }

    private val _isAppInForeground = MutableStateFlow(true)
    private val _isTakingTest = MutableStateFlow(false)
    val isTakingTest: StateFlow<Boolean> = _isTakingTest.asStateFlow()

    fun setIsTakingTest(active: Boolean) {
        _isTakingTest.value = active
        try {
            val uid = getEffectiveUserId()
            if (uid.isNotBlank()) {
                db.collection("users").document(uid).set(
                    mapOf("isTakingTest" to active, "updatedAt" to System.currentTimeMillis()),
                    SetOptions.merge()
                )
            }
        } catch (_: Exception) {}
    }

    fun isUserInDoNotDisturbTestMode(): Boolean {
        val focusRunning = _savedFocusIsRunning.value && _focusEndTimestampMs.value > System.currentTimeMillis()
        return _isTakingTest.value || focusRunning
    }

    fun setUserOnlineStatus(online: Boolean) {
        // NOTE: Do NOT mutate _isAppInForeground here! Only MainActivity onResume/onPause/onStop
        // may control _isAppInForeground so background heartbeats never trigger study time counting.
        repoScope.launch(Dispatchers.IO) {
            try {
                if (_accessControlState.value.isBlockedFromApp()) return@launch
                val uid = getEffectiveUserId()
                if (uid.isNotBlank()) {
                    val nowMs = System.currentTimeMillis()
                    db.collection("users").document(uid).set(
                        mapOf(
                            "isOnline" to online,
                            "lastSeenAt" to nowMs,
                            "updatedAt" to nowMs
                        ),
                        SetOptions.merge()
                    )
                }
            } catch (_: Exception) {}
        }
    }

    private var userDataListenerReg: com.google.firebase.firestore.ListenerRegistration? = null
    private var purchasedTestsListenerReg: com.google.firebase.firestore.ListenerRegistration? = null
    private var userAccessControlListenerReg: com.google.firebase.firestore.ListenerRegistration? = null
    private var userEmailQueryListenerReg: com.google.firebase.firestore.ListenerRegistration? = null
    private val _examFoldersGlobalLockMap = MutableStateFlow<Map<String, Boolean>>(emptyMap())

    fun startListeningToUserData() {
        try {
            val uid = getEffectiveUserId()
            userDataListenerReg?.remove()
            purchasedTestsListenerReg?.remove()
            userAccessControlListenerReg?.remove()
            userEmailQueryListenerReg?.remove()

            val emailKey = resolveCurrentEmailKey()
            if (isValidRealEmail(emailKey)) {
                userAccessControlListenerReg = db.collection("user_access_control").document(emailKey)
                    .addSnapshotListener { uacSnap, uacErr ->
                        if (uacErr == null && uacSnap != null && uacSnap.exists()) {
                            syncEntitlementsFromDocSnapshot(uacSnap)
                        }
                    }

                userEmailQueryListenerReg = db.collection("users")
                    .whereEqualTo("email", emailKey)
                    .addSnapshotListener { uSnap, uErr ->
                        if (uErr == null && uSnap != null && !uSnap.isEmpty) {
                            for (doc in uSnap.documents) {
                                syncEntitlementsFromDocSnapshot(doc)
                            }
                        }
                    }
            }

            purchasedTestsListenerReg = db.collection("users").document(uid).collection("purchased_tests")
                .addSnapshotListener { subSnap, subErr ->
                    if (subErr != null || subSnap == null) return@addSnapshotListener
                    val ids = subSnap.documents.map { it.id }.filter { it.isNotBlank() }.toSet()
                    if (ids.isNotEmpty()) {
                        val merged = _purchasedTestIds.value + ids
                        if (merged != _purchasedTestIds.value) {
                            _purchasedTestIds.value = merged
                            prefs.edit().putStringSet("purchased_test_ids_set", merged).apply()
                        }
                    }
                }

            userDataListenerReg = db.collection("users").document(uid)
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null || !snapshot.exists()) return@addSnapshotListener
                    if (snapshot.id != getEffectiveUserId()) return@addSnapshotListener
                    val remotePass = snapshot.getString("passkey")
                    if (!remotePass.isNullOrBlank() && remotePass != _passkey.value) {
                        _passkey.value = remotePass
                        prefs.edit().putString("passkey", remotePass).apply()
                    }
                    val remoteName = snapshot.getString("name")
                    if (!remoteName.isNullOrBlank() && remoteName != _userName.value) {
                        _userName.value = remoteName
                        prefs.edit().putString("user_name", remoteName).apply()
                    }
                    val remoteHandle = snapshot.getString("handle")
                    if (!remoteHandle.isNullOrBlank() && remoteHandle != _userHandle.value) {
                        _userHandle.value = remoteHandle
                        prefs.edit().putString("user_handle", remoteHandle).apply()
                    }
                    val remotePhone = snapshot.getString("phone") ?: snapshot.getString("phoneNumber")
                    if (!remotePhone.isNullOrBlank() && remotePhone != _userPhone.value) {
                        _userPhone.value = remotePhone
                        _isPhoneVerified.value = true
                        prefs.edit()
                            .putString("user_phone", remotePhone)
                            .putBoolean("user_phone_verified", true)
                            .apply()
                    }
                    val remoteGoal = snapshot.getString("targetExam")
                    if (!remoteGoal.isNullOrBlank() && remoteGoal != _userGoal.value) {
                        _userGoal.value = remoteGoal
                        prefs.edit().putString("user_goal", remoteGoal).apply()
                    }
                    val remoteBio = snapshot.getString("bio")
                    if (!remoteBio.isNullOrBlank() && remoteBio != _userBio.value) {
                        _userBio.value = remoteBio
                        prefs.edit().putString("user_bio", remoteBio).apply()
                    }
                    val remoteJoined = snapshot.getString("joinedDate")
                    if (!remoteJoined.isNullOrBlank() && remoteJoined != _joinedDate.value) {
                        _joinedDate.value = remoteJoined
                        prefs.edit().putString("user_joined_date", remoteJoined).apply()
                    }
                    // Dynamic Diamonds, Unlocked Characters, and Purchased Tests sync (from AdminX or cloud)
                    val remoteUnlockedList = snapshot.get("unlockedDinoChars") as? List<*>
                    if (remoteUnlockedList != null) {
                        val remoteUnlockedSet = remoteUnlockedList.mapNotNull { (it as? Number)?.toInt() ?: it?.toString()?.toIntOrNull() }.toSet()
                        if (remoteUnlockedSet.isNotEmpty()) {
                            val mergedUnlocked = _unlockedDinoCharIds.value + remoteUnlockedSet
                            if (mergedUnlocked != _unlockedDinoCharIds.value) {
                                _unlockedDinoCharIds.value = mergedUnlocked
                                prefs.edit().putStringSet("unlocked_dino_char_ids", mergedUnlocked.map { it.toString() }.toSet()).apply()
                            }
                        }
                    }

                    val remoteDiamondsUpdatedAt = snapshot.getSafeTimestamp("diamondsUpdatedAt")
                    val localDiamondsUpdatedAt = readScopedDiamondsUpdatedAt(uid, emailKey)
                    val parsedDiamondsExact = parseDocDiamondsExact(snapshot)

                    if (parsedDiamondsExact != null && parsedDiamondsExact >= 0.0) {
                        val nowSnapMs = System.currentTimeMillis()
                        val inLocalMutationCooldown = (nowSnapMs - lastLocalDiamondMutationMs) < 5000L &&
                            remoteDiamondsUpdatedAt < lastLocalDiamondMutationMs
                        val adminExplicitReset = snapshot.getBoolean("adminResetDiamonds") == true
                        val remoteSpentToZero = snapshot.getBoolean("diamondsSpentToZero") == true
                        if (!inLocalMutationCooldown) {
                            val cleanExact = parsedDiamondsExact.coerceAtLeast(0.0)
                            val cleanInt = cleanExact.toInt()
                            // Never let a stale remote 0 overwrite a positive local balance unless Admin explicitly reset it or user spent to zero with newer timestamp
                            val isStaleZeroOverwrite = cleanInt == 0 &&
                                _userDiamonds.value > 0 &&
                                !adminExplicitReset &&
                                !(remoteSpentToZero && remoteDiamondsUpdatedAt > localDiamondsUpdatedAt)
                            val shouldAcceptRemote = !isStaleZeroOverwrite && (
                                (_userDiamonds.value == 0 && cleanInt > 0 && !wasScopedDiamondsSpentToZero(uid, emailKey)) ||
                                    (cleanInt > _userDiamonds.value && remoteDiamondsUpdatedAt >= localDiamondsUpdatedAt) ||
                                    (remoteDiamondsUpdatedAt > localDiamondsUpdatedAt && (cleanInt > 0 || remoteSpentToZero || adminExplicitReset))
                                )
                            if (shouldAcceptRemote && (cleanInt != _userDiamonds.value || Math.abs(cleanExact - _userDiamondsExact.value) >= 0.01)) {
                                val effectiveTs = if (remoteDiamondsUpdatedAt > 0L) remoteDiamondsUpdatedAt else maxOf(localDiamondsUpdatedAt, nowSnapMs)
                                saveScopedDiamondsState(
                                    exact = cleanExact,
                                    updatedAtMs = effectiveTs,
                                    uid = uid,
                                    email = emailKey,
                                    spentToZero = (cleanInt == 0 && (remoteSpentToZero || adminExplicitReset))
                                )
                                com.example.widget.WidgetHelper.updateAllWidgets(context)
                            } else if (_userDiamonds.value > 0 && cleanInt == 0 && !adminExplicitReset && !remoteSpentToZero) {
                                // Repair remote doc if it accidentally had 0 while user has positive balance
                                val repairTs = maxOf(localDiamondsUpdatedAt, nowSnapMs)
                                val repairMap = mapOf(
                                    "diamonds" to _userDiamonds.value,
                                    "diamondsExact" to _userDiamondsExact.value,
                                    "diamondsUpdatedAt" to repairTs
                                )
                                db.collection("users").document(uid).set(repairMap, SetOptions.merge())
                                db.collection("students").document(uid).set(repairMap, SetOptions.merge())
                            }
                        }
                    }

                    syncEntitlementsFromDocSnapshot(snapshot)
                    val isRecentLocalAppearanceEdit =
                        (System.currentTimeMillis() - lastLocalAppearanceMutationMs) < 15_000L ||
                            snapshot.metadata.hasPendingWrites()
                    if (!isRecentLocalAppearanceEdit) {
                        val remoteChar = snapshot.getLong("userCharId")?.toInt()
                        if (remoteChar != null && remoteChar != _userCharId.value && (remoteChar == 0 || remoteChar in _unlockedDinoCharIds.value)) {
                            _userCharId.value = remoteChar
                            prefs.edit().putInt("user_char_id", remoteChar).apply()
                        }
                        val remotePose = snapshot.getLong("userPoseIndex")?.toInt()
                        if (remotePose != null && remotePose != _userPoseIndex.value) {
                            _userPoseIndex.value = remotePose
                            prefs.edit().putInt("user_pose_index", remotePose).apply()
                        }
                        val remoteBg = snapshot.getLong("profileBgColor")
                        if (remoteBg != null && remoteBg != _userProfileBgColor.value) {
                            _userProfileBgColor.value = remoteBg
                            prefs.edit().putLong("user_profile_bg_color", remoteBg).apply()
                        }
                        val remoteBgIndex = snapshot.getLong("bgThemeIndex")?.toInt()
                        if (remoteBgIndex != null && remoteBgIndex in 1..6 && remoteBgIndex != _userBgThemeIndex.value) {
                            _userBgThemeIndex.value = remoteBgIndex
                            prefs.edit().putInt("user_bg_theme_index", remoteBgIndex).apply()
                        }
                        val remoteCropMode = snapshot.getString("avatarCropMode")
                        if (!remoteCropMode.isNullOrBlank() && remoteCropMode != _userAvatarCropMode.value) {
                            val cleanMode = when(remoteCropMode.lowercase()) { "half" -> "half"; "face" -> "face"; else -> "full" }
                            _userAvatarCropMode.value = cleanMode
                            prefs.edit().putString("user_avatar_crop_mode", cleanMode).apply()
                        }
                    }
                    val snapUid = snapshot.id.ifBlank { getEffectiveUserId() }
                    if (activeStreakUid != snapUid) {
                        reloadScopedStreakForUid(snapUid)
                    }
                    val remoteProtectors = snapshot.getLong("streakProtectorCount")?.toInt()
                    if (remoteProtectors != null && remoteProtectors >= 0 && remoteProtectors != _streakProtectorCount.value) {
                        _streakProtectorCount.value = remoteProtectors
                    }
                    val remoteRestDates = snapshot.get("restDates") as? List<*>
                    if (remoteRestDates != null) {
                        val restStrings = remoteRestDates.mapNotNull { it?.toString() }.toSet()
                        val mergedRest = readScopedRestDates(snapUid).toMutableSet()
                        mergedRest.addAll(restStrings)
                        _restDates.value = mergedRest
                    }
                    val remoteStreakDates = snapshot.get("streakDates") as? List<*>
                    var resolvedLastClaim = getScopedLastClaimDate(snapUid)
                    val remoteLastClaim = snapshot.getString("lastStreakClaimDate")?.takeIf { it.isNotBlank() }
                    if (!remoteLastClaim.isNullOrBlank() && (resolvedLastClaim == null || remoteLastClaim > resolvedLastClaim)) {
                        resolvedLastClaim = remoteLastClaim
                    }
                    if (remoteStreakDates != null) {
                        val dateStrings = remoteStreakDates.mapNotNull { it?.toString() }.toSet()
                        val mergedDates = readScopedStreakDates(snapUid).toMutableSet()
                        mergedDates.addAll(dateStrings)
                        _streakDates.value = mergedDates
                        val latestDate = mergedDates.maxOrNull()
                        if (!latestDate.isNullOrBlank() && (resolvedLastClaim == null || latestDate > resolvedLastClaim)) {
                            resolvedLastClaim = latestDate
                        }
                    }
                    val computedFromDates = computeActiveStreakFromDates(_streakDates.value, _restDates.value)
                    val remoteStreak = snapshot.getLong("streak")?.toInt()?.coerceAtLeast(1)
                    val todayStrForSnap = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    val isRemoteContinuous = resolvedLastClaim == null ||
                        resolvedLastClaim == todayStrForSnap ||
                        isStreakContinuousBetween(resolvedLastClaim, todayStrForSnap, consumeProtectorsIfNeeded = false)
                    val effectiveStreak = when {
                        !isRemoteContinuous -> 1
                        _streakDates.value.isNotEmpty() -> maxOf(remoteStreak ?: 1, computedFromDates)
                        else -> remoteStreak ?: readScopedStreakCount(snapUid)
                    }.coerceAtLeast(1)
                    _userStreak.value = effectiveStreak

                    val remoteHighest = ((snapshot.get("highestStreak") as? Number)?.toInt()
                        ?: (snapshot.get("bestStreak") as? Number)?.toInt())?.coerceAtLeast(1)
                    val effectiveHighest = maxOf(readScopedHighestStreak(snapUid), remoteHighest ?: 1, effectiveStreak)
                    _highestStreak.value = effectiveHighest

                    saveScopedStreakState(
                        uid = snapUid,
                        streak = effectiveStreak,
                        highest = effectiveHighest,
                        dates = _streakDates.value,
                        restDates = _restDates.value,
                        lastClaimDate = resolvedLastClaim,
                        protectors = _streakProtectorCount.value
                    )
                    val remoteDailyNotes = snapshot.get("dailyNotes") as? Map<*, *>
                    if (remoteDailyNotes != null) {
                        val noteMap = mutableMapOf<String, String>()
                        remoteDailyNotes.forEach { (k, v) ->
                            if (k != null && v != null) noteMap[k.toString()] = v.toString()
                        }
                        if (noteMap.isNotEmpty()) {
                            val merged = _dailyNotes.value.toMutableMap()
                            merged.putAll(noteMap)
                            _dailyNotes.value = merged
                            try {
                                val obj = org.json.JSONObject()
                                merged.forEach { (k, v) -> obj.put(k, v) }
                                prefs.edit().putString("user_daily_notes_json", obj.toString()).apply()
                            } catch (_: Exception) {}
                        }
                    }
                    val remoteAvId = snapshot.getString("avatarId")
                    if (!remoteAvId.isNullOrBlank() && remoteAvId != _userAvatarId.value) {
                        _userAvatarId.value = remoteAvId
                        prefs.edit().putString("user_avatar_id", remoteAvId).apply()
                    }
                    val remoteAvUrl = snapshot.getString("avatarUrl")
                    if (remoteAvUrl != _userAvatarUrl.value) {
                        _userAvatarUrl.value = remoteAvUrl
                        prefs.edit().putString("user_avatar_url", remoteAvUrl ?: "").apply()
                    }
                    val remoteTarget = snapshot.getLong("dailyStudyTargetMinutes")?.toInt()
                    if (remoteTarget != null && remoteTarget > 0 && remoteTarget != _dailyStudyTargetMinutes.value) {
                        _dailyStudyTargetMinutes.value = remoteTarget
                        prefs.edit().putInt("daily_study_target_minutes", remoteTarget).apply()
                    }
                    val todayDateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    val remoteStudyDate = snapshot.getString("todayStudyDate") ?: ""
                    val remoteTodayMins = snapshot.getLong("todayStudyMinutes")?.toInt()
                    val remoteTodaySecs = snapshot.getLong("todayStudySeconds")?.toInt()
                    if (remoteStudyDate == todayDateKey && remoteTodayMins != null) {
                        val candidateSecs = remoteTodaySecs ?: (remoteTodayMins * 60)
                        if (candidateSecs > _todayStudySeconds.value) {
                            _todayStudySeconds.value = candidateSecs
                            _todayStudyMinutes.value = candidateSecs / 60
                            prefs.edit()
                                .putString("today_study_date", todayDateKey)
                                .putInt("today_study_seconds", _todayStudySeconds.value)
                                .putInt("today_study_minutes", _todayStudyMinutes.value)
                                .apply()
                        }
                    }
                    val docNumericId = snapshot.id.toLongOrNull() ?: snapshot.getLong("userDigit")
                    if (docNumericId != null && docNumericId > 0L) {
                        setSequentialUid(docNumericId)
                    }
                    val remoteMins = snapshot.get("subjectMinutes") as? Map<String, Any>
                    if (remoteMins != null) {
                        val converted = remoteMins.mapValues { (_, v) -> (v as? Number)?.toInt() ?: 0 }
                        if (converted.isNotEmpty()) {
                            _subjectMinutesMap.value = converted
                            try {
                                val obj = org.json.JSONObject()
                                converted.forEach { (k, v) -> obj.put(k, v) }
                                prefs.edit().putString("subject_minutes_json", obj.toString()).apply()
                            } catch (_: Exception) {}
                        }
                    }
                }
        } catch (e: Exception) {
            android.util.Log.w("AppRepository", "startListeningToUserData error: ${e.message}")
        }
    }

    fun checkUsernameAvailability(
        usernameInput: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        val raw = usernameInput.trim()
        if (raw.contains(" ")) {
            onResult(false, "Spaces are not allowed in username")
            return
        }
        val clean = raw.removePrefix("@").lowercase()
        if (clean.length < 3) {
            onResult(false, "Username must be at least 3 characters")
            return
        }
        val pattern = Regex("^[a-z0-9_]+$")
        if (!pattern.matches(clean)) {
            onResult(false, "Only lowercase letters, numbers, and underscores (_) are allowed")
            return
        }

        try {
            val currentUid = getEffectiveUserId()
            db.collection("users")
                .whereIn("handle", listOf("@$clean", clean))
                .get()
                .addOnSuccessListener { snapshot ->
                    if (snapshot == null || snapshot.isEmpty) {
                        onResult(true, null)
                    } else {
                        val takenByOther = snapshot.documents.any { doc ->
                            val docUid = doc.getString("uid") ?: doc.id
                            val docPhone = (doc.getString("phone") ?: doc.getString("phoneNumber") ?: "").filter { it.isDigit() }.takeLast(10)
                            val myPhone = _userPhone.value.filter { it.isDigit() }.takeLast(10)
                            val isSamePhoneOwner = myPhone.length == 10 && docPhone == myPhone
                            doc.id != currentUid && docUid != currentUid && !isSamePhoneOwner
                        }
                        if (!takenByOther) {
                            onResult(true, null)
                        } else {
                            onResult(false, "Username @$clean is already taken. Please choose another!")
                        }
                    }
                }
                .addOnFailureListener {
                    onResult(true, null)
                }
        } catch (_: Exception) {
            onResult(true, null)
        }
    }

    fun setupNewProfileWithUniqueUid(
        fullName: String,
        cleanUsername: String,
        fullPhone: String,
        onDone: () -> Unit
    ) {
        val cleanHandle = "@${cleanUsername.removePrefix("@").trim().lowercase()}"
        val cleanPhoneDigits = fullPhone.filter { it.isDigit() }.takeLast(10)
        setUserName(fullName)
        setUserHandle(cleanHandle)
        setUserPhone(fullPhone, verified = true)
        setIsGuestMode(false)

        repoScope.launch(Dispatchers.IO) {
            try {
                val snap = db.collection("users").get().await()
                var maxId = 0L
                var matchedExistingUid: Long? = null
                val currentUid = getEffectiveUserId()
                var currentUidOwnedByDifferentUser = false

                for (doc in snap.documents) {
                    val idNum = doc.id.toLongOrNull() ?: continue
                    if (idNum > maxId) maxId = idNum
                    val docHandle = (doc.getString("handle") ?: "").trim().lowercase()
                    val docPhone = (doc.getString("phone") ?: doc.getString("phoneNumber") ?: "")
                        .filter { it.isDigit() }.takeLast(10)

                    if (docHandle == cleanHandle || (cleanPhoneDigits.length == 10 && docPhone == cleanPhoneDigits)) {
                        matchedExistingUid = idNum
                    } else if (doc.id == currentUid && docHandle.isNotBlank() && docHandle != "@student_aye" && docHandle != "@student" && docHandle != cleanHandle) {
                        currentUidOwnedByDifferentUser = true
                    }
                }

                val targetNumericUid = when {
                    matchedExistingUid != null -> matchedExistingUid
                    currentUidOwnedByDifferentUser || !prefs.getBoolean("has_assigned_sequential_uid", false) -> (maxId + 1L).coerceAtLeast(1L)
                    else -> currentUid.toLongOrNull()?.takeIf { it > 0L } ?: (maxId + 1L).coerceAtLeast(1L)
                }

                setSequentialUid(targetNumericUid)
                syncUserDataToFirestore()
                startListeningToUserData()
                startListeningToFirestoreUsers()
                startListeningToAllAcceptedChatsForNotifications()
            } catch (_: Exception) {
                syncUserDataToFirestore()
                startListeningToUserData()
                startListeningToFirestoreUsers()
            } finally {
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    onDone()
                }
            }
        }
    }

    /**
     * Called when user logs in via Google Auth.
     * Restores existing profile if already present on Firestore 'users', or initializes a new sequential UID profile (1, 2, 3...).
     */
    fun onGoogleUserLoggedIn(
        user: FirebaseUser,
        fallbackHandle: String,
        displayName: String,
        onComplete: (() -> Unit)? = null
    ) {
        val email = (user.email ?: "").trim().lowercase(Locale.ROOT)
        isRestoringUserSession = true
        _isGuestMode.value = false
        val editor = prefs.edit()
            .putBoolean("is_guest_mode", false)
            .putString("authenticated_user_uid", user.uid)
        if (isValidRealEmail(email)) {
            editor.putString("google_signed_in_email", email)
                .putString("user_email", email)
                .putString("last_access_control_email", email)
        }
        editor.apply()
        _isPasskeyVerified.value = true

        // Immediately restore any locally saved scoped diamonds for this email so UI has 0ms lag
        if (isValidRealEmail(email)) {
            reloadScopedDiamondsForAccount(uid = "", email = email)
        }

        val cleanCandidate = fallbackHandle.removePrefix("@").trim().replace("\\s+".toRegex(), "_").lowercase()
        val immediateHandle = if (cleanCandidate.isNotBlank()) "@$cleanCandidate" else "@student"

        setUserName(displayName)
        setUserHandle(immediateHandle)
        setOnboardingCompleted(true)
        onComplete?.invoke()

        repoScope.launch(Dispatchers.IO) {
            try {
                val uid = resolveAndMigrateSequentialUid(
                    email = email,
                    authUid = user.uid,
                    handle = immediateHandle
                )
                val numericUid = uid.toLongOrNull() ?: 1L
                reloadScopedStreakForUid(uid)
                reloadScopedDiamondsForAccount(uid = uid, email = email)

                val doc = try {
                    db.collection("users").document(uid).get().await()
                } catch (_: Exception) { null }
                val studentDoc = try {
                    db.collection("students").document(uid).get().await()
                } catch (_: Exception) { null }
                val uacDoc = if (isValidRealEmail(email)) {
                    try {
                        db.collection("user_access_control").document(email).get().await()
                    } catch (_: Exception) { null }
                } else null

                val hasExistingAccount = (doc != null && doc.exists()) ||
                    (studentDoc != null && studentDoc.exists()) ||
                    (uacDoc != null && uacDoc.exists())

                if (hasExistingAccount) {
                    val primaryDoc = doc?.takeIf { it.exists() } ?: studentDoc?.takeIf { it.exists() } ?: uacDoc!!
                    val existingName = primaryDoc.getString("name")?.takeIf { it.isNotBlank() } ?: displayName
                    val existingHandle = primaryDoc.getString("handle")?.takeIf { it.isNotBlank() } ?: immediateHandle
                    setUserName(existingName)
                    setUserHandle(existingHandle)

                    val existingPasskey = primaryDoc.getString("passkey") ?: ""
                    if (existingPasskey.isNotBlank()) {
                        _passkey.value = existingPasskey
                        prefs.edit().putString("passkey", existingPasskey).apply()
                    }

                    val existingGoal = primaryDoc.getString("targetExam")
                    if (!existingGoal.isNullOrBlank()) {
                        _userGoal.value = existingGoal
                        prefs.edit().putString("user_goal", existingGoal).apply()
                    }

                    // Restore existing user's diamonds FIRST before recordDailyLogin() or any Firestore merge!
                    val (restoredExact, restoredTs) = resolveRestoredDiamonds(uid, email, doc, studentDoc, uacDoc)
                    saveScopedDiamondsState(
                        exact = restoredExact,
                        updatedAtMs = restoredTs,
                        uid = uid,
                        email = email,
                        spentToZero = (restoredExact == 0.0 && wasScopedDiamondsSpentToZero(uid, email))
                    )
                    com.example.widget.WidgetHelper.updateAllWidgets(context)

                    val remoteRestDates = (primaryDoc.get("restDates") as? List<*>)?.mapNotNull { it?.toString() }?.toSet() ?: emptySet()
                    val remoteStreakDates = (primaryDoc.get("streakDates") as? List<*>)?.mapNotNull { it?.toString() }?.toSet() ?: emptySet()
                    val mergedRest = readScopedRestDates(uid) + remoteRestDates
                    val mergedDates = readScopedStreakDates(uid) + remoteStreakDates
                    _restDates.value = mergedRest
                    _streakDates.value = mergedDates

                    val remoteProtectors = primaryDoc.getLong("streakProtectorCount")?.toInt()
                        ?: readScopedProtectorCount(uid)
                    _streakProtectorCount.value = remoteProtectors.coerceAtLeast(0)

                    val existingStreak = (primaryDoc.getLong("streak")?.toInt() ?: readScopedStreakCount(uid)).coerceAtLeast(1)
                    val existingHighest = maxOf(
                        (primaryDoc.get("highestStreak") as? Number)?.toInt()
                            ?: (primaryDoc.get("bestStreak") as? Number)?.toInt()
                            ?: existingStreak,
                        existingStreak,
                        readScopedHighestStreak(uid)
                    ).coerceAtLeast(1)
                    val lastClaimDate = primaryDoc.getString("lastStreakClaimDate")?.takeIf { it.isNotBlank() }
                        ?: mergedDates.maxOrNull()
                        ?: getScopedLastClaimDate(uid)

                    _userStreak.value = existingStreak
                    _highestStreak.value = existingHighest
                    saveScopedStreakState(
                        uid = uid,
                        streak = existingStreak,
                        highest = existingHighest,
                        dates = mergedDates,
                        restDates = mergedRest,
                        lastClaimDate = lastClaimDate,
                        protectors = _streakProtectorCount.value
                    )

                    val todayDateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    val remoteStudyDate = primaryDoc.getString("todayStudyDate") ?: ""
                    val todayMins = primaryDoc.getLong("todayStudyMinutes")?.toInt()
                    val todaySecs = primaryDoc.getLong("todayStudySeconds")?.toInt()
                    if (remoteStudyDate == todayDateKey && todayMins != null) {
                        val candidateSecs = todaySecs ?: (todayMins * 60)
                        if (candidateSecs > _todayStudySeconds.value) {
                            _todayStudySeconds.value = candidateSecs
                            _todayStudyMinutes.value = candidateSecs / 60
                            prefs.edit()
                                .putString("today_study_date", todayDateKey)
                                .putInt("today_study_seconds", _todayStudySeconds.value)
                                .putInt("today_study_minutes", _todayStudyMinutes.value)
                                .apply()
                        }
                    }

                    val subMins = primaryDoc.get("subjectMinutes") as? Map<String, Any>
                    if (subMins != null) {
                        val converted = subMins.mapValues { (_, v) -> (v as? Number)?.toInt() ?: 0 }
                        _subjectMinutesMap.value = converted
                    }

                    isRestoringUserSession = false
                    recordDailyLogin()

                    val mergeData = hashMapOf<String, Any>(
                        "uid" to uid,
                        "userId" to uid,
                        "studentId" to uid,
                        "userDigit" to numericUid,
                        "authUid" to user.uid,
                        "email" to email,
                        "lowercaseEmail" to email,
                        "gmail" to email,
                        "name" to existingName,
                        "displayName" to existingName,
                        "handle" to existingHandle,
                        "diamonds" to _userDiamonds.value,
                        "diamondsExact" to _userDiamondsExact.value,
                        "diamondsUpdatedAt" to restoredTs,
                        "isOnline" to true,
                        "isLoggedIn" to true,
                        "aceYourExamLoggedIn" to true,
                        "lastActive" to Timestamp.now(),
                        "photoUrl" to (user.photoUrl?.toString() ?: "")
                    )
                    db.collection("users").document(uid).set(mergeData, SetOptions.merge())
                    db.collection("students").document(uid).set(mergeData, SetOptions.merge())
                    if (isValidRealEmail(email)) {
                        db.collection("user_access_control").document(email).set(mergeData, SetOptions.merge())
                    }
                } else {
                    val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    _userStreak.value = 1
                    _highestStreak.value = 1
                    _streakProtectorCount.value = 1
                    _streakDates.value = setOf(todayStr)
                    _restDates.value = emptySet()
                    saveScopedStreakState(
                        uid = uid,
                        streak = 1,
                        highest = 1,
                        dates = setOf(todayStr),
                        restDates = emptySet(),
                        lastClaimDate = todayStr,
                        protectors = 1
                    )
                    // Brand-new student strictly starts with 0 💎
                    val initialScopedExact = 0.0
                    val initialInt = 0
                    val nowMs = System.currentTimeMillis()
                    saveScopedDiamondsState(
                        exact = initialScopedExact,
                        updatedAtMs = nowMs,
                        uid = uid,
                        email = email,
                        spentToZero = false
                    )
                    isRestoringUserSession = false

                    val userDoc = hashMapOf<String, Any>(
                        "uid" to uid,
                        "userId" to uid,
                        "studentId" to uid,
                        "userDigit" to numericUid,
                        "authUid" to user.uid,
                        "name" to displayName,
                        "displayName" to displayName,
                        "email" to email,
                        "lowercaseEmail" to email,
                        "gmail" to email,
                        "photoUrl" to (user.photoUrl?.toString() ?: ""),
                        "handle" to immediateHandle,
                        "passkey" to _passkey.value,
                        "targetExam" to _userGoal.value,
                        "streak" to 1,
                        "highestStreak" to 1,
                        "bestStreak" to 1,
                        "streakDates" to listOf(todayStr),
                        "lastStreakClaimDate" to todayStr,
                        "restDates" to emptyList<String>(),
                        "streakProtectorCount" to 1,
                        "diamonds" to initialInt,
                        "diamondsExact" to initialScopedExact,
                        "diamondsV3Reset" to true,
                        "diamondsUpdatedAt" to nowMs,
                        "dailyStudyTargetMinutes" to _dailyStudyTargetMinutes.value,
                        "todayStudyMinutes" to _todayStudyMinutes.value,
                        "subjectMinutes" to _subjectMinutesMap.value,
                        "isOnline" to true,
                        "isLoggedIn" to true,
                        "aceYourExamLoggedIn" to true,
                        "lastActive" to Timestamp.now(),
                        "createdAt" to Timestamp.now(),
                        "updatedAt" to nowMs
                    )
                    com.example.widget.WidgetHelper.updateAllWidgets(context)
                    db.collection("users").document(uid).set(userDoc, SetOptions.merge())
                    db.collection("students").document(uid).set(userDoc, SetOptions.merge())
                }

                startListeningToUserData()
                fetchTestAttemptsFromFirestore()
                startListeningToFirestoreUsers()
                syncUserAccessControlOnLogin(
                    uid = uid,
                    email = email,
                    displayName = displayName,
                    photoUrl = user.photoUrl?.toString()
                )
            } catch (e: Exception) {
                android.util.Log.w("AppRepository", "Background profile sync notice: ${e.message}")
            } finally {
                isRestoringUserSession = false
            }
        }
    }

    /**
     * Called when user signs in via interactive Google Account dialog on a device/emulator
     * where Play Services OAuth encounters SHA-1 mismatch or missing OS credential config.
     */
    fun onGoogleAccountFallbackLoggedIn(
        email: String,
        fallbackHandle: String,
        displayName: String,
        preferredUid: String? = null,
        onComplete: (() -> Unit)? = null
    ) {
        val cleanEmail = email.trim().lowercase(Locale.ROOT)
        isRestoringUserSession = true
        _isGuestMode.value = false
        val editor = prefs.edit().putBoolean("is_guest_mode", false)
        if (isValidRealEmail(cleanEmail)) {
            editor.putString("google_signed_in_email", cleanEmail)
                .putString("user_email", cleanEmail)
                .putString("last_access_control_email", cleanEmail)
        }
        editor.apply()
        _isPasskeyVerified.value = true

        // Immediately restore any locally saved scoped diamonds for this email so UI has 0ms lag
        if (isValidRealEmail(cleanEmail)) {
            reloadScopedDiamondsForAccount(uid = preferredUid.orEmpty(), email = cleanEmail)
        }

        val cleanCandidate = fallbackHandle.removePrefix("@").trim().replace("\\s+".toRegex(), "_").lowercase(Locale.ROOT)
        val immediateHandle = if (cleanCandidate.isNotBlank()) "@$cleanCandidate" else "@student"

        setUserName(displayName)
        setUserHandle(immediateHandle)
        setOnboardingCompleted(true)
        onComplete?.invoke()

        repoScope.launch(Dispatchers.IO) {
            try {
                val uid = resolveAndMigrateSequentialUid(
                    email = cleanEmail,
                    handle = immediateHandle,
                    preferredUid = preferredUid
                )
                val numericUid = uid.toLongOrNull() ?: 1L
                reloadScopedStreakForUid(uid)
                reloadScopedDiamondsForAccount(uid = uid, email = cleanEmail)

                val doc = try {
                    db.collection("users").document(uid).get().await()
                } catch (_: Exception) { null }
                val studentDoc = try {
                    db.collection("students").document(uid).get().await()
                } catch (_: Exception) { null }
                val uacDoc = if (isValidRealEmail(cleanEmail)) {
                    try {
                        db.collection("user_access_control").document(cleanEmail).get().await()
                    } catch (_: Exception) { null }
                } else null

                val hasExistingAccount = (doc != null && doc.exists()) ||
                    (studentDoc != null && studentDoc.exists()) ||
                    (uacDoc != null && uacDoc.exists())

                if (hasExistingAccount) {
                    val primaryDoc = doc?.takeIf { it.exists() } ?: studentDoc?.takeIf { it.exists() } ?: uacDoc!!
                    val existingName = primaryDoc.getString("name")?.takeIf { it.isNotBlank() } ?: displayName
                    val existingHandle = primaryDoc.getString("handle")?.takeIf { it.isNotBlank() } ?: immediateHandle
                    setUserName(existingName)
                    setUserHandle(existingHandle)

                    val existingPasskey = primaryDoc.getString("passkey") ?: ""
                    if (existingPasskey.isNotBlank()) {
                        _passkey.value = existingPasskey
                        prefs.edit().putString("passkey", existingPasskey).apply()
                    }

                    val existingGoal = primaryDoc.getString("targetExam")
                    if (!existingGoal.isNullOrBlank()) {
                        _userGoal.value = existingGoal
                        prefs.edit().putString("user_goal", existingGoal).apply()
                    }

                    // Restore existing user's diamonds FIRST before recordDailyLogin() or any Firestore merge!
                    val (restoredExact, restoredTs) = resolveRestoredDiamonds(uid, cleanEmail, doc, studentDoc, uacDoc)
                    saveScopedDiamondsState(
                        exact = restoredExact,
                        updatedAtMs = restoredTs,
                        uid = uid,
                        email = cleanEmail,
                        spentToZero = (restoredExact == 0.0 && wasScopedDiamondsSpentToZero(uid, cleanEmail))
                    )
                    com.example.widget.WidgetHelper.updateAllWidgets(context)

                    val remoteRestDates = (primaryDoc.get("restDates") as? List<*>)?.mapNotNull { it?.toString() }?.toSet() ?: emptySet()
                    val remoteStreakDates = (primaryDoc.get("streakDates") as? List<*>)?.mapNotNull { it?.toString() }?.toSet() ?: emptySet()
                    val mergedRest = readScopedRestDates(uid) + remoteRestDates
                    val mergedDates = readScopedStreakDates(uid) + remoteStreakDates
                    _restDates.value = mergedRest
                    _streakDates.value = mergedDates

                    val remoteProtectors = primaryDoc.getLong("streakProtectorCount")?.toInt()
                        ?: readScopedProtectorCount(uid)
                    _streakProtectorCount.value = remoteProtectors.coerceAtLeast(0)

                    val existingStreak = (primaryDoc.getLong("streak")?.toInt() ?: readScopedStreakCount(uid)).coerceAtLeast(1)
                    val existingHighest = maxOf(
                        (primaryDoc.get("highestStreak") as? Number)?.toInt()
                            ?: (primaryDoc.get("bestStreak") as? Number)?.toInt()
                            ?: existingStreak,
                        existingStreak,
                        readScopedHighestStreak(uid)
                    ).coerceAtLeast(1)
                    val lastClaimDate = primaryDoc.getString("lastStreakClaimDate")?.takeIf { it.isNotBlank() }
                        ?: mergedDates.maxOrNull()
                        ?: getScopedLastClaimDate(uid)

                    _userStreak.value = existingStreak
                    _highestStreak.value = existingHighest
                    saveScopedStreakState(
                        uid = uid,
                        streak = existingStreak,
                        highest = existingHighest,
                        dates = mergedDates,
                        restDates = mergedRest,
                        lastClaimDate = lastClaimDate,
                        protectors = _streakProtectorCount.value
                    )

                    isRestoringUserSession = false
                    recordDailyLogin()

                    val mergeData = hashMapOf<String, Any>(
                        "uid" to uid,
                        "userId" to uid,
                        "studentId" to uid,
                        "userDigit" to numericUid,
                        "email" to cleanEmail,
                        "lowercaseEmail" to cleanEmail,
                        "gmail" to cleanEmail,
                        "name" to existingName,
                        "displayName" to existingName,
                        "handle" to existingHandle,
                        "diamonds" to _userDiamonds.value,
                        "diamondsExact" to _userDiamondsExact.value,
                        "diamondsUpdatedAt" to restoredTs,
                        "isOnline" to true,
                        "isLoggedIn" to true,
                        "aceYourExamLoggedIn" to true,
                        "lastActive" to Timestamp.now()
                    )
                    db.collection("users").document(uid).set(mergeData, SetOptions.merge())
                    db.collection("students").document(uid).set(mergeData, SetOptions.merge())
                    if (isValidRealEmail(cleanEmail)) {
                        db.collection("user_access_control").document(cleanEmail).set(mergeData, SetOptions.merge())
                    }
                } else {
                    val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    _userStreak.value = 1
                    _highestStreak.value = 1
                    _streakProtectorCount.value = 1
                    _streakDates.value = setOf(todayStr)
                    _restDates.value = emptySet()
                    saveScopedStreakState(
                        uid = uid,
                        streak = 1,
                        highest = 1,
                        dates = setOf(todayStr),
                        restDates = emptySet(),
                        lastClaimDate = todayStr,
                        protectors = 1
                    )
                    // Brand-new student strictly starts with 0 💎
                    val initialScopedExact = 0.0
                    val initialInt = 0
                    val nowMs = System.currentTimeMillis()
                    saveScopedDiamondsState(
                        exact = initialScopedExact,
                        updatedAtMs = nowMs,
                        uid = uid,
                        email = cleanEmail,
                        spentToZero = false
                    )
                    isRestoringUserSession = false

                    val userDoc = hashMapOf<String, Any>(
                        "uid" to uid,
                        "userId" to uid,
                        "studentId" to uid,
                        "userDigit" to numericUid,
                        "name" to displayName,
                        "displayName" to displayName,
                        "email" to cleanEmail,
                        "lowercaseEmail" to cleanEmail,
                        "gmail" to cleanEmail,
                        "photoUrl" to "",
                        "handle" to immediateHandle,
                        "passkey" to _passkey.value,
                        "targetExam" to _userGoal.value,
                        "streak" to 1,
                        "highestStreak" to 1,
                        "bestStreak" to 1,
                        "streakDates" to listOf(todayStr),
                        "lastStreakClaimDate" to todayStr,
                        "restDates" to emptyList<String>(),
                        "streakProtectorCount" to 1,
                        "diamonds" to initialInt,
                        "diamondsExact" to initialScopedExact,
                        "diamondsV3Reset" to true,
                        "diamondsUpdatedAt" to nowMs,
                        "dailyStudyTargetMinutes" to _dailyStudyTargetMinutes.value,
                        "todayStudyMinutes" to _todayStudyMinutes.value,
                        "subjectMinutes" to _subjectMinutesMap.value,
                        "isOnline" to true,
                        "isLoggedIn" to true,
                        "aceYourExamLoggedIn" to true,
                        "lastActive" to Timestamp.now(),
                        "createdAt" to Timestamp.now(),
                        "updatedAt" to nowMs
                    )
                    com.example.widget.WidgetHelper.updateAllWidgets(context)
                    db.collection("users").document(uid).set(userDoc, SetOptions.merge())
                    db.collection("students").document(uid).set(userDoc, SetOptions.merge())
                }

                startListeningToUserData()
                fetchTestAttemptsFromFirestore()
                startListeningToFirestoreUsers()
                syncUserAccessControlOnLogin(
                    uid = uid,
                    email = cleanEmail,
                    displayName = displayName,
                    photoUrl = null
                )
            } catch (e: Exception) {
                android.util.Log.w("AppRepository", "Background fallback profile sync notice: ${e.message}")
            } finally {
                isRestoringUserSession = false
            }
        }
    }

    /**
     * Marks session as logged out so UI navigates directly to the Sign-In screen without asking for a passkey.
     * Persists the outgoing user's diamond balance under their scoped UID/Email keys first, then resets
     * in-memory StateFlows to 0 so a brand-new user starts with 0 diamonds while an existing user logging
     * back in gets their full diamond balance restored.
     */
    fun onUserLoggedOut() {
        val currentUid = getEffectiveUserId()
        val currentEmail = resolveCurrentEmailKey()
        val currentExact = maxOf(_userDiamondsExact.value, _userDiamonds.value.toDouble())
        if (currentExact > 0.0) {
            saveScopedDiamondsState(
                exact = currentExact,
                updatedAtMs = readScopedDiamondsUpdatedAt(currentUid, currentEmail).takeIf { it > 0L } ?: System.currentTimeMillis(),
                uid = currentUid,
                email = currentEmail,
                spentToZero = false
            )
        }
        setUserOnlineStatus(false)
        userDataListenerReg?.remove()
        userDataListenerReg = null
        _isGuestMode.value = true
        _userDiamondsExact.value = 0.0
        _userDiamonds.value = 0
        _userStreak.value = 1
        _highestStreak.value = 1
        _streakDates.value = emptySet()
        _restDates.value = emptySet()
        _streakProtectorCount.value = 1
        activeStreakUid = ""
        prefs.edit()
            .putBoolean("is_guest_mode", true)
            .putBoolean("passkey_verified", true)
            .putInt("user_diamonds", 0)
            .putFloat("user_diamonds_exact", 0f)
            .putLong("diamonds_updated_at_ms", 0L)
            .putInt("user_streak", 1)
            .apply()
        _isPasskeyVerified.value = true
        com.example.widget.WidgetHelper.updateAllWidgets(context)
    }

    fun loginWithUsernameAndPasskey(
        usernameInput: String,
        passkeyInput: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        val clean = usernameInput.removePrefix("@").removePrefix("#").trim().replace("\\s+".toRegex(), "_").lowercase()
        if (clean.isBlank()) {
            onResult(false, "Please enter your Username or UID (1, 2, 3...)")
            return
        }
        if (passkeyInput.length != 6) {
            onResult(false, "Passkey must be 6 digits")
            return
        }

        val savedHandle = _userHandle.value.removePrefix("@").lowercase()
        val savedUid = getEffectiveUserId()
        val savedPhone = _userPhone.value.replace(Regex("[^0-9+]"), "")
        val cleanDigitsOnly = clean.replace(Regex("[^0-9]"), "")
        val savedDigitsOnly = savedPhone.replace(Regex("[^0-9]"), "").takeLast(10)
        val savedPass = _passkey.value
        val matchesLocalUser = (clean == savedHandle || clean == savedUid ||
            (cleanDigitsOnly.length >= 10 && savedDigitsOnly.isNotBlank() && cleanDigitsOnly.takeLast(10) == savedDigitsOnly))
        if (matchesLocalUser && passkeyInput == savedPass) {
            repoScope.launch(Dispatchers.Main) {
                val gateState = kotlinx.coroutines.withTimeoutOrNull(3500L) {
                    checkUserAccessGateFromServer(
                        rawEmail = resolveCurrentEmailKey("", savedUid),
                        rawUid = savedUid,
                        rawHandle = savedHandle
                    )
                }
                if (gateState != null && gateState.isBlockedFromApp()) {
                    onResult(false, gateState.formatBlockMessage())
                    return@launch
                }
                _isPasskeyVerified.value = true
                setIsGuestMode(false)
                setOnboardingCompleted(true)
                syncUserDataToFirestore()
                startListeningToUserData()
                fetchTestAttemptsFromFirestore()
                startListeningToFirestoreUsers()
                startListeningToAllAcceptedChatsForNotifications()
                syncUserAccessControlOnLogin(
                    uid = savedUid,
                    email = resolveCurrentEmailKey("", savedUid),
                    displayName = _userName.value,
                    photoUrl = _userAvatarUrl.value
                )
                onResult(true, null)
            }
            return
        }

        try {
            val db = this.db
            // If user entered a 10+ digit phone number, check 'users' collection by phone
            if (cleanDigitsOnly.length >= 10 && clean.all { it.isDigit() || it == '+' || it == '-' }) {
                val last10 = cleanDigitsOnly.takeLast(10)
                db.collection("users")
                    .whereIn("phone", listOf("+91$last10", last10, clean))
                    .get()
                    .addOnSuccessListener { snapshot ->
                        if (snapshot != null && !snapshot.isEmpty) {
                            val doc = snapshot.documents.first()
                            val remotePasskey = doc.getString("passkey")
                            if (remotePasskey == passkeyInput) {
                                val docHandle = (doc.getString("handle") ?: "@user_${doc.id}").removePrefix("@")
                                val docEmail = (doc.getString("email") ?: "").takeIf { isValidRealEmail(it) } ?: ""
                                repoScope.launch(Dispatchers.Main) {
                                    val gateState = kotlinx.coroutines.withTimeoutOrNull(3500L) {
                                        checkUserAccessGateFromServer(
                                            rawEmail = docEmail,
                                            rawUid = doc.id,
                                            rawHandle = docHandle
                                        )
                                    }
                                    if (gateState != null && gateState.isBlockedFromApp()) {
                                        onResult(false, gateState.formatBlockMessage())
                                    } else {
                                        restoreUserFromDocument(doc, docHandle)
                                        onResult(true, null)
                                    }
                                }
                            } else {
                                onResult(false, "Incorrect passkey! Please try again.")
                            }
                        } else {
                            onResult(false, "No profile found with this phone number (+91$last10). Please Setup New Profile.")
                        }
                    }
                    .addOnFailureListener { err ->
                        onResult(false, err.localizedMessage ?: "Network error. Please try again.")
                    }
                return
            }

            // If user entered a numeric UID (e.g., "1", "2", "3"), check users/{uid} directly first
            if (clean.toLongOrNull() != null) {
                db.collection("users").document(clean).get()
                    .addOnSuccessListener { doc ->
                        if (doc != null && doc.exists()) {
                            val remotePasskey = doc.getString("passkey")
                            if (remotePasskey == passkeyInput) {
                                val docHandle = (doc.getString("handle") ?: "@user_$clean").removePrefix("@")
                                val docEmail = (doc.getString("email") ?: "").takeIf { isValidRealEmail(it) } ?: ""
                                repoScope.launch(Dispatchers.Main) {
                                    val gateState = kotlinx.coroutines.withTimeoutOrNull(3500L) {
                                        checkUserAccessGateFromServer(
                                            rawEmail = docEmail,
                                            rawUid = clean,
                                            rawHandle = docHandle
                                        )
                                    }
                                    if (gateState != null && gateState.isBlockedFromApp()) {
                                        onResult(false, gateState.formatBlockMessage())
                                    } else {
                                        restoreUserFromDocument(doc, docHandle)
                                        onResult(true, null)
                                    }
                                }
                            } else {
                                onResult(false, "Incorrect passkey! Please try again.")
                            }
                        } else {
                            // Fallback to 'students' collection if not in 'users'
                            db.collection("students").document(clean).get()
                                .addOnSuccessListener { stDoc ->
                                    if (stDoc != null && stDoc.exists()) {
                                        val remotePasskey = stDoc.getString("passkey")
                                        if (remotePasskey == passkeyInput) {
                                            val docHandle = (stDoc.getString("handle") ?: "@user_$clean").removePrefix("@")
                                            restoreUserFromDocument(stDoc, docHandle)
                                            onResult(true, null)
                                        } else {
                                            onResult(false, "Incorrect passkey! Please try again.")
                                        }
                                    } else {
                                        onResult(false, "UID #$clean not found.")
                                    }
                                }
                                .addOnFailureListener {
                                    onResult(false, "UID #$clean not found.")
                                }
                        }
                    }
                    .addOnFailureListener { err ->
                        onResult(false, err.localizedMessage ?: "Network error. Please try again.")
                    }
                return
            }

            // Query 'users' collection directly by handle (case-insensitive fallback included)
            db.collection("users")
                .get()
                .addOnSuccessListener { snapshot ->
                    val matchedDoc = snapshot?.documents?.firstOrNull { d ->
                        val h = (d.getString("handle") ?: "").removePrefix("@").trim().lowercase()
                        val hLower = (d.getString("handleLower") ?: "").removePrefix("@").trim().lowercase()
                        h == clean || hLower == clean
                    }
                    if (matchedDoc != null) {
                        val remotePasskey = matchedDoc.getString("passkey")
                        if (remotePasskey == passkeyInput) {
                            val docEmail = (matchedDoc.getString("email") ?: "").takeIf { isValidRealEmail(it) } ?: ""
                            repoScope.launch(Dispatchers.Main) {
                                val gateState = kotlinx.coroutines.withTimeoutOrNull(3500L) {
                                    checkUserAccessGateFromServer(
                                        rawEmail = docEmail,
                                        rawUid = matchedDoc.id,
                                        rawHandle = clean
                                    )
                                }
                                if (gateState != null && gateState.isBlockedFromApp()) {
                                    onResult(false, gateState.formatBlockMessage())
                                } else {
                                    restoreUserFromDocument(matchedDoc, clean)
                                    onResult(true, null)
                                }
                            }
                        } else {
                            onResult(false, "Incorrect passkey! Please try again.")
                        }
                    } else {
                        onResult(false, "User @$clean not found. Please sign up first.")
                    }
                }
                .addOnFailureListener { err ->
                    onResult(false, err.localizedMessage ?: "Network error. Please try again.")
                }
        } catch (e: Exception) {
            onResult(false, e.localizedMessage ?: "Login failed")
        }
    }

    private fun restoreUserFromDocument(doc: DocumentSnapshot, clean: String) {
        val name = doc.getString("name") ?: clean
        val numericId = doc.id.toLongOrNull()
            ?: doc.getString("uid")?.toLongOrNull()
            ?: doc.getLong("userDigit")
            ?: 1L
        val restoredUid = numericId.toString()
        isRestoringUserSession = true
        try {
            val docEmail = (doc.getString("lowercaseEmail") ?: doc.getString("email") ?: "")
                .trim().lowercase(Locale.ROOT).takeIf { isValidRealEmail(it) } ?: ""

            setSequentialUid(numericId)
            val (restoredExact, restoredTs) = resolveRestoredDiamonds(restoredUid, docEmail, doc)
            saveScopedDiamondsState(
                exact = restoredExact,
                updatedAtMs = restoredTs,
                uid = restoredUid,
                email = docEmail,
                spentToZero = (restoredExact == 0.0 && wasScopedDiamondsSpentToZero(restoredUid, docEmail))
            )

            setUserName(name)
            setUserHandle("@$clean")
            val remotePasskey = doc.getString("passkey") ?: ""
            _passkey.value = remotePasskey
            prefs.edit().putString("passkey", remotePasskey).apply()
            _isPasskeyVerified.value = true
            setIsGuestMode(false)
            setOnboardingCompleted(true)

            val remoteBio = doc.getString("bio")
            if (!remoteBio.isNullOrBlank()) {
                _userBio.value = remoteBio
                prefs.edit().putString("user_bio", remoteBio).apply()
            }
            val remoteCharId = doc.getLong("userCharId")?.toInt()
            if (remoteCharId != null) {
                _userCharId.value = remoteCharId
                prefs.edit().putInt("user_char_id", remoteCharId).apply()
            }
            val remotePoseIndex = doc.getLong("userPoseIndex")?.toInt()
            if (remotePoseIndex != null) {
                _userPoseIndex.value = remotePoseIndex
                prefs.edit().putInt("user_pose_index", remotePoseIndex).apply()
            }
            val remoteBgTheme = doc.getLong("bgThemeIndex")?.toInt()
            if (remoteBgTheme != null && remoteBgTheme in 1..6) {
                _userBgThemeIndex.value = remoteBgTheme
                prefs.edit().putInt("user_bg_theme_index", remoteBgTheme).apply()
            }
            val remoteCropMode = doc.getString("avatarCropMode")
            if (!remoteCropMode.isNullOrBlank()) {
                _userAvatarCropMode.value = remoteCropMode
                prefs.edit().putString("user_avatar_crop_mode", remoteCropMode).apply()
            }

            val targetExam = doc.getString("targetExam")
            if (!targetExam.isNullOrBlank()) {
                _userGoal.value = targetExam
                prefs.edit().putString("user_goal", targetExam).apply()
            }
            val remotePhone = doc.getString("phone") ?: doc.getString("phoneNumber")
            if (!remotePhone.isNullOrBlank()) {
                _userPhone.value = remotePhone
                _isPhoneVerified.value = true
                prefs.edit()
                    .putString("user_phone", remotePhone)
                    .putBoolean("user_phone_verified", true)
                    .apply()
            }

            reloadScopedStreakForUid(restoredUid)
            val remoteRestDates = (doc.get("restDates") as? List<*>)?.mapNotNull { it?.toString() }?.toSet() ?: emptySet()
            val remoteStreakDates = (doc.get("streakDates") as? List<*>)?.mapNotNull { it?.toString() }?.toSet() ?: emptySet()
            val mergedRest = readScopedRestDates(restoredUid) + remoteRestDates
            val mergedDates = readScopedStreakDates(restoredUid) + remoteStreakDates
            _restDates.value = mergedRest
            _streakDates.value = mergedDates

            val remoteProtectors = doc.getLong("streakProtectorCount")?.toInt()
                ?: readScopedProtectorCount(restoredUid)
            _streakProtectorCount.value = remoteProtectors.coerceAtLeast(0)

            val streak = (doc.getLong("streak")?.toInt() ?: readScopedStreakCount(restoredUid)).coerceAtLeast(1)
            val remoteHighest = maxOf(
                (doc.get("highestStreak") as? Number)?.toInt()
                    ?: (doc.get("bestStreak") as? Number)?.toInt()
                    ?: streak,
                streak,
                readScopedHighestStreak(restoredUid)
            ).coerceAtLeast(1)
            _userStreak.value = streak
            _highestStreak.value = remoteHighest
            saveScopedStreakState(
                uid = restoredUid,
                streak = streak,
                highest = remoteHighest,
                dates = mergedDates,
                restDates = mergedRest,
                lastClaimDate = doc.getString("lastStreakClaimDate")?.takeIf { it.isNotBlank() } ?: mergedDates.maxOrNull(),
                protectors = _streakProtectorCount.value
            )
        } finally {
            isRestoringUserSession = false
        }
        recordDailyLogin()
        com.example.widget.WidgetHelper.updateAllWidgets(context)

        val todayDateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val remoteStudyDate = doc.getString("todayStudyDate") ?: ""
        val todayMins = doc.getLong("todayStudyMinutes")?.toInt()
        val todaySecs = doc.getLong("todayStudySeconds")?.toInt()
        if (remoteStudyDate == todayDateKey && todayMins != null) {
            val candidateSecs = todaySecs ?: (todayMins * 60)
            if (candidateSecs > _todayStudySeconds.value) {
                _todayStudySeconds.value = candidateSecs
                _todayStudyMinutes.value = candidateSecs / 60
                prefs.edit()
                    .putString("today_study_date", todayDateKey)
                    .putInt("today_study_seconds", _todayStudySeconds.value)
                    .putInt("today_study_minutes", _todayStudyMinutes.value)
                    .apply()
            }
        }

        val subMins = doc.get("subjectMinutes") as? Map<String, Any>
        if (subMins != null) {
            val converted = subMins.mapValues { (_, v) -> (v as? Number)?.toInt() ?: 0 }
            _subjectMinutesMap.value = converted
            try {
                val obj = JSONObject()
                converted.forEach { (k, v) -> obj.put(k, v) }
                prefs.edit().putString("subject_minutes_json", obj.toString()).apply()
            } catch (_: Exception) {}
        }
        startListeningToUserData()
        fetchTestAttemptsFromFirestore()
        startListeningToFirestoreUsers()

        val docEmail = (doc.getString("email") ?: "").takeIf { isValidRealEmail(it) } ?: ""
        syncUserAccessControlOnLogin(
            uid = numericId.toString(),
            email = docEmail,
            displayName = name,
            photoUrl = doc.getString("photoUrl")
        )
    }

    // Reminder state (18:00 / 10:00 as shown in Canva)
    private val _reminderHour = MutableStateFlow(prefs.getInt("reminder_hour", 18))
    val reminderHour: StateFlow<Int> = _reminderHour.asStateFlow()

    private val _reminderMinute = MutableStateFlow(prefs.getInt("reminder_minute", 0))
    val reminderMinute: StateFlow<Int> = _reminderMinute.asStateFlow()

    private val _reminderActive = MutableStateFlow(prefs.getBoolean("reminder_active", false))
    val reminderActive: StateFlow<Boolean> = _reminderActive.asStateFlow()

    private val _brainHeartMotivation = MutableStateFlow(true)
    val brainHeartMotivation: StateFlow<Boolean> = _brainHeartMotivation.asStateFlow()

    // Focus Timer Activity
    private val _mathMinutes = MutableStateFlow(prefs.getInt("math_minutes", 0))
    val mathMinutes: StateFlow<Int> = _mathMinutes.asStateFlow()

    private val _historyMinutes = MutableStateFlow(prefs.getInt("history_minutes", 0))
    val historyMinutes: StateFlow<Int> = _historyMinutes.asStateFlow()

    private val _englishMinutes = MutableStateFlow(prefs.getInt("english_minutes", 0))
    val englishMinutes: StateFlow<Int> = _englishMinutes.asStateFlow()

    private val _subjectMinutesMap = MutableStateFlow<Map<String, Int>>(
        try {
            val json = prefs.getString("subject_minutes_json", null)
            if (json != null) {
                val map = mutableMapOf<String, Int>()
                val obj = org.json.JSONObject(json)
                obj.keys().forEach { key ->
                    map[key] = obj.getInt(key)
                }
                map
            } else {
                emptyMap()
            }
        } catch (_: Exception) {
            emptyMap()
        }
    )
    val subjectMinutesMap: StateFlow<Map<String, Int>> = _subjectMinutesMap.asStateFlow()

    private val _subjectSecondsMap = MutableStateFlow<Map<String, Int>>(
        try {
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val savedDate = prefs.getString("subject_seconds_date", "")
            if (savedDate != todayStr) {
                prefs.edit().putString("subject_seconds_date", todayStr).remove("subject_seconds_json").remove("subject_minutes_json").apply()
                emptyMap()
            } else {
                val json = prefs.getString("subject_seconds_json", null)
                if (json != null) {
                    val map = mutableMapOf<String, Int>()
                    val obj = org.json.JSONObject(json)
                    obj.keys().forEach { key ->
                        map[key] = obj.optInt(key, 0)
                    }
                    map
                } else {
                    _subjectMinutesMap.value.mapValues { it.value * 60 }
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    )
    val subjectSecondsMap: StateFlow<Map<String, Int>> = _subjectSecondsMap.asStateFlow()

    fun formatDurationExactSeconds(totalSeconds: Int): String {
        val safeSecs = totalSeconds.coerceAtLeast(0)
        val hrs = safeSecs / 3600
        val mins = (safeSecs % 3600) / 60
        val secs = safeSecs % 60
        return when {
            hrs > 0 -> "${hrs}h ${mins}m ${secs}s"
            mins > 0 -> "${mins}m ${secs}s"
            else -> "${secs}s"
        }
    }

    fun getSubjectMinutes(subject: String): Int {
        return _subjectMinutesMap.value[subject] ?: when (subject.lowercase()) {
            "math" -> _mathMinutes.value
            "history" -> _historyMinutes.value
            "english" -> _englishMinutes.value
            else -> 0
        }
    }

    // Live Community & Public Channel Messages (Real user messages)
    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    // 24x7 Help Center & Customer Support Chat
    private val _supportMessages = MutableStateFlow<List<ChatMessage>>(
        listOf(
            ChatMessage(
                id = "supp_1",
                sender = "Ace Support Team",
                text = "Welcome to Ace Student Support Desk! 🎧\n\nHow can we help you today? Feel free to ask about your tests, syllabus, or technical questions.",
                isFromUser = false,
                timestamp = "Online now",
                isSupport = true
            )
        )
    )
    val supportMessages: StateFlow<List<ChatMessage>> = _supportMessages.asStateFlow()

    // Direct 1-on-1 Messages & Registered Users (strictly populated from Firestore 'users' collection)
    private val _directChatUsers = MutableStateFlow<List<DirectChatUser>>(emptyList())
    val directChatUsers: StateFlow<List<DirectChatUser>> = _directChatUsers.asStateFlow()

    // Blocked Students & Friends list + Deleted Friends list for Chat Settings
    private val _blockedUsersList = MutableStateFlow<List<DirectChatUser>>(emptyList())
    val blockedUsersList: StateFlow<List<DirectChatUser>> = _blockedUsersList.asStateFlow()

    private val _deletedFriendsList = MutableStateFlow<List<DirectChatUser>>(emptyList())
    val deletedFriendsList: StateFlow<List<DirectChatUser>> = _deletedFriendsList.asStateFlow()

    // 1-on-1 Messages per user ID (loaded dynamically per chat)
    private val _directMessages = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
    val directMessages: StateFlow<Map<String, List<ChatMessage>>> = _directMessages.asStateFlow()

    private fun saveKnownUserMetadata(user: DirectChatUser, forUid: String = getEffectiveUserId()) {
        if (user.id.isBlank() || user.id == forUid) return
        try {
            val raw = prefs.getString("chat_known_users_meta_v2_$forUid", null)
            val root = if (!raw.isNullOrBlank()) JSONObject(raw) else JSONObject()
            val item = JSONObject().apply {
                put("id", user.id)
                put("name", user.name)
                put("username", user.username)
                put("targetExam", user.targetExam)
                put("bio", user.bio)
                put("avatarColor", user.avatarColor)
                put("userDigit", user.userDigit)
                put("userCharId", user.userCharId)
                put("userPoseIndex", user.userPoseIndex)
                put("avatarBgColor", user.avatarBgColor)
                put("bgThemeIndex", user.bgThemeIndex)
                put("avatarCropMode", user.avatarCropMode)
                put("phone", user.phone)
            }
            root.put(user.id, item)
            prefs.edit().putString("chat_known_users_meta_v2_$forUid", root.toString()).apply()
        } catch (_: Exception) {}
    }

    private fun loadKnownUsersMetadata(forUid: String = getEffectiveUserId()): Map<String, DirectChatUser> {
        val raw = prefs.getString("chat_known_users_meta_v2_$forUid", null) ?: return emptyMap()
        return try {
            val root = JSONObject(raw)
            val map = mutableMapOf<String, DirectChatUser>()
            root.keys().forEach { uid ->
                val obj = root.optJSONObject(uid) ?: return@forEach
                map[uid] = DirectChatUser(
                    id = uid,
                    name = obj.optString("name", "Student"),
                    username = obj.optString("username", "@student"),
                    targetExam = obj.optString("targetExam", "Competitive Exams"),
                    bio = obj.optString("bio", ""),
                    avatarColor = obj.optLong("avatarColor", 0xFF0F4739),
                    lastMessage = "Saved Student",
                    lastMessageTime = "",
                    requestStatus = ChatRequestStatus.NONE,
                    userDigit = obj.optInt("userDigit", uid.toIntOrNull() ?: 1),
                    userCharId = obj.optInt("userCharId", 0),
                    userPoseIndex = obj.optInt("userPoseIndex", 0),
                    avatarBgColor = obj.optLong("avatarBgColor", 0xFF0F4739),
                    bgThemeIndex = obj.optInt("bgThemeIndex", 1),
                    avatarCropMode = obj.optString("avatarCropMode", "full"),
                    phone = obj.optString("phone", "")
                )
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun refreshBlockedAndDeletedLists(
        forUid: String = getEffectiveUserId(),
        allMappedById: Map<String, DirectChatUser> = emptyMap()
    ) {
        val blockedSet = prefs.getStringSet("chat_blocked_v2_$forUid", emptySet()) ?: emptySet()
        val deletedSet = prefs.getStringSet("chat_deleted_friends_v2_$forUid", emptySet()) ?: emptySet()
        val savedMeta = loadKnownUsersMetadata(forUid)
        val currentMap = _directChatUsers.value.associateBy { it.id }

        fun resolveUser(uid: String, statusLabel: String): DirectChatUser {
            val base = allMappedById[uid] ?: currentMap[uid] ?: savedMeta[uid]
            return if (base != null) {
                base.copy(lastMessage = statusLabel)
            } else {
                DirectChatUser(
                    id = uid,
                    name = "Student #$uid",
                    username = "@user_$uid",
                    targetExam = "Competitive Exams",
                    avatarColor = 0xFF0F4739,
                    lastMessage = statusLabel,
                    lastMessageTime = "",
                    userDigit = uid.toIntOrNull() ?: 1
                )
            }
        }

        _blockedUsersList.value = blockedSet
            .filter { it.isNotBlank() && it != forUid }
            .map { resolveUser(it, "Blocked Student") }
            .sortedBy { it.userDigit }

        _deletedFriendsList.value = deletedSet
            .filter { it.isNotBlank() && it != forUid && it !in blockedSet }
            .map { resolveUser(it, "Deleted Friend") }
            .sortedBy { it.userDigit }
    }

    private fun loadSavedChatRequests(forUid: String = getEffectiveUserId()): Map<String, ChatRequestStatus> {
        val jsonStr = prefs.getString("user_chat_request_statuses_$forUid", null) ?: return emptyMap()
        return try {
            val json = JSONObject(jsonStr)
            val map = mutableMapOf<String, ChatRequestStatus>()
            json.keys().forEach { key ->
                if (key != forUid) {
                    val statusStr = json.optString(key, ChatRequestStatus.NONE.name)
                    map[key] = try { ChatRequestStatus.valueOf(statusStr) } catch (_: Exception) { ChatRequestStatus.NONE }
                }
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun persistChatRequestStatus(userId: String, status: ChatRequestStatus) {
        val currentUid = getEffectiveUserId()
        if (userId.isBlank() || userId == currentUid) return
        val current = loadSavedChatRequests(currentUid).toMutableMap()
        current[userId] = status
        val json = JSONObject()
        current.forEach { (k, v) ->
            if (k != currentUid) json.put(k, v.name)
        }
        prefs.edit().putString("user_chat_request_statuses_$currentUid", json.toString()).apply()
    }

    private val _fileSystemNodes = MutableStateFlow<List<FileSystemNode>>(emptyList())
    val fileSystemNodes: StateFlow<List<FileSystemNode>> = _fileSystemNodes.asStateFlow()

    private data class ApprovedTestSummary(
        val id: String,
        val folderId: String,
        val sectionType: String,
        val meaningfulSlugs: List<String>,
        val isDemoOrFree: Boolean = false,
        val isLocked: Boolean = false,
        val bundlePrice: Int = 0,
        val bundleDiamondPrice: Int = 0,
        val bundleTestIds: List<String> = emptyList(),
        val demoTestIds: List<String> = emptyList(),
        val paymentMode: String = "",
        val allowCash: Boolean = true,
        val allowDiamonds: Boolean = true
    )

    private val categoryExamsListeners = java.util.concurrent.ConcurrentHashMap<String, com.google.firebase.firestore.ListenerRegistration>()
    private val examSubExamsListeners = java.util.concurrent.ConcurrentHashMap<String, com.google.firebase.firestore.ListenerRegistration>()
    private val liveCategoryExamsMap = java.util.concurrent.ConcurrentHashMap<String, List<FileSystemNode>>()
    private val liveExamSubExamsMap = java.util.concurrent.ConcurrentHashMap<String, List<FileSystemNode>>()
    private val deletedFolderCanonPathsBySource = java.util.concurrent.ConcurrentHashMap<String, Set<String>>()
    private val parentsWithLiveSubfolderDocs = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private var liveCategoriesRootList = emptyList<FileSystemNode>()
    private var appDirDocsList = emptyList<FileSystemNode>()
    private var makerxRegistryAppDirNodes = emptyList<FileSystemNode>()
    private var makerxRegistrySettingsNodes = emptyList<FileSystemNode>()
    private var foldersCollectionDocsList = emptyList<FileSystemNode>()
    private var testReconstructedNodesFromTests = emptyList<FileSystemNode>()
    private var testReconstructedNodesFromSubmissions = emptyList<FileSystemNode>()
    private var approvedTestsFromTestsCol = emptyList<ApprovedTestSummary>()
    private var approvedTestsFromSubmissionsCol = emptyList<ApprovedTestSummary>()
    private var explicitDeletedFolderCanonPaths = emptySet<String>()
    private var explicitDeletedFolderIds = emptySet<String>()

    private var _deletedItemsRegistryIds = HashSet<String>()
    private var _deletedItemsRegistryCanons = HashSet<String>()
    private var _recycleBinDeletedIds = HashSet<String>()
    private var _recycleBinDeletedCanons = HashSet<String>()

    private fun updateLiveDeletedSets() {
        val allIds = HashSet<String>().apply {
            addAll(_deletedItemsRegistryIds)
            addAll(_recycleBinDeletedIds)
            addAll(explicitDeletedFolderIds)
        }
        val allCanons = HashSet<String>().apply {
            addAll(_deletedItemsRegistryCanons)
            addAll(_recycleBinDeletedCanons)
            addAll(explicitDeletedFolderCanonPaths)
            deletedFolderCanonPathsBySource.values.forEach { addAll(it) }
        }
        _deletedItemsRegistrySet.value = allIds
        FolderStructureSyncService.liveDeletedRegistryIds = allIds
        FolderStructureSyncService.liveDeletedCanonPaths = allCanons
    }

    private val _deletedItemsRegistrySet = MutableStateFlow<Set<String>>(emptySet())
    val deletedItemsRegistrySet: StateFlow<Set<String>> = _deletedItemsRegistrySet.asStateFlow()

    private val _testPricingControlMap = MutableStateFlow<Map<String, com.google.firebase.firestore.DocumentSnapshot>>(emptyMap())
    val testPricingControlMap: StateFlow<Map<String, com.google.firebase.firestore.DocumentSnapshot>> = _testPricingControlMap.asStateFlow()

    fun normalizeFolderPath(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw.split("/")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" / ")
    }

    private fun sanitizeHttpIconUrl(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        return if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            trimmed
        } else {
            ""
        }
    }

    private fun inferIconForFolder(name: String, sectionType: String, explicitIcon: String): String {
        val cleanExplicit = explicitIcon.trim().lowercase(java.util.Locale.ROOT)
        val safeExplicit = if (cleanExplicit.startsWith("http://") ||
            cleanExplicit.startsWith("https://") ||
            cleanExplicit in setOf("train", "car", "vehicle", "automobile", "folder", "default", "null")
        ) {
            ""
        } else {
            cleanExplicit
        }
        return com.example.ui.components.resolveFolderIconType(
            iconType = safeExplicit,
            folderName = name
        )
    }

    private val SLUG_REGEX = Regex("[^a-zA-Z0-9]+")

    private fun isSubjectWiseHint(vararg hints: String?): Boolean {
        for (h in hints) {
            if (h.isNullOrBlank()) continue
            val lower = h.trim().lowercase(java.util.Locale.ROOT)
            if (lower.contains("govt_exams") ||
                lower.contains("government_competitive") ||
                lower.contains("government & competitive")
            ) {
                return false
            }
            if (lower.contains("subject_study") ||
                lower.contains("subject_wise") ||
                lower == "subject" ||
                lower == "subjects" ||
                lower.contains("subject wise")
            ) {
                return true
            }
        }
        return false
    }

    private fun resolveFolderSectionType(
        folderName: String,
        fullPath: String,
        rawSectionType: String = "",
        sectionTitle: String = "",
        rawCategory: String = "",
        rawRootCategory: String = "",
        rawParentId: String = "",
        parentName: String = "",
        parentPath: String = "",
        rawFsPath: String = "",
        docId: String = ""
    ): String {
        val meaningful = FolderStructureSyncService.extractMeaningfulSegments(fullPath)
        val rootFolder = meaningful.firstOrNull() ?: folderName
        if (FolderStructureSyncService.isKnownCompetitiveExamSlug(rootFolder) ||
            FolderStructureSyncService.isKnownCompetitiveExamSlug(folderName) ||
            FolderStructureSyncService.isKnownCompetitiveExamSlug(parentName) ||
            FolderStructureSyncService.isKnownCompetitiveExamSlug(rawParentId)
        ) {
            return "GOVERNMENT_COMPETITIVE"
        }

        val explicitCompHints = listOf(rawSectionType, sectionTitle, rawCategory, rawRootCategory, rawParentId, parentPath, fullPath, rawFsPath)
        if (explicitCompHints.any { h ->
                val l = h.trim().lowercase(java.util.Locale.ROOT)
                l == "government_competitive" ||
                    l == "govt_exams" ||
                    l.contains("categories/govt_exams") ||
                    l.contains("government & competitive") ||
                    l.contains("competitive / government")
            }
        ) {
            return "GOVERNMENT_COMPETITIVE"
        }

        if (isSubjectWiseHint(
                rawSectionType,
                sectionTitle,
                rawCategory,
                rawRootCategory,
                rawParentId,
                parentName,
                parentPath,
                fullPath,
                rawFsPath,
                docId
            )
        ) {
            return "SUBJECT_WISE"
        }
        return "GOVERNMENT_COMPETITIVE"
    }

    private fun hasNonContainerParent(
        parentId: String?,
        parentName: String?,
        parentPath: String?
    ): Boolean {
        if (!parentId.isNullOrBlank() && !FolderStructureSyncService.isSectionContainerSegment(parentId)) return true
        if (!parentName.isNullOrBlank() && !FolderStructureSyncService.isSectionContainerSegment(parentName)) return true
        if (FolderStructureSyncService.extractMeaningfulSegments(parentPath).isNotEmpty()) return true
        return false
    }

    private fun computeFolderDepth(
        segments: List<String>,
        explicitDepth: Int? = null,
        folderName: String = "",
        parentId: String = "",
        parentName: String = "",
        parentPath: String = "",
        fullPath: String = ""
    ): Int {
        if (folderName.isNotBlank() && FolderStructureSyncService.isSectionContainerSegment(folderName)) {
            return 1
        }
        val joinedPath = fullPath.ifBlank { segments.joinToString(" / ") }
        val meaningful = FolderStructureSyncService.extractMeaningfulSegments(joinedPath)
        val hasParent = hasNonContainerParent(parentId, parentName, parentPath)
        val isFormatChild = FolderStructureSyncService.isFormatBoxSlug(folderName)

        if (meaningful.size >= 2) {
            return (meaningful.size + 1).coerceAtLeast(3)
        }
        if (hasParent || isFormatChild) {
            return if (explicitDepth != null && explicitDepth >= 3) explicitDepth else 3
        }
        if (explicitDepth != null && explicitDepth >= 2) {
            return explicitDepth
        }
        return 2
    }

    private fun isTrueRootFolderNode(node: FileSystemNode): Boolean {
        if (node.title.isBlank()) return false
        if (FolderStructureSyncService.isSectionContainerSegment(node.title)) return false
        if (FolderStructureSyncService.isFormatBoxSlug(node.title)) return false
        val meaningful = FolderStructureSyncService.extractMeaningfulSegments(node.fullPath)
        if (meaningful.size > 1) return false
        return true
    }

    private fun extractMainExamOrSubjectFromSegments(segments: List<String>, fallback: String): String {
        val nonContainer = segments.filterNot { FolderStructureSyncService.isSectionContainerSegment(it) }
        return nonContainer.firstOrNull()?.takeIf { it.isNotBlank() } ?: fallback
    }

    private fun isSyntheticDeletedOrGhostDoc(doc: com.google.firebase.firestore.DocumentSnapshot): Boolean {
        val idLower = doc.id.trim().lowercase(java.util.Locale.ROOT)
        if (idLower.startsWith("category_del_") ||
            idLower.startsWith("folder_del_") ||
            idLower.startsWith("del_folder_")
        ) {
            return true
        }
        val hasExplicitName = !(doc.getString("name").isNullOrBlank() &&
            doc.getString("title").isNullOrBlank() &&
            doc.getString("examName").isNullOrBlank() &&
            doc.getString("folderName").isNullOrBlank())
        if (!hasExplicitName && (
                idLower.startsWith("competitive_government__") ||
                idLower.startsWith("competitive_subject_") ||
                idLower.contains("__")
            )
        ) {
            return true
        }
        return false
    }

    private fun parseAppDirectoryDoc(
        doc: com.google.firebase.firestore.DocumentSnapshot,
        defaultSectionType: String = ""
    ): FileSystemNode? {
        val docIdLower = doc.id.trim().lowercase(java.util.Locale.ROOT)
        if (docIdLower == "master_tree" ||
            docIdLower == "deleted_folders" ||
            docIdLower == "manifest" ||
            docIdLower == "folder_structure" ||
            docIdLower == "makerx_folder_registry" ||
            docIdLower == "competitive" ||
            docIdLower == "govt_exams" ||
            docIdLower == "subject_study" ||
            docIdLower == "subject_wise"
        ) return null
        if (isSyntheticDeletedOrGhostDoc(doc) || FolderStructureSyncService.isFolderDocDeleted(doc)) return null

        val status = (doc.getString("status") ?: "ACTIVE").trim().uppercase(java.util.Locale.ROOT)

        val rawFullPath = (
            doc.getString("fullPath")
                ?: doc.getString("displayPath")
                ?: doc.getString("folderPath")
                ?: doc.getString("cleanFolderPath")
                ?: doc.getString("path")
                ?: ""
            ).trim()
        val pathSegmentsRaw = (doc.get("pathSegments") as? List<*>)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
            ?: emptyList()
        val initialSegments = if (pathSegmentsRaw.isNotEmpty()) {
            pathSegmentsRaw
        } else {
            rawFullPath.split("/").map { it.trim() }.filter { it.isNotEmpty() }
        }

        val name = (doc.getString("name") ?: doc.getString("title") ?: doc.getString("folderName") ?: initialSegments.lastOrNull() ?: "").trim()
        val baseFullPath = if (rawFullPath.isNotBlank()) {
            normalizeFolderPath(rawFullPath)
        } else {
            initialSegments.joinToString(" / ")
        }
        if (name.isBlank() && baseFullPath.isBlank()) return null

        val cleanId = (doc.getString("id") ?: doc.id).trim().ifBlank { doc.id }
        val hindiTitle = (doc.getString("hindiTitle") ?: doc.getString("subtitle") ?: "").trim()

        val rawParentId = (doc.getString("parentId") ?: doc.getString("parent_id") ?: doc.getString("parentFolderId") ?: "").trim()
        val rawParentName = (doc.getString("parentName") ?: doc.getString("parentFolder") ?: "").trim()
        val rawParentPath = (doc.getString("parentPath") ?: doc.getString("parentDisplayPath") ?: "").trim()

        val parentPath = when {
            rawParentPath.isNotBlank() -> normalizeFolderPath(rawParentPath)
            initialSegments.size > 1 -> initialSegments.dropLast(1).joinToString(" / ")
            rawParentName.isNotBlank() && !FolderStructureSyncService.isSectionContainerSegment(rawParentName) -> normalizeFolderPath(rawParentName)
            else -> ""
        }

        val parentName = when {
            rawParentName.isNotBlank() -> rawParentName
            parentPath.isNotBlank() -> parentPath.split("/").map { it.trim() }.lastOrNull { it.isNotEmpty() }.orEmpty()
            initialSegments.size > 1 -> initialSegments.dropLast(1).lastOrNull().orEmpty()
            else -> ""
        }

        val parentId = rawParentId.ifBlank { parentName }

        val hasNonRootParent = hasNonContainerParent(rawParentId, parentName, parentPath)
        val baseMeaningful = FolderStructureSyncService.extractMeaningfulSegments(baseFullPath)
        val fullPath = if (hasNonRootParent && baseMeaningful.size <= 1 && name.isNotBlank()) {
            val parentPrefix = parentPath.takeIf { FolderStructureSyncService.extractMeaningfulSegments(it).isNotEmpty() }
                ?: parentName.takeIf { it.isNotBlank() && !FolderStructureSyncService.isSectionContainerSegment(it) }
                ?: rawParentId.takeIf { it.isNotBlank() && !FolderStructureSyncService.isSectionContainerSegment(it) }
                ?: ""
            if (parentPrefix.isNotBlank() && !parentPrefix.equals(name, ignoreCase = true)) {
                normalizeFolderPath("$parentPrefix / $name")
            } else {
                baseFullPath.ifBlank { name }
            }
        } else {
            baseFullPath.ifBlank { name }
        }

        val segments = fullPath.split("/").map { it.trim() }.filter { it.isNotEmpty() }

        val sectionTitle = (doc.getString("sectionTitle") ?: "").trim()
        val rawSectionType = (
            doc.getString("sectionType")
                ?: doc.getString("categoryId")
                ?: defaultSectionType
            ).trim()
        val rawCategory = (doc.getString("category") ?: "").trim()
        val rawRootCategory = (doc.getString("rootCategory") ?: "").trim()
        val rawFsPath = (doc.getString("firestorePath") ?: doc.getString("folderFirestorePath") ?: "").trim()

        val sectionType = resolveFolderSectionType(
            folderName = name,
            fullPath = fullPath,
            rawSectionType = rawSectionType,
            sectionTitle = sectionTitle,
            rawCategory = rawCategory,
            rawRootCategory = rawRootCategory,
            rawParentId = rawParentId,
            parentName = parentName,
            parentPath = parentPath,
            rawFsPath = rawFsPath,
            docId = doc.id
        )

        val rootCategory = rawRootCategory.ifBlank {
            if (sectionType == "SUBJECT_WISE") "Subject Wise Study" else (segments.firstOrNull() ?: "Competitive")
        }
        val explicitDepth = try {
            doc.getLong("depth")?.toInt() ?: doc.getLong("level")?.toInt()
        } catch (_: Exception) {
            null
        }
        val depth = computeFolderDepth(
            segments = segments,
            explicitDepth = explicitDepth,
            folderName = name,
            parentId = parentId,
            parentName = parentName,
            parentPath = parentPath,
            fullPath = fullPath
        )

        val subfolderNames = try {
            (doc.get("subfolderNames") as? List<*>)
                ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }

        val hasChildren = try {
            (doc.getBoolean("hasChildren") ?: false) || subfolderNames.isNotEmpty()
        } catch (_: Exception) {
            subfolderNames.isNotEmpty()
        }

        val examName = if (depth == 2) {
            name
        } else {
            extractMainExamOrSubjectFromSegments(segments, parentName.ifBlank { name })
        }

        val rawIconUrlField = (doc.getString("iconUrl") ?: "").trim()
        val explicitIcon = (doc.getString("iconType") ?: doc.getString("iconName") ?: doc.getString("icon") ?: rawIconUrlField).trim()
        val iconType = inferIconForFolder(name, sectionType, explicitIcon)
        val iconUrl = sanitizeHttpIconUrl(rawIconUrlField)
        val iconBgColor = (doc.getString("iconBgColor") ?: "").trim()
        val badgeText = (doc.getString("badgeText") ?: doc.getString("badge") ?: "").trim()
        val badgeColor = (doc.getString("badgeColor") ?: "").trim()
        val sortOrder = try {
            doc.getLong("order")?.toInt()
                ?: doc.getLong("sortOrder")?.toInt()
                ?: 0
        } catch (_: Exception) {
            0
        }

        val resolvedFsPath = rawFsPath.ifBlank {
            FolderStructureSyncService.buildCandidateFirestorePaths(fullPath, sectionType).firstOrNull().orEmpty()
        }
        val rawPriceVal = extractSafePrice(doc)
        val rawDiamondPriceVal = extractSafeDiamondPrice(doc)
        val rawBundlePriceVal = extractSafeBundlePrice(doc, rawPriceVal)
        val rawBundleDiamondPriceVal = extractSafeBundleDiamondPrice(doc, rawDiamondPriceVal)
        val (resolvedMode, allowCashVal, allowDiamondsVal) = extractPaymentModeInfo(
            doc = doc,
            priceVal = if (rawBundlePriceVal > 0) rawBundlePriceVal else rawPriceVal,
            diamondPriceVal = if (rawBundleDiamondPriceVal > 0) rawBundleDiamondPriceVal else rawDiamondPriceVal
        )
        val priceVal = if (!allowCashVal) 0 else rawPriceVal
        val diamondPriceVal = if (!allowDiamondsVal) 0 else rawDiamondPriceVal
        val bundlePriceVal = if (!allowCashVal) 0 else rawBundlePriceVal
        val bundleDiamondPriceVal = if (!allowDiamondsVal) 0 else rawBundleDiamondPriceVal
        val demoTestIds = extractSafeStringList(doc, "demoTestIds", "freeDemoTestIds")
        val bundleTestIds = extractSafeStringList(doc, "bundleTestIds", "lockedTestIds")
        val hasDemoTests = extractSafeBoolean(doc, "hasDemoTests", "allowFreeDemo", "hasFreeDemo") == true || demoTestIds.isNotEmpty()
        val allowFreeDemo = extractSafeBoolean(doc, "allowFreeDemo", "hasDemoTests", "hasFreeDemo") == true || hasDemoTests
        val isBatchBundle = extractSafeBoolean(doc, "isBatchBundle", "isBundle", "batchBundle") == true || bundleTestIds.isNotEmpty()
        val explicitLocked = extractSafeBoolean(doc, "isLocked", "locked")
        val explicitPaid = extractSafeBoolean(doc, "isPaid", "paid", "is_paid")
        val hasAnyPrice = priceVal > 0 || diamondPriceVal > 0 || bundlePriceVal > 0 || bundleDiamondPriceVal > 0
        val resolvedLocked = (explicitLocked == true) || hasAnyPrice || status == "LOCKED"
        val resolvedPaid = (explicitPaid == true) || hasAnyPrice

        return FileSystemNode(
            id = cleanId,
            category = if (sectionType == "SUBJECT_WISE") "Subject Wise Study" else rootCategory,
            title = name,
            subtitle = hindiTitle,
            examName = examName,
            level = depth,
            parentId = parentId,
            subExamsList = subfolderNames,
            selectedContentTypes = emptyList(),
            iconType = iconType,
            iconName = iconType,
            iconUrl = iconUrl,
            iconBgColor = iconBgColor,
            badgeText = badgeText,
            badgeColor = badgeColor,
            sortOrder = sortOrder,
            folderPath = fullPath,
            firestorePath = resolvedFsPath,
            examId = cleanSlug(examName),
            subExamId = if (depth >= 3) cleanId else "",
            fullPath = fullPath,
            parentPath = parentPath,
            parentName = parentName,
            sectionType = sectionType,
            sectionTitle = sectionTitle.ifBlank {
                if (sectionType == "SUBJECT_WISE") "Subject Wise Study Matrix" else "Government & Competitive Exams"
            },
            rootCategory = rootCategory,
            depth = depth,
            pathSegments = segments,
            hasChildren = hasChildren,
            subfolderNames = subfolderNames,
            status = status,
            isLocked = resolvedLocked,
            isPaid = resolvedPaid,
            price = if (priceVal > 0) priceVal else bundlePriceVal,
            diamondPrice = if (diamondPriceVal > 0) diamondPriceVal else bundleDiamondPriceVal,
            isBatchBundle = isBatchBundle,
            hasDemoTests = hasDemoTests,
            allowFreeDemo = allowFreeDemo,
            demoTestIds = demoTestIds,
            bundleTestIds = bundleTestIds,
            bundlePrice = bundlePriceVal,
            bundleDiamondPrice = bundleDiamondPriceVal,
            paymentMode = resolvedMode,
            allowCash = allowCashVal,
            allowDiamonds = allowDiamondsVal
        )
    }

    private fun extractPaymentModeInfo(
        doc: com.google.firebase.firestore.DocumentSnapshot,
        priceVal: Int,
        diamondPriceVal: Int
    ): Triple<String, Boolean, Boolean> {
        val rawMode = (doc.getString("paymentMode") ?: doc.getString("unlockMode") ?: doc.getString("purchaseMode") ?: "").trim()
        val expCash = extractSafeBoolean(doc, "allowCash", "cashAllowed", "enableCash")
        val expDiamonds = extractSafeBoolean(doc, "allowDiamonds", "diamondsAllowed", "enableDiamonds")
        val mode = resolvePaymentMode(rawMode, expCash, expDiamonds, priceVal, diamondPriceVal)
        return Triple(mode, mode != "DIAMOND_ONLY", mode != "CASH_ONLY")
    }

    private fun extractPaymentModeInfoFromMap(
        item: Map<*, *>,
        priceVal: Int,
        diamondPriceVal: Int
    ): Triple<String, Boolean, Boolean> {
        val rawMode = (item["paymentMode"] ?: item["unlockMode"] ?: item["purchaseMode"] ?: "").toString().trim()
        val expCash = item["allowCash"] as? Boolean
        val expDiamonds = item["allowDiamonds"] as? Boolean
        val mode = resolvePaymentMode(rawMode, expCash, expDiamonds, priceVal, diamondPriceVal)
        return Triple(mode, mode != "DIAMOND_ONLY", mode != "CASH_ONLY")
    }

    private fun extractSafePrice(doc: com.google.firebase.firestore.DocumentSnapshot): Int {
        for (key in listOf("price", "bundlePrice", "rupeePrice", "priceInRupees", "folderPrice", "cost", "fee", "amount")) {
            val raw = doc.get(key) ?: continue
            val parsed = when (raw) {
                is Number -> raw.toDouble().toInt()
                is String -> raw.replace(Regex("[^0-9.]"), "").trim().toDoubleOrNull()?.toInt()
                else -> null
            } ?: continue
            if (parsed > 0) return parsed
        }
        return 0
    }

    private fun extractSafeBundlePrice(doc: com.google.firebase.firestore.DocumentSnapshot, fallbackPrice: Int): Int {
        for (key in listOf("bundlePrice", "price", "rupeePrice", "priceInRupees", "folderPrice", "cost", "fee", "amount")) {
            val raw = doc.get(key) ?: continue
            val parsed = when (raw) {
                is Number -> raw.toDouble().toInt()
                is String -> raw.replace(Regex("[^0-9.]"), "").trim().toDoubleOrNull()?.toInt()
                else -> null
            } ?: continue
            if (parsed > 0) return parsed
        }
        return fallbackPrice
    }

    private fun extractSafeDiamondPrice(doc: com.google.firebase.firestore.DocumentSnapshot): Int {
        for (key in listOf("diamondPrice", "bundleDiamondPrice", "diamondRate", "diamondsRequired", "diamondCost", "diamonds")) {
            val raw = doc.get(key) ?: continue
            val parsed = when (raw) {
                is Number -> raw.toDouble().toInt()
                is String -> raw.replace(Regex("[^0-9.]"), "").trim().toDoubleOrNull()?.toInt()
                else -> null
            } ?: continue
            if (parsed > 0) return parsed
        }
        return 0
    }

    private fun extractSafeBundleDiamondPrice(doc: com.google.firebase.firestore.DocumentSnapshot, fallbackDiamondPrice: Int): Int {
        for (key in listOf("bundleDiamondPrice", "diamondPrice", "diamondRate", "diamondsRequired", "diamondCost", "diamonds")) {
            val raw = doc.get(key) ?: continue
            val parsed = when (raw) {
                is Number -> raw.toDouble().toInt()
                is String -> raw.replace(Regex("[^0-9.]"), "").trim().toDoubleOrNull()?.toInt()
                else -> null
            } ?: continue
            if (parsed > 0) return parsed
        }
        return fallbackDiamondPrice
    }

    private fun extractSafeStringList(doc: com.google.firebase.firestore.DocumentSnapshot, vararg keys: String): List<String> {
        for (key in keys) {
            val list = (doc.get(key) as? List<*>)
                ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?.distinct()
            if (!list.isNullOrEmpty()) return list
        }
        return emptyList()
    }

    private fun extractSafeBoolean(doc: com.google.firebase.firestore.DocumentSnapshot, vararg keys: String): Boolean? {
        for (key in keys) {
            val raw = doc.get(key) ?: continue
            when (raw) {
                is Boolean -> return raw
                is String -> {
                    val l = raw.trim().lowercase(java.util.Locale.ROOT)
                    if (l == "true" || l == "1" || l == "yes") return true
                    if (l == "false" || l == "0" || l == "no") return false
                }
                is Number -> return raw.toInt() != 0
            }
        }
        return null
    }

    /**
     * Parses Source B: MakerX Folder Registry documents (`app_directory/makerx_folder_registry`
     * and `settings/makerx_folder_registry`), which store a `folders` Map (`Map<String, Map<String, Any>>`)
     * containing every folder created in MakerX/AdminX across all nesting depths (levels 2 to 6+).
     */
    private fun parseMakerXFolderRegistryDoc(
        doc: com.google.firebase.firestore.DocumentSnapshot
    ): Pair<List<FileSystemNode>, Set<String>> {
        if (!doc.exists()) return emptyList<FileSystemNode>() to emptySet()
        val parsedNodes = mutableListOf<FileSystemNode>()
        val deletedCanonPaths = mutableSetOf<String>()

        fun processFolderEntry(entryKey: String, item: Map<*, *>) {
            val rawFullPath = (
                item["fullPath"]
                    ?: item["displayPath"]
                    ?: item["folderPath"]
                    ?: item["cleanFolderPath"]
                    ?: item["path"]
                    ?: ""
                ).toString().trim()
            val rawParentPath = (
                item["parentPath"]
                    ?: item["parentDisplayPath"]
                    ?: ""
                ).toString().trim()
            val rawName = (
                item["title"]
                    ?: item["name"]
                    ?: item["folderName"]
                    ?: ""
                ).toString().trim()

            if (FolderStructureSyncService.isFolderMapDeleted(item)) {
                val c = FolderStructureSyncService.canonicalizeFolderPath(rawFullPath.ifBlank { rawName })
                if (c.isNotBlank()) deletedCanonPaths.add(c)
                return
            }

            val pathSegmentsRaw = (item["pathSegments"] as? List<*>)
                ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                .orEmpty()
            val initialSegments = if (pathSegmentsRaw.isNotEmpty()) {
                pathSegmentsRaw
            } else {
                rawFullPath.split("/").map { it.trim() }.filter { it.isNotEmpty() }
            }

            val name = rawName.ifBlank { initialSegments.lastOrNull().orEmpty() }.trim()
            val baseFullPath = when {
                rawFullPath.isNotBlank() -> normalizeFolderPath(rawFullPath)
                initialSegments.isNotEmpty() -> initialSegments.joinToString(" / ")
                rawParentPath.isNotBlank() && name.isNotBlank() -> normalizeFolderPath("$rawParentPath / $name")
                else -> name
            }
            if (name.isBlank() && baseFullPath.isBlank()) return
            if (FolderStructureSyncService.isSectionContainerSegment(name) &&
                FolderStructureSyncService.extractMeaningfulSegments(baseFullPath).isEmpty()
            ) return

            val cleanId = (item["id"] ?: entryKey).toString().trim().ifBlank { cleanSlug(name) }
            val hindiTitle = (item["hindiTitle"] ?: item["subtitle"] ?: "").toString().trim()
            val rawParentId = (item["parentId"] ?: item["parent_id"] ?: item["parentFolderId"] ?: "").toString().trim()
            val rawParentName = (item["parentName"] ?: item["parentFolder"] ?: "").toString().trim()

            val parentPath = when {
                rawParentPath.isNotBlank() -> normalizeFolderPath(rawParentPath)
                initialSegments.size > 1 -> initialSegments.dropLast(1).joinToString(" / ")
                rawParentName.isNotBlank() && !FolderStructureSyncService.isSectionContainerSegment(rawParentName) -> normalizeFolderPath(rawParentName)
                else -> ""
            }
            val parentName = when {
                rawParentName.isNotBlank() -> rawParentName
                parentPath.isNotBlank() -> parentPath.split("/").map { it.trim() }.lastOrNull { it.isNotEmpty() }.orEmpty()
                initialSegments.size > 1 -> initialSegments.dropLast(1).lastOrNull().orEmpty()
                else -> ""
            }
            val parentId = rawParentId.ifBlank { parentName }

            val hasNonRootParent = hasNonContainerParent(rawParentId, parentName, parentPath)
            val baseMeaningful = FolderStructureSyncService.extractMeaningfulSegments(baseFullPath)
            val fullPath = if (hasNonRootParent && baseMeaningful.size <= 1 && name.isNotBlank()) {
                val parentPrefix = parentPath.takeIf { FolderStructureSyncService.extractMeaningfulSegments(it).isNotEmpty() }
                    ?: parentName.takeIf { it.isNotBlank() && !FolderStructureSyncService.isSectionContainerSegment(it) }
                    ?: rawParentId.takeIf { it.isNotBlank() && !FolderStructureSyncService.isSectionContainerSegment(it) }
                    ?: ""
                if (parentPrefix.isNotBlank() && !parentPrefix.equals(name, ignoreCase = true)) {
                    normalizeFolderPath("$parentPrefix / $name")
                } else {
                    baseFullPath.ifBlank { name }
                }
            } else {
                baseFullPath.ifBlank { name }
            }

            val segments = fullPath.split("/").map { it.trim() }.filter { it.isNotEmpty() }
            val rawSecType = (
                item["sectionType"]
                    ?: item["categoryId"]
                    ?: item["category"]
                    ?: ""
                ).toString().trim()
            val rawSecTitle = (item["sectionTitle"] ?: "").toString().trim()
            val rawRootCat = (item["rootCategory"] ?: "").toString().trim()
            val rawFsPath = (item["firestorePath"] ?: item["folderFirestorePath"] ?: "").toString().trim()

            val sectionType = resolveFolderSectionType(
                folderName = name,
                fullPath = fullPath,
                rawSectionType = rawSecType,
                sectionTitle = rawSecTitle,
                rawRootCategory = rawRootCat,
                rawParentId = rawParentId,
                parentName = parentName,
                parentPath = parentPath,
                rawFsPath = rawFsPath,
                docId = entryKey
            )
            val sectionTitle = rawSecTitle.ifBlank {
                if (sectionType == "SUBJECT_WISE") "Subject Wise Study Matrix" else "Government & Competitive Exams"
            }
            val rootCat = if (sectionType == "SUBJECT_WISE") "Subject Wise Study" else "Competitive"

            val explicitDepth = (item["depth"] as? Number)?.toInt() ?: (item["level"] as? Number)?.toInt()
            val depth = computeFolderDepth(
                segments = segments,
                explicitDepth = explicitDepth,
                folderName = name,
                parentId = parentId,
                parentName = parentName,
                parentPath = parentPath,
                fullPath = fullPath
            )

            val subNames = (item["subfolderNames"] as? List<*>)
                ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                .orEmpty()
            val hasChildren = (item["hasChildren"] as? Boolean) == true || subNames.isNotEmpty()
            val examName = if (depth == 2) name else extractMainExamOrSubjectFromSegments(segments, parentName.ifBlank { name })

            val rawIconUrl = (item["iconUrl"] ?: "").toString().trim()
            val explicitIcon = (item["iconType"] ?: item["iconName"] ?: item["icon"] ?: rawIconUrl).toString().trim()
            val iconType = inferIconForFolder(name, sectionType, explicitIcon)
            val iconUrl = sanitizeHttpIconUrl(rawIconUrl)
            val order = (item["order"] as? Number)?.toInt() ?: (item["sortOrder"] as? Number)?.toInt() ?: 0
            val status = (item["status"] ?: "ACTIVE").toString().trim().uppercase(java.util.Locale.ROOT)
            val rawPriceVal = ((item["price"] ?: item["bundlePrice"]) as? Number)?.toInt() ?: 0
            val rawDiamondPriceVal = ((item["diamondPrice"] ?: item["bundleDiamondPrice"] ?: item["diamondsRequired"]) as? Number)?.toInt() ?: 0
            val rawBundlePriceVal = ((item["bundlePrice"] ?: item["price"]) as? Number)?.toInt() ?: rawPriceVal
            val rawBundleDiamondPriceVal = ((item["bundleDiamondPrice"] ?: item["diamondPrice"] ?: item["diamondsRequired"]) as? Number)?.toInt() ?: rawDiamondPriceVal
            val (regMode, regAllowCash, regAllowDiamonds) = extractPaymentModeInfoFromMap(
                item = item,
                priceVal = if (rawBundlePriceVal > 0) rawBundlePriceVal else rawPriceVal,
                diamondPriceVal = if (rawBundleDiamondPriceVal > 0) rawBundleDiamondPriceVal else rawDiamondPriceVal
            )
            val priceVal = if (!regAllowCash) 0 else rawPriceVal
            val diamondPriceVal = if (!regAllowDiamonds) 0 else rawDiamondPriceVal
            val bundlePriceVal = if (!regAllowCash) 0 else rawBundlePriceVal
            val bundleDiamondPriceVal = if (!regAllowDiamonds) 0 else rawBundleDiamondPriceVal
            val demoIds = (item["demoTestIds"] as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }.orEmpty()
            val bundleIds = (item["bundleTestIds"] as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }.orEmpty()
            val hasDemo = (item["hasDemoTests"] as? Boolean) == true || (item["allowFreeDemo"] as? Boolean) == true || demoIds.isNotEmpty()
            val isBatchBundle = (item["isBatchBundle"] as? Boolean) == true || bundleIds.isNotEmpty()
            val hasAnyRegPrice = priceVal > 0 || diamondPriceVal > 0 || bundlePriceVal > 0 || bundleDiamondPriceVal > 0
            val isLocked = (item["isLocked"] as? Boolean) == true || status == "LOCKED" || hasAnyRegPrice
            val isPaid = (item["isPaid"] as? Boolean) == true || hasAnyRegPrice

            val resolvedFsPath = rawFsPath.ifBlank {
                FolderStructureSyncService.buildCandidateFirestorePaths(fullPath, sectionType).firstOrNull().orEmpty()
            }

            parsedNodes.add(
                FileSystemNode(
                    id = cleanId,
                    category = rootCat,
                    title = name,
                    subtitle = hindiTitle,
                    examName = examName,
                    level = depth,
                    parentId = parentId,
                    subExamsList = subNames,
                    subfolderNames = subNames,
                    iconType = iconType,
                    iconName = iconType,
                    iconUrl = iconUrl,
                    sortOrder = order,
                    folderPath = fullPath,
                    firestorePath = resolvedFsPath,
                    examId = cleanSlug(examName),
                    subExamId = if (depth >= 3) cleanId else "",
                    fullPath = fullPath,
                    parentPath = parentPath,
                    parentName = parentName,
                    sectionType = sectionType,
                    sectionTitle = sectionTitle,
                    rootCategory = rootCat,
                    depth = depth,
                    pathSegments = segments,
                    hasChildren = hasChildren,
                    status = status,
                    isLocked = isLocked,
                    isPaid = isPaid,
                    price = priceVal,
                    diamondPrice = diamondPriceVal,
                    isBatchBundle = isBatchBundle,
                    hasDemoTests = hasDemo,
                    allowFreeDemo = hasDemo,
                    demoTestIds = demoIds,
                    bundleTestIds = bundleIds,
                    bundlePrice = bundlePriceVal,
                    bundleDiamondPrice = bundleDiamondPriceVal,
                    paymentMode = regMode,
                    allowCash = regAllowCash,
                    allowDiamonds = regAllowDiamonds
                )
            )
        }

        val foldersField = doc.get("folders") ?: doc.get("registry") ?: doc.get("nodes") ?: doc.get("directory")
        when (foldersField) {
            is Map<*, *> -> {
                for ((k, v) in foldersField.entries) {
                    val keyStr = k?.toString()?.trim().orEmpty()
                    val mapVal = v as? Map<*, *> ?: continue
                    processFolderEntry(keyStr, mapVal)
                }
            }
            is List<*> -> {
                for ((idx, v) in foldersField.withIndex()) {
                    val mapVal = v as? Map<*, *> ?: continue
                    processFolderEntry("item_$idx", mapVal)
                }
            }
        }

        // Also check if top-level fields in the doc itself are folder map entries
        val docMap = doc.data.orEmpty()
        for ((k, v) in docMap.entries) {
            if (k in setOf("folders", "registry", "nodes", "directory", "updatedAt", "lastUpdated", "version")) continue
            val mapVal = v as? Map<*, *> ?: continue
            if (mapVal.containsKey("fullPath") || mapVal.containsKey("displayPath") || mapVal.containsKey("folderPath") || mapVal.containsKey("title") || mapVal.containsKey("name")) {
                processFolderEntry(k, mapVal)
            }
        }

        return parsedNodes to deletedCanonPaths
    }

    private fun parseMasterTreeDoc(doc: com.google.firebase.firestore.DocumentSnapshot): List<FileSystemNode> {
        if (!doc.exists()) return emptyList()
        val results = mutableListOf<FileSystemNode>()
        val rootCat = (doc.getString("root") ?: "Competitive").trim()
        val knownSubjectSlugs = HashSet<String>()

        fun parseNestedList(
            rawList: Any?,
            defaultSecType: String,
            defaultSecTitle: String,
            currentParentPath: String,
            currentParentName: String,
            currentDepth: Int
        ) {
            val list = rawList as? List<*> ?: return
            for (item in list) {
                when (item) {
                    is Map<*, *> -> {
                        if (FolderStructureSyncService.isFolderMapDeleted(item)) continue
                        val status = (item["status"] ?: "ACTIVE").toString().trim().uppercase(java.util.Locale.ROOT)

                        val name = (item["name"] ?: item["title"] ?: item["folderName"] ?: "").toString().trim()
                        val rawParentId = (item["parentId"] ?: item["parent_id"] ?: "").toString().trim()
                        val rawParent = (item["parentPath"] ?: item["parentDisplayPath"] ?: "").toString().trim()
                        val parentPath = if (rawParent.isNotBlank()) normalizeFolderPath(rawParent) else currentParentPath
                        val parentName = (item["parentName"] ?: currentParentName).toString().trim()
                        val parentId = rawParentId.ifBlank { parentName }

                        val rawFullPath = (item["fullPath"] ?: item["displayPath"] ?: item["folderPath"] ?: item["path"] ?: "").toString().trim()
                        val fullPath = if (rawFullPath.isNotBlank()) {
                            normalizeFolderPath(rawFullPath)
                        } else if (name.isNotBlank()) {
                            normalizeFolderPath("$parentPath / $name")
                        } else ""

                        val segments = (item["pathSegments"] as? List<*>)
                            ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                            ?.takeIf { it.isNotEmpty() }
                            ?: fullPath.split("/").map { it.trim() }.filter { it.isNotEmpty() }

                        val resolvedName = name.ifBlank { segments.lastOrNull() ?: "" }
                        if (resolvedName.isBlank() || fullPath.isBlank()) continue

                        val rawSecType = (item["sectionType"] ?: item["category"] ?: defaultSecType).toString().trim()
                        val rawSecTitle = (item["sectionTitle"] ?: defaultSecTitle).toString().trim()
                        val rawFsPath = (item["firestorePath"] ?: item["folderFirestorePath"] ?: "").toString().trim()
                        val rootSegSlug = FolderStructureSyncService.extractMeaningfulSegments(fullPath).firstOrNull()?.let { cleanSlug(it) }.orEmpty()

                        val sectionType = when {
                            FolderStructureSyncService.isKnownCompetitiveExamSlug(rootSegSlug) ||
                                FolderStructureSyncService.isKnownCompetitiveExamSlug(resolvedName) -> "GOVERNMENT_COMPETITIVE"
                            resolveFolderSectionType(
                                folderName = resolvedName,
                                fullPath = fullPath,
                                rawSectionType = rawSecType,
                                sectionTitle = rawSecTitle,
                                rawParentId = parentId,
                                parentName = parentName,
                                parentPath = parentPath,
                                rawFsPath = rawFsPath
                            ) == "SUBJECT_WISE" -> "SUBJECT_WISE"
                            defaultSecType == "SUBJECT_WISE" -> "SUBJECT_WISE"
                            rootSegSlug.isNotBlank() && rootSegSlug in knownSubjectSlugs -> "SUBJECT_WISE"
                            else -> "GOVERNMENT_COMPETITIVE"
                        }
                        if (sectionType == "SUBJECT_WISE" && !FolderStructureSyncService.isKnownCompetitiveExamSlug(resolvedName)) {
                            knownSubjectSlugs.add(cleanSlug(resolvedName))
                            if (rootSegSlug.isNotBlank()) knownSubjectSlugs.add(rootSegSlug)
                        }

                        val sectionTitle = rawSecTitle.ifBlank {
                            if (sectionType == "SUBJECT_WISE") "Subject Wise Study Matrix" else "Government & Competitive Exams"
                        }

                        val id = (item["id"] ?: cleanSlug(resolvedName)).toString().trim().ifBlank { cleanSlug(resolvedName) }
                        val hindiTitle = (item["hindiTitle"] ?: item["subtitle"] ?: "").toString().trim()
                        val explicitDepth = (item["depth"] as? Number)?.toInt() ?: (item["level"] as? Number)?.toInt()
                        val depth = computeFolderDepth(
                            segments = segments,
                            explicitDepth = explicitDepth ?: currentDepth,
                            folderName = resolvedName,
                            parentId = parentId,
                            parentName = parentName,
                            parentPath = parentPath,
                            fullPath = fullPath
                        )
                        val order = (item["order"] as? Number)?.toInt() ?: (item["sortOrder"] as? Number)?.toInt() ?: 0

                        val subNames = (item["subfolderNames"] as? List<*>)
                            ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                            ?: emptyList()

                        val childListObj = item["subfolders"] ?: item["children"] ?: item["folders"] ?: item["subExams"] ?: item["items"]
                        val hasChildren = (item["hasChildren"] as? Boolean) == true ||
                            subNames.isNotEmpty() ||
                            (childListObj is List<*> && childListObj.isNotEmpty())

                        val examName = if (depth == 2) resolvedName else extractMainExamOrSubjectFromSegments(segments, parentName.ifBlank { resolvedName })
                        val iconType = inferIconForFolder(resolvedName, sectionType, (item["iconType"] ?: "").toString().trim())

                        val resolvedFsPath = rawFsPath.ifBlank {
                            FolderStructureSyncService.buildCandidateFirestorePaths(fullPath, sectionType).firstOrNull().orEmpty()
                        }

                        results.add(
                            FileSystemNode(
                                id = id,
                                category = if (sectionType == "SUBJECT_WISE") "Subject Wise Study" else rootCat,
                                title = resolvedName,
                                subtitle = hindiTitle,
                                examName = examName,
                                level = depth,
                                parentId = parentId,
                                subExamsList = subNames,
                                iconType = iconType,
                                iconName = iconType,
                                sortOrder = order,
                                folderPath = fullPath,
                                firestorePath = resolvedFsPath,
                                examId = cleanSlug(examName),
                                subExamId = if (depth >= 3) id else "",
                                fullPath = fullPath,
                                parentPath = parentPath,
                                parentName = parentName,
                                sectionType = sectionType,
                                sectionTitle = sectionTitle,
                                rootCategory = if (sectionType == "SUBJECT_WISE") "Subject Wise Study" else rootCat,
                                depth = depth,
                                pathSegments = segments,
                                hasChildren = hasChildren,
                                subfolderNames = subNames,
                                status = status,
                                isLocked = (item["isLocked"] as? Boolean) == true || status == "LOCKED" || ((item["price"] as? Number)?.toInt() ?: 0) > 0 || (((item["diamondPrice"] ?: item["diamondsRequired"]) as? Number)?.toInt() ?: 0) > 0,
                                isPaid = (item["isPaid"] as? Boolean) == true || ((item["price"] as? Number)?.toInt() ?: 0) > 0 || (((item["diamondPrice"] ?: item["diamondsRequired"]) as? Number)?.toInt() ?: 0) > 0,
                                price = (item["price"] as? Number)?.toInt() ?: 0,
                                diamondPrice = ((item["diamondPrice"] ?: item["diamondsRequired"]) as? Number)?.toInt() ?: 0
                            )
                        )

                        if (childListObj is List<*>) {
                            parseNestedList(
                                rawList = childListObj,
                                defaultSecType = sectionType,
                                defaultSecTitle = sectionTitle,
                                currentParentPath = fullPath,
                                currentParentName = resolvedName,
                                currentDepth = depth + 1
                            )
                        }
                    }
                    is String -> {
                        val folderName = item.trim()
                        if (folderName.isNotBlank()) {
                            val fullPath = if (folderName.contains("/")) normalizeFolderPath(folderName) else "$currentParentPath / $folderName"
                            val segments = fullPath.split("/").map { it.trim() }.filter { it.isNotEmpty() }
                            val resolvedName = segments.lastOrNull() ?: folderName
                            val depth = computeFolderDepth(
                                segments = segments,
                                explicitDepth = currentDepth,
                                folderName = resolvedName,
                                parentId = currentParentName,
                                parentName = currentParentName,
                                parentPath = currentParentPath,
                                fullPath = fullPath
                            )
                            val examName = if (depth == 2) resolvedName else extractMainExamOrSubjectFromSegments(segments, resolvedName)
                            val iconType = inferIconForFolder(resolvedName, defaultSecType, "")
                            if (defaultSecType == "SUBJECT_WISE") {
                                knownSubjectSlugs.add(cleanSlug(resolvedName))
                            }
                            results.add(
                                FileSystemNode(
                                    id = cleanSlug(resolvedName),
                                    category = if (defaultSecType == "SUBJECT_WISE") "Subject Wise Study" else rootCat,
                                    title = resolvedName,
                                    examName = examName,
                                    level = depth,
                                    parentId = currentParentName,
                                    iconType = iconType,
                                    iconName = iconType,
                                    folderPath = fullPath,
                                    examId = cleanSlug(examName),
                                    subExamId = if (depth >= 3) cleanSlug(resolvedName) else "",
                                    fullPath = fullPath,
                                    parentPath = currentParentPath,
                                    parentName = currentParentName,
                                    sectionType = defaultSecType,
                                    sectionTitle = defaultSecTitle,
                                    rootCategory = if (defaultSecType == "SUBJECT_WISE") "Subject Wise Study" else rootCat,
                                    depth = depth,
                                    pathSegments = segments,
                                    hasChildren = false,
                                    status = "ACTIVE"
                                )
                            )
                        }
                    }
                }
            }
        }

        // Parse Subject Wise FIRST so knownSubjectSlugs is populated before generic/allFolderPaths
        parseNestedList(
            rawList = doc.get("subjectWiseStudyMatrix"),
            defaultSecType = "SUBJECT_WISE",
            defaultSecTitle = "Subject Wise Study Matrix",
            currentParentPath = "Subject Wise Study",
            currentParentName = "Subject Wise Study",
            currentDepth = 2
        )

        parseNestedList(
            rawList = doc.get("governmentCompetitiveExams"),
            defaultSecType = "GOVERNMENT_COMPETITIVE",
            defaultSecTitle = "Government & Competitive Exams",
            currentParentPath = rootCat,
            currentParentName = rootCat,
            currentDepth = 2
        )

        val genericList = doc.get("folders") ?: doc.get("nodes") ?: doc.get("tree") ?: doc.get("directory")
        if (genericList is List<*>) {
            parseNestedList(
                rawList = genericList,
                defaultSecType = "GOVERNMENT_COMPETITIVE",
                defaultSecTitle = "Government & Competitive Exams",
                currentParentPath = rootCat,
                currentParentName = rootCat,
                currentDepth = 2
            )
        } else if (genericList is Map<*, *>) {
            val (regNodes, _) = parseMakerXFolderRegistryDoc(doc)
            results.addAll(regNodes)
        }

        val allPaths = (doc.get("allFolderPaths") as? List<*>)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
            ?: emptyList()

        for (rawPath in allPaths) {
            val normPath = normalizeFolderPath(rawPath)
            val meaningful = FolderStructureSyncService.extractMeaningfulSegments(normPath)
            if (meaningful.isNotEmpty()) {
                val mainExamOrSubj = meaningful.first()
                val mainSlug = cleanSlug(mainExamOrSubj)
                val secType = if (isSubjectWiseHint(normPath) || mainSlug in knownSubjectSlugs) {
                    "SUBJECT_WISE"
                } else {
                    "GOVERNMENT_COMPETITIVE"
                }
                val secTitle = if (secType == "SUBJECT_WISE") "Subject Wise Study Matrix" else "Government & Competitive Exams"
                val defaultRootCat = if (secType == "SUBJECT_WISE") "Subject Wise Study" else "Competitive"

                for (i in meaningful.indices) {
                    val fName = meaningful[i]
                    if (FolderStructureSyncService.isSectionContainerSegment(fName)) continue
                    val computedDepth = i + 2
                    if (computedDepth == 2 && FolderStructureSyncService.isFormatBoxSlug(fName)) continue

                    val subMeaningful = meaningful.subList(0, i + 1)
                    val fPath = "$defaultRootCat / ${subMeaningful.joinToString(" / ")}"
                    val pPath = if (i > 0) "$defaultRootCat / ${meaningful.subList(0, i).joinToString(" / ")}" else defaultRootCat
                    val pName = if (i > 0) meaningful[i - 1] else defaultRootCat
                    val iconType = inferIconForFolder(fName, secType, "")
                    results.add(
                        FileSystemNode(
                            id = cleanSlug(subMeaningful.joinToString("_")),
                            category = defaultRootCat,
                            title = fName,
                            examName = mainExamOrSubj,
                            level = computedDepth,
                            parentId = pName,
                            iconType = iconType,
                            iconName = iconType,
                            folderPath = fPath,
                            examId = cleanSlug(mainExamOrSubj),
                            subExamId = if (computedDepth >= 3) cleanSlug(fName) else "",
                            fullPath = fPath,
                            parentPath = pPath,
                            parentName = pName,
                            sectionType = secType,
                            sectionTitle = secTitle,
                            rootCategory = defaultRootCat,
                            depth = computedDepth,
                            pathSegments = listOf(defaultRootCat) + subMeaningful,
                            hasChildren = i < meaningful.lastIndex,
                            status = "ACTIVE"
                        )
                    )
                }
            }
        }

        return results
    }

    private fun parseFolderStructureDoc(doc: com.google.firebase.firestore.DocumentSnapshot): FileSystemNode? {
        if (isSyntheticDeletedOrGhostDoc(doc) || FolderStructureSyncService.isFolderDocDeleted(doc)) return null
        val status = (doc.getString("status") ?: "ACTIVE").trim().uppercase(java.util.Locale.ROOT)

        val title = (doc.getString("title") ?: doc.getString("name") ?: "").trim()
        val rawFullPath = (doc.getString("folderPath") ?: doc.getString("fullPath") ?: doc.getString("displayPath") ?: "").trim()
        if (title.isBlank() && rawFullPath.isBlank()) return null

        val cleanTitle = title.ifBlank { rawFullPath.split("/").lastOrNull()?.trim() ?: doc.id }
        val folderType = (doc.getString("folderType") ?: doc.getString("sectionType") ?: doc.getString("section") ?: doc.getString("category") ?: "").trim()
        val rawParentId = (doc.getString("parentId") ?: doc.getString("parent_id") ?: "").trim()
        val rawParentName = (doc.getString("parentName") ?: doc.getString("parentFolder") ?: "").trim()
        val rawParentPath = (doc.getString("parentPath") ?: doc.getString("parentDisplayPath") ?: "").trim()

        val sectionType = if (isSubjectWiseHint(folderType, rawFullPath, rawParentId, rawParentName, rawParentPath, doc.id)) {
            "SUBJECT_WISE"
        } else {
            "GOVERNMENT_COMPETITIVE"
        }
        val sectionTitle = if (sectionType == "SUBJECT_WISE") "Subject Wise Study Matrix" else "Government & Competitive Exams"

        val explicitLevel = try {
            doc.getLong("level")?.toInt() ?: doc.getLong("depth")?.toInt()
        } catch (_: Exception) { null }

        val explicitIcon = (doc.getString("iconType") ?: doc.getString("icon") ?: "").trim()
        val iconType = inferIconForFolder(cleanTitle, sectionType, explicitIcon)

        val rootName = if (sectionType == "SUBJECT_WISE") "Subject Wise Study" else "Competitive"
        val hasNonRootParent = hasNonContainerParent(rawParentId, rawParentName, rawParentPath)
        val fullPath = when {
            rawFullPath.isNotBlank() -> {
                val norm = normalizeFolderPath(rawFullPath)
                if (hasNonRootParent && FolderStructureSyncService.extractMeaningfulSegments(norm).size <= 1) {
                    val parentPrefix = rawParentPath.ifBlank { rawParentName.ifBlank { rawParentId } }
                    normalizeFolderPath("$parentPrefix / $cleanTitle")
                } else {
                    norm
                }
            }
            hasNonRootParent -> {
                val parentPrefix = rawParentPath.ifBlank { rawParentName.ifBlank { rawParentId } }
                normalizeFolderPath("$rootName / $parentPrefix / $cleanTitle")
            }
            else -> normalizeFolderPath("$rootName / $cleanTitle")
        }

        val segments = fullPath.split("/").map { it.trim() }.filter { it.isNotEmpty() }
        val parentPath = if (rawParentPath.isNotBlank()) normalizeFolderPath(rawParentPath) else if (segments.size > 1) segments.dropLast(1).joinToString(" / ") else ""
        val parentName = rawParentName.ifBlank { segments.dropLast(1).lastOrNull() ?: "" }.trim()
        val parentId = rawParentId.ifBlank { parentName }

        val level = computeFolderDepth(
            segments = segments,
            explicitDepth = explicitLevel,
            folderName = cleanTitle,
            parentId = parentId,
            parentName = parentName,
            parentPath = parentPath,
            fullPath = fullPath
        )

        val examName = if (level <= 2) cleanTitle else extractMainExamOrSubjectFromSegments(segments, parentName.ifBlank { cleanTitle })
        val fRawPriceVal = extractSafePrice(doc)
        val fRawDiamondPriceVal = extractSafeDiamondPrice(doc)
        val fRawBundlePriceVal = extractSafeBundlePrice(doc, fRawPriceVal)
        val fRawBundleDiamondPriceVal = extractSafeBundleDiamondPrice(doc, fRawDiamondPriceVal)
        val (fMode, fAllowCash, fAllowDiamonds) = extractPaymentModeInfo(
            doc = doc,
            priceVal = if (fRawBundlePriceVal > 0) fRawBundlePriceVal else fRawPriceVal,
            diamondPriceVal = if (fRawBundleDiamondPriceVal > 0) fRawBundleDiamondPriceVal else fRawDiamondPriceVal
        )
        val fPriceVal = if (!fAllowCash) 0 else fRawPriceVal
        val fDiamondPriceVal = if (!fAllowDiamonds) 0 else fRawDiamondPriceVal
        val fBundlePriceVal = if (!fAllowCash) 0 else fRawBundlePriceVal
        val fBundleDiamondPriceVal = if (!fAllowDiamonds) 0 else fRawBundleDiamondPriceVal
        val fDemoIds = extractSafeStringList(doc, "demoTestIds", "freeDemoTestIds")
        val fBundleIds = extractSafeStringList(doc, "bundleTestIds", "lockedTestIds")
        val fHasDemo = extractSafeBoolean(doc, "hasDemoTests", "allowFreeDemo", "hasFreeDemo") == true || fDemoIds.isNotEmpty()
        val fIsBatch = extractSafeBoolean(doc, "isBatchBundle", "isBundle", "batchBundle") == true || fBundleIds.isNotEmpty()
        val fExplicitLocked = extractSafeBoolean(doc, "isLocked", "locked")
        val fExplicitPaid = extractSafeBoolean(doc, "isPaid", "paid", "is_paid")
        val fHasAnyPrice = fPriceVal > 0 || fDiamondPriceVal > 0 || fBundlePriceVal > 0 || fBundleDiamondPriceVal > 0

        return FileSystemNode(
            id = doc.id.ifBlank { cleanSlug(cleanTitle) },
            category = if (sectionType == "SUBJECT_WISE") "Subject Wise Study" else "Competitive",
            title = cleanTitle,
            subtitle = (doc.getString("hindiTitle") ?: doc.getString("subtitle") ?: "").trim(),
            examName = examName,
            level = level,
            parentId = parentId,
            iconType = iconType,
            iconName = iconType,
            folderPath = fullPath,
            firestorePath = "folder_structure/${doc.id}",
            examId = cleanSlug(examName),
            subExamId = if (level >= 3) cleanSlug(cleanTitle) else "",
            fullPath = fullPath,
            parentPath = parentPath,
            parentName = parentName,
            sectionType = sectionType,
            sectionTitle = sectionTitle,
            rootCategory = rootName,
            depth = level,
            pathSegments = segments,
            hasChildren = false,
            status = status,
            isLocked = (fExplicitLocked == true) || fHasAnyPrice || status == "LOCKED",
            isPaid = (fExplicitPaid == true) || fHasAnyPrice,
            price = if (fPriceVal > 0) fPriceVal else fBundlePriceVal,
            diamondPrice = if (fDiamondPriceVal > 0) fDiamondPriceVal else fBundleDiamondPriceVal,
            isBatchBundle = fIsBatch,
            hasDemoTests = fHasDemo,
            allowFreeDemo = fHasDemo,
            demoTestIds = fDemoIds,
            bundleTestIds = fBundleIds,
            bundlePrice = fBundlePriceVal,
            bundleDiamondPrice = fBundleDiamondPriceVal,
            paymentMode = fMode,
            allowCash = fAllowCash,
            allowDiamonds = fAllowDiamonds
        )
    }

    private fun parseCategoryExamDoc(
        doc: com.google.firebase.firestore.DocumentSnapshot,
        categoryDocId: String
    ): List<FileSystemNode> {
        if (FolderStructureSyncService.isFolderDocDeleted(doc)) return emptyList()

        val name = (doc.getString("name") ?: doc.getString("title") ?: doc.id).trim()
        if (name.isBlank()) return emptyList()

        val hindiTitle = (doc.getString("hindiTitle") ?: doc.getString("subtitle") ?: "").trim()
        val isSubject = categoryDocId.contains("subject", ignoreCase = true)
        val sectionType = if (isSubject) "SUBJECT_WISE" else "GOVERNMENT_COMPETITIVE"
        val sectionTitle = if (isSubject) "Subject Wise Study Matrix" else "Government & Competitive Exams"
        val rootCat = if (isSubject) "Subject Wise Study" else "Competitive"
        val fullPath = normalizeFolderPath("$rootCat / $name")

        val sortOrder = try {
            doc.getLong("order")?.toInt() ?: doc.getLong("sortOrder")?.toInt() ?: 0
        } catch (_: Exception) { 0 }

        val rawIconUrlField = (doc.getString("iconUrl") ?: "").trim()
        val explicitIcon = (doc.getString("iconType") ?: doc.getString("iconName") ?: doc.getString("icon") ?: rawIconUrlField).trim()
        val iconType = inferIconForFolder(name, sectionType, explicitIcon)
        val iconUrl = sanitizeHttpIconUrl(rawIconUrlField)

        val subfolderNames = try {
            (doc.get("subfolderNames") as? List<*>)
                ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }

        val status = (doc.getString("status") ?: "ACTIVE").trim().uppercase(java.util.Locale.ROOT)
        val rawPriceVal = extractSafePrice(doc)
        val rawDiamondPriceVal = extractSafeDiamondPrice(doc)
        val rawBundlePriceVal = extractSafeBundlePrice(doc, rawPriceVal)
        val rawBundleDiamondPriceVal = extractSafeBundleDiamondPrice(doc, rawDiamondPriceVal)
        val (catMode, catAllowCash, catAllowDiamonds) = extractPaymentModeInfo(
            doc = doc,
            priceVal = if (rawBundlePriceVal > 0) rawBundlePriceVal else rawPriceVal,
            diamondPriceVal = if (rawBundleDiamondPriceVal > 0) rawBundleDiamondPriceVal else rawDiamondPriceVal
        )
        val priceVal = if (!catAllowCash) 0 else rawPriceVal
        val diamondPriceVal = if (!catAllowDiamonds) 0 else rawDiamondPriceVal
        val bundlePriceVal = if (!catAllowCash) 0 else rawBundlePriceVal
        val bundleDiamondPriceVal = if (!catAllowDiamonds) 0 else rawBundleDiamondPriceVal
        val demoTestIds = extractSafeStringList(doc, "demoTestIds", "freeDemoTestIds")
        val bundleTestIds = extractSafeStringList(doc, "bundleTestIds", "lockedTestIds")
        val hasDemoTests = extractSafeBoolean(doc, "hasDemoTests", "allowFreeDemo", "hasFreeDemo") == true || demoTestIds.isNotEmpty()
        val isBatchBundle = extractSafeBoolean(doc, "isBatchBundle", "isBundle", "batchBundle") == true || bundleTestIds.isNotEmpty()
        val explicitLocked = extractSafeBoolean(doc, "isLocked", "locked")
        val explicitPaid = extractSafeBoolean(doc, "isPaid", "paid", "is_paid")
        val hasAnyPrice = priceVal > 0 || diamondPriceVal > 0 || bundlePriceVal > 0 || bundleDiamondPriceVal > 0

        val mainNode = FileSystemNode(
            id = doc.id.ifBlank { cleanSlug(name) },
            category = rootCat,
            title = name,
            subtitle = hindiTitle,
            examName = name,
            level = 2,
            parentId = rootCat,
            subExamsList = subfolderNames,
            subfolderNames = subfolderNames,
            selectedContentTypes = emptyList(),
            iconType = iconType,
            iconName = iconType,
            iconUrl = iconUrl,
            folderPath = fullPath,
            firestorePath = "categories/$categoryDocId/exams/${doc.id}",
            examId = doc.id,
            subExamId = "",
            fullPath = fullPath,
            parentPath = rootCat,
            parentName = rootCat,
            sectionType = sectionType,
            sectionTitle = sectionTitle,
            rootCategory = rootCat,
            depth = 2,
            pathSegments = listOf(rootCat, name),
            hasChildren = subfolderNames.isNotEmpty(),
            status = status,
            sortOrder = sortOrder,
            isLocked = (explicitLocked == true) || hasAnyPrice || status == "LOCKED",
            isPaid = (explicitPaid == true) || hasAnyPrice,
            price = if (priceVal > 0) priceVal else bundlePriceVal,
            diamondPrice = if (diamondPriceVal > 0) diamondPriceVal else bundleDiamondPriceVal,
            isBatchBundle = isBatchBundle,
            hasDemoTests = hasDemoTests,
            allowFreeDemo = hasDemoTests,
            demoTestIds = demoTestIds,
            bundleTestIds = bundleTestIds,
            bundlePrice = bundlePriceVal,
            bundleDiamondPrice = bundleDiamondPriceVal,
            paymentMode = catMode,
            allowCash = catAllowCash,
            allowDiamonds = catAllowDiamonds
        )

        return listOf(mainNode)
    }

    /**
     * Source D: Reconstructs folder nodes and approved test summaries from live approved test documents
     * in `tests` and `admin_submissions`. Ensures that any folder path referenced by an approved test
     * (e.g., `Competitive / POLICE / Constable / PYQ`) has all ancestor and leaf folders present in the UI tree.
     */
    private fun parseApprovedTestDocsForFoldersAndCounts(
        docs: List<com.google.firebase.firestore.DocumentSnapshot>
    ): Pair<List<FileSystemNode>, List<ApprovedTestSummary>> {
        val reconstructedNodes = mutableListOf<FileSystemNode>()
        val summaries = mutableListOf<ApprovedTestSummary>()
        val seenPaths = HashSet<String>()
        val deletedRegSet = _deletedItemsRegistrySet.value
        val pricingControlMap = _testPricingControlMap.value

        for (doc in docs) {
            val docIdClean = doc.id.trim()
            val tPrimaryId = (doc.getString("id") ?: doc.getString("testId") ?: docIdClean).trim().ifBlank { docIdClean }
            if (docIdClean.lowercase(java.util.Locale.ROOT) in deletedRegSet ||
                tPrimaryId.lowercase(java.util.Locale.ROOT) in deletedRegSet) continue

            if (!FolderStructureSyncService.isDocApproved(doc)) continue

            val extracted = FolderStructureSyncService.extractDisplayFolderSegmentsFromTestDoc(doc)
            val (secType, meaningfulSegs) = extracted
            if (meaningfulSegs.isEmpty()) continue

            val rootCat = if (secType == "SUBJECT_WISE") "Subject Wise Study" else "Competitive"
            val secTitle = if (secType == "SUBJECT_WISE") "Subject Wise Study Matrix" else "Government & Competitive Exams"
            val mainExamOrSubj = meaningfulSegs.first()

            val allDelCanons = explicitDeletedFolderCanonPaths + deletedFolderCanonPathsBySource.values.flatten()
            val fullTestPath = "$rootCat / ${meaningfulSegs.joinToString(" / ")}"
            val fullTestCanon = FolderStructureSyncService.canonicalizeFolderPath(fullTestPath)
            val mainExamCanon = FolderStructureSyncService.canonicalizeFolderPath("$rootCat / $mainExamOrSubj")
            if (isCanonPathOrAncestorDeleted(fullTestCanon, "", allDelCanons, explicitDeletedFolderIds) ||
                isCanonPathOrAncestorDeleted(mainExamCanon, "", allDelCanons, explicitDeletedFolderIds)) {
                continue
            }

            val meaningfulSlugs = meaningfulSegs.mapIndexed { idx, seg ->
                if (idx == meaningfulSegs.lastIndex) {
                    FolderStructureSyncService.normalizeFormatSlug(seg)
                } else {
                    FolderStructureSyncService.slugify(seg)
                }
            }.filter { it.isNotEmpty() }

            val rawFolderId = (
                doc.getString("bundleFolderId")
                    ?: doc.getString("folderId")
                    ?: doc.getString("folder_id")
                    ?: doc.getString("subExamId")
                    ?: doc.getString("categoryId")
                    ?: ""
                ).trim()

            val tDemoIds = extractSafeStringList(doc, "demoTestIds", "freeDemoTestIds")
            val tBundleIds = extractSafeStringList(doc, "bundleTestIds", "lockedTestIds")
            val isIdInDemo = tPrimaryId.lowercase(java.util.Locale.ROOT) in tDemoIds.map { it.lowercase(java.util.Locale.ROOT) }

            // Dedicated Real-Time Pricing Lookup from test_pricing_control
            val testSpecificPricingDoc = pricingControlMap[tPrimaryId]
                ?: pricingControlMap[tPrimaryId.lowercase(java.util.Locale.ROOT)]
                ?: pricingControlMap[docIdClean]
                ?: pricingControlMap[docIdClean.lowercase(java.util.Locale.ROOT)]

            val folderPricingDoc = (if (rawFolderId.isNotBlank()) pricingControlMap[rawFolderId] else null)
                ?: (if (rawFolderId.isNotBlank()) pricingControlMap[rawFolderId.lowercase(java.util.Locale.ROOT)] else null)
                ?: (if (rawFolderId.isNotBlank()) pricingControlMap["folder_${rawFolderId.lowercase(java.util.Locale.ROOT)}"] else null)

            val docExplicitFreeFlag = extractSafeBoolean(doc, "isFree", "free", "isDemo", "isFreeDemo", "freeDemo", "demo") == true ||
                extractSafeBoolean(doc, "isLocked", "locked", "isPaid", "paid") == false ||
                doc.getString("paymentMode")?.trim()?.equals("FREE", ignoreCase = true) == true ||
                doc.getString("accessType")?.trim()?.equals("FREE", ignoreCase = true) == true ||
                doc.getString("pricingType")?.trim()?.equals("FREE", ignoreCase = true) == true ||
                isIdInDemo

            val testPricingExplicitFreeFlag = testSpecificPricingDoc?.let { pDoc ->
                extractSafeBoolean(pDoc, "isFree", "free", "isDemo", "isFreeDemo", "freeDemo", "demo") == true ||
                    extractSafeBoolean(pDoc, "isLocked", "locked", "isPaid", "paid") == false ||
                    pDoc.getString("paymentMode")?.trim()?.equals("FREE", ignoreCase = true) == true
            } ?: false

            val pricingDoc = testSpecificPricingDoc ?: if (docExplicitFreeFlag) null else folderPricingDoc

            val pRawPrice = (pricingDoc?.let { extractSafePrice(it) }?.takeIf { it > 0 } ?: extractSafePrice(doc)).toDouble()
            val pRawDiamonds = pricingDoc?.let { extractSafeDiamondPrice(it) }?.takeIf { it > 0 } ?: extractSafeDiamondPrice(doc)
            val explicitIsLocked = testSpecificPricingDoc?.let { extractSafeBoolean(it, "isLocked", "locked", "isPaid", "paid") }
                ?: (if (docExplicitFreeFlag) false else extractSafeBoolean(doc, "isLocked", "locked", "isPaid", "paid"))
                ?: pricingDoc?.let { extractSafeBoolean(it, "isLocked", "locked", "isPaid", "paid") }
            val pIsLocked = if (docExplicitFreeFlag && testSpecificPricingDoc == null) {
                false
            } else if (testPricingExplicitFreeFlag) {
                false
            } else {
                explicitIsLocked ?: (pRawPrice > 0.0 || pRawDiamonds > 0)
            }
            val pPaymentMode = (pricingDoc?.getString("paymentMode") ?: doc.getString("paymentMode") ?: if (pIsLocked) "BOTH" else "FREE").trim().uppercase(java.util.Locale.ROOT).ifBlank { if (pIsLocked) "BOTH" else "FREE" }
            val finalPrice = if (!pIsLocked || pPaymentMode == "DIAMOND_ONLY" || pPaymentMode == "FREE") 0.0 else pRawPrice
            val finalDiamonds = if (!pIsLocked || pPaymentMode == "CASH_ONLY" || pPaymentMode == "FREE") 0 else pRawDiamonds
            val isPaidForStudent = pIsLocked && pPaymentMode != "FREE" && (finalPrice > 0.0 || finalDiamonds > 0)
            val explicitIsDemo = testSpecificPricingDoc?.let { extractSafeBoolean(it, "isDemo", "isFreeDemo", "freeDemo", "demo", "isFree", "free") }
                ?: extractSafeBoolean(doc, "isDemo", "isFreeDemo", "freeDemo", "demo", "isFree", "free")
                ?: pricingDoc?.let { extractSafeBoolean(it, "isDemo", "isFreeDemo", "freeDemo", "demo", "isFree", "free") }
            val isFreeDemo = !isPaidForStudent || explicitIsDemo == true || docExplicitFreeFlag || testPricingExplicitFreeFlag || isIdInDemo

            val allowCash = pPaymentMode != "DIAMOND_ONLY" && finalPrice > 0.0
            val allowDiamonds = pPaymentMode != "CASH_ONLY" && finalDiamonds > 0

            summaries.add(
                ApprovedTestSummary(
                    id = tPrimaryId,
                    folderId = rawFolderId,
                    sectionType = secType,
                    meaningfulSlugs = meaningfulSlugs,
                    isDemoOrFree = isFreeDemo,
                    isLocked = isPaidForStudent,
                    bundlePrice = finalPrice.toInt(),
                    bundleDiamondPrice = finalDiamonds,
                    bundleTestIds = tBundleIds,
                    demoTestIds = tDemoIds,
                    paymentMode = if (isFreeDemo) "FREE" else pPaymentMode,
                    allowCash = allowCash,
                    allowDiamonds = allowDiamonds
                )
            )

            for (i in meaningfulSegs.indices) {
                val fName = meaningfulSegs[i].trim()
                if (fName.isBlank() || FolderStructureSyncService.isSectionContainerSegment(fName)) continue
                val computedDepth = i + 2
                if (computedDepth == 2 && FolderStructureSyncService.isFormatBoxSlug(fName)) continue

                val subMeaningful = meaningfulSegs.subList(0, i + 1)
                val fPath = "$rootCat / ${subMeaningful.joinToString(" / ")}"
                val fCanon = FolderStructureSyncService.canonicalizeFolderPath(fPath)
                val canonKey = "$secType::$fCanon"
                if (!seenPaths.add(canonKey)) continue
                val allDelCanons = explicitDeletedFolderCanonPaths + deletedFolderCanonPathsBySource.values.flatten()
                if (isCanonPathOrAncestorDeleted(fCanon, "", allDelCanons, explicitDeletedFolderIds)) continue

                val pPath = if (i > 0) "$rootCat / ${meaningfulSegs.subList(0, i).joinToString(" / ")}" else rootCat
                val pName = if (i > 0) meaningfulSegs[i - 1] else rootCat
                val iconType = inferIconForFolder(fName, secType, "")
                val fsPath = FolderStructureSyncService.buildCandidateFirestorePaths(fPath, secType).firstOrNull().orEmpty()

                reconstructedNodes.add(
                    FileSystemNode(
                        id = if (i == meaningfulSegs.lastIndex && rawFolderId.isNotBlank() && !FolderStructureSyncService.isSectionContainerSegment(rawFolderId)) {
                            rawFolderId
                        } else {
                            cleanSlug(subMeaningful.joinToString("_"))
                        },
                        category = rootCat,
                        title = fName,
                        examName = mainExamOrSubj,
                        level = computedDepth,
                        parentId = pName,
                        iconType = iconType,
                        iconName = iconType,
                        folderPath = fPath,
                        firestorePath = fsPath,
                        examId = cleanSlug(mainExamOrSubj),
                        subExamId = if (computedDepth >= 3) cleanSlug(fName) else "",
                        fullPath = fPath,
                        parentPath = pPath,
                        parentName = pName,
                        sectionType = secType,
                        sectionTitle = secTitle,
                        rootCategory = rootCat,
                        depth = computedDepth,
                        pathSegments = listOf(rootCat) + subMeaningful,
                        hasChildren = i < meaningfulSegs.lastIndex,
                        status = "ACTIVE"
                    )
                )
            }
        }

        return reconstructedNodes to summaries
    }

    private fun isCanonPathOrAncestorDeleted(
        canonPath: String,
        nodeId: String,
        allDeletedCanonPaths: Set<String>,
        allDeletedIds: Set<String>
    ): Boolean {
        val cleanNodeId = nodeId.trim().lowercase(java.util.Locale.ROOT)
        if (cleanNodeId.isNotBlank() && !FolderStructureSyncService.isGenericLeafOrFormatSlug(cleanNodeId) && cleanNodeId in allDeletedIds) {
            return true
        }
        val segs = canonPath.split("/").map { cleanSlug(it) }.filter { it.isNotBlank() }
        for (s in segs) {
            if (!FolderStructureSyncService.isGenericLeafOrFormatSlug(s) && s in allDeletedIds) {
                return true
            }
        }
        if (canonPath.isBlank()) return false
        for (delCanon in allDeletedCanonPaths) {
            if (delCanon.isBlank()) continue
            if (canonPath == delCanon || canonPath.startsWith("$delCanon/")) {
                return true
            }
        }
        return false
    }

    private fun buildCompleteAppDirectoryNodes(
        rawNodes: List<FileSystemNode>,
        approvedTests: List<ApprovedTestSummary>,
        testReconstructedNodes: List<FileSystemNode> = emptyList()
    ): List<FileSystemNode> {
        val allInputNodes = rawNodes + testReconstructedNodes
        if (allInputNodes.isEmpty()) return emptyList()

        val testReconstructedCanonPaths = testReconstructedNodes.mapNotNull { tn ->
            FolderStructureSyncService.canonicalizeFolderPath(tn.fullPath).takeIf { it.isNotBlank() }
        }.toSet()

        val activeCanonPaths = rawNodes.mapNotNull { n ->
            FolderStructureSyncService.canonicalizeFolderPath(n.fullPath).takeIf { it.isNotBlank() && it != "root" }
        }.toSet()
        val activeIds = rawNodes.mapNotNull { n ->
            n.id.trim().lowercase(java.util.Locale.ROOT).takeIf { it.isNotBlank() }
        }.toSet()

        val allDeletedCanonPaths = HashSet<String>().apply {
            addAll(explicitDeletedFolderCanonPaths)
            deletedFolderCanonPathsBySource.values.forEach { addAll(it) }
            addAll(_deletedItemsRegistryCanons)
            addAll(_recycleBinDeletedCanons)
            _deletedItemsRegistrySet.value.forEach {
                val canon = FolderStructureSyncService.canonicalizeFolderPath(it)
                if (canon.isNotBlank()) add(canon)
            }
        }
        val allDeletedIds = HashSet<String>(explicitDeletedFolderIds).apply {
            addAll(_deletedItemsRegistrySet.value.map { it.lowercase(java.util.Locale.ROOT) })
            addAll(_recycleBinDeletedIds.map { it.lowercase(java.util.Locale.ROOT) })
        }

        // 0. Discover known SUBJECT_WISE root folders vs explicit GOVERNMENT_COMPETITIVE root folders
        //    so Competitive folders (like "SSC", "Police") NEVER get moved into Subject Wise, and Subject-Wise
        //    folders (like "GENERAL SCIENCE") never duplicate into Competitive.
        val knownSubjectWiseRootSlugs = HashSet<String>()
        val knownExplicitCompetitiveRootSlugs = HashSet<String>(FolderStructureSyncService.KNOWN_COMPETITIVE_EXAM_SLUGS)

        // Also map known non-format Sub-Exams (e.g. "master_cadre") to their parent Root Exam (e.g. "TEACHING")
        val subExamToParentRootName = HashMap<String, String>()

        for (n in allInputNodes) {
            if (FolderStructureSyncService.isSectionContainerSegment(n.title)) continue
            val meaningfulSegs = FolderStructureSyncService.extractMeaningfulSegments(n.fullPath)
            val rootSeg = meaningfulSegs.firstOrNull() ?: n.title
            val rootSlug = cleanSlug(rootSeg)
            val idSlug = cleanSlug(n.id)

            if (meaningfulSegs.size >= 2) {
                val parentExamName = meaningfulSegs[0]
                val subExamName = meaningfulSegs[1]
                val subSlug = cleanSlug(subExamName)
                if (subSlug.isNotBlank() &&
                    !FolderStructureSyncService.isSectionContainerSegment(subExamName) &&
                    !FolderStructureSyncService.isFormatBoxSlug(subExamName) &&
                    !FolderStructureSyncService.isSectionContainerSegment(parentExamName) &&
                    !FolderStructureSyncService.isFormatBoxSlug(parentExamName) &&
                    cleanSlug(parentExamName) != subSlug
                ) {
                    subExamToParentRootName.putIfAbsent(subSlug, parentExamName)
                }
            }

            if (FolderStructureSyncService.isKnownCompetitiveExamSlug(rootSlug) ||
                FolderStructureSyncService.isKnownCompetitiveExamSlug(n.title) ||
                n.firestorePath.contains("categories/govt_exams", ignoreCase = true) ||
                (n.depth <= 2 && n.sectionType.equals("GOVERNMENT_COMPETITIVE", ignoreCase = true) &&
                    !n.firestorePath.contains("subject", ignoreCase = true) &&
                    !n.category.contains("Subject", ignoreCase = true))
            ) {
                if (rootSlug.isNotBlank() && !FolderStructureSyncService.isFormatBoxSlug(rootSeg)) {
                    knownExplicitCompetitiveRootSlugs.add(rootSlug)
                }
                if (n.depth <= 2 && idSlug.isNotBlank() && !FolderStructureSyncService.isFormatBoxSlug(n.title)) {
                    knownExplicitCompetitiveRootSlugs.add(idSlug)
                }
            } else if (n.sectionType.equals("SUBJECT_WISE", ignoreCase = true) ||
                n.firestorePath.contains("subject_study", ignoreCase = true) ||
                n.firestorePath.contains("subject_wise", ignoreCase = true) ||
                n.category.contains("Subject", ignoreCase = true)
            ) {
                if (rootSlug.isNotBlank() && !FolderStructureSyncService.isFormatBoxSlug(rootSeg)) {
                    knownSubjectWiseRootSlugs.add(rootSlug)
                }
                if (n.depth <= 2 && idSlug.isNotBlank() && !FolderStructureSyncService.isFormatBoxSlug(n.title)) {
                    knownSubjectWiseRootSlugs.add(idSlug)
                }
            }
        }
        // Competitive root slugs always take precedence over accidental Subject-Wise hints for known competitive exams
        knownSubjectWiseRootSlugs.removeAll(FolderStructureSyncService.KNOWN_COMPETITIVE_EXAM_SLUGS)

        // Index potential parent nodes by id and by title slug (ONLY non-format folders; never index "mock_test" / "pyq" by bare slug)
        val parentLookupById = HashMap<String, FileSystemNode>()
        val parentLookupBySlug = HashMap<String, FileSystemNode>()
        for (n in allInputNodes) {
            if (FolderStructureSyncService.isSectionContainerSegment(n.title)) continue
            if (FolderStructureSyncService.isFormatBoxSlug(n.title)) continue
            val idKey = n.id.trim().lowercase(java.util.Locale.ROOT)
            val slugKey = cleanSlug(n.title)
            val nMeaningfulSize = FolderStructureSyncService.extractMeaningfulSegments(n.fullPath).size
            if (idKey.isNotBlank() && !FolderStructureSyncService.isFormatBoxSlug(idKey)) {
                val existingById = parentLookupById[idKey]
                val existingMeaningfulSize = existingById?.let { FolderStructureSyncService.extractMeaningfulSegments(it.fullPath).size } ?: 0
                if (existingById == null || nMeaningfulSize > existingMeaningfulSize) {
                    parentLookupById[idKey] = n
                }
            }
            if (slugKey.isNotBlank() && n.depth <= 3) {
                val existingBySlug = parentLookupBySlug[slugKey]
                val existingMeaningfulSize = existingBySlug?.let { FolderStructureSyncService.extractMeaningfulSegments(it.fullPath).size } ?: 0
                if (existingBySlug == null || nMeaningfulSize > existingMeaningfulSize) {
                    parentLookupBySlug[slugKey] = n
                }
            }
        }

        // Normalize each node's parent linkage, fullPath, depth, and sectionType before deduplication
        val normalizedRawNodes = allInputNodes.mapNotNull { rawNode ->
            if (FolderStructureSyncService.isSectionContainerSegment(rawNode.title)) return@mapNotNull null

            var node = rawNode
            val pIdClean = node.parentId.trim()
            val pNameClean = node.parentName.trim()
            val hasParentRef = hasNonContainerParent(pIdClean, pNameClean, node.parentPath)

            // Resolve parent node if this node references a parent by ID or Name, strictly within the same root exam if known
            val rawExplicitExamSlug = cleanSlug(
                node.examName.takeIf { !FolderStructureSyncService.isSectionContainerSegment(it) && !FolderStructureSyncService.isFormatBoxSlug(it) && !it.equals(node.title, ignoreCase = true) }
                    ?: node.examId.takeIf { !FolderStructureSyncService.isSectionContainerSegment(it) && !FolderStructureSyncService.isFormatBoxSlug(it) && !it.equals(cleanSlug(node.title), ignoreCase = true) }
                    ?: FolderStructureSyncService.extractMeaningfulSegments(node.fullPath).firstOrNull()?.takeIf { !FolderStructureSyncService.isFormatBoxSlug(it) && !it.equals(node.title, ignoreCase = true) }
                    ?: ""
            )

            val matchedParent: FileSystemNode? = if (hasParentRef && !FolderStructureSyncService.isFormatBoxSlug(pNameClean) && !FolderStructureSyncService.isFormatBoxSlug(pIdClean)) {
                val byId = pIdClean.lowercase(java.util.Locale.ROOT).let { parentLookupById[it] ?: parentLookupBySlug[cleanSlug(it)] }
                val byName = pNameClean.let { parentLookupBySlug[cleanSlug(it)] ?: parentLookupById[it.lowercase(java.util.Locale.ROOT)] }
                val byPathSeg = FolderStructureSyncService.extractMeaningfulSegments(node.parentPath).lastOrNull()?.let {
                    parentLookupBySlug[cleanSlug(it)]
                }
                (byId ?: byName ?: byPathSeg)?.takeIf { candParent ->
                    val candRootSlug = cleanSlug(
                        FolderStructureSyncService.extractMeaningfulSegments(candParent.fullPath).firstOrNull()
                            ?: candParent.examName.ifBlank { candParent.title }
                    )
                    candParent.id != node.id &&
                        !candParent.title.equals(node.title, ignoreCase = true) &&
                        FolderStructureSyncService.normalizeLeafFolderSlug(cleanSlug(candParent.title)) != FolderStructureSyncService.normalizeLeafFolderSlug(cleanSlug(node.title)) &&
                        (rawExplicitExamSlug.isBlank() || candRootSlug.isBlank() || rawExplicitExamSlug == candRootSlug)
                }
            } else {
                val meaningful = FolderStructureSyncService.extractMeaningfulSegments(node.fullPath)
                if (meaningful.size >= 2 && !FolderStructureSyncService.isFormatBoxSlug(meaningful[meaningful.size - 2])) {
                    val parentSeg = meaningful[meaningful.size - 2]
                    parentLookupBySlug[cleanSlug(parentSeg)]?.takeIf { candParent ->
                        val candRootSlug = cleanSlug(
                            FolderStructureSyncService.extractMeaningfulSegments(candParent.fullPath).firstOrNull()
                                ?: candParent.examName.ifBlank { candParent.title }
                        )
                        !candParent.title.equals(node.title, ignoreCase = true) &&
                            FolderStructureSyncService.normalizeLeafFolderSlug(cleanSlug(candParent.title)) != FolderStructureSyncService.normalizeLeafFolderSlug(cleanSlug(node.title)) &&
                            (rawExplicitExamSlug.isBlank() || candRootSlug.isBlank() || rawExplicitExamSlug == candRootSlug)
                    }
                } else null
            }

            if (matchedParent != null) {
                val parentMeaningful = FolderStructureSyncService.extractMeaningfulSegments(matchedParent.fullPath)
                val parentFull = if (parentMeaningful.isNotEmpty()) {
                    matchedParent.fullPath
                } else {
                    val rootPrefix = if (matchedParent.sectionType == "SUBJECT_WISE") "Subject Wise Study" else "Competitive"
                    normalizeFolderPath("$rootPrefix / ${matchedParent.title}")
                }
                val nodeMeaningful = FolderStructureSyncService.extractMeaningfulSegments(node.fullPath)
                val nodeNormSlug = FolderStructureSyncService.normalizeLeafFolderSlug(cleanSlug(node.title))
                val parentContainsNode = parentMeaningful.any {
                    FolderStructureSyncService.normalizeLeafFolderSlug(cleanSlug(it)) == nodeNormSlug
                }
                val updatedFullPath = when {
                    parentContainsNode -> parentFull
                    nodeMeaningful.size <= 1 -> normalizeFolderPath("$parentFull / ${node.title}")
                    parentMeaningful.size >= 2 && cleanSlug(nodeMeaningful.first()) == cleanSlug(parentMeaningful.last()) -> {
                        val tail = nodeMeaningful.drop(1).joinToString(" / ")
                        if (tail.isNotBlank()) normalizeFolderPath("$parentFull / $tail") else parentFull
                    }
                    else -> node.fullPath
                }
                val updatedSegs = updatedFullPath.split("/").map { it.trim() }.filter { it.isNotEmpty() }
                val updatedDepth = computeFolderDepth(
                    segments = updatedSegs,
                    explicitDepth = maxOf(node.depth, matchedParent.depth + 1, 3),
                    folderName = node.title,
                    parentId = matchedParent.id,
                    parentName = matchedParent.title,
                    parentPath = parentFull,
                    fullPath = updatedFullPath
                )
                val matchedParentSlug = cleanSlug(matchedParent.title)
                val resolvedSecType = when {
                    FolderStructureSyncService.isKnownCompetitiveExamSlug(matchedParentSlug) -> "GOVERNMENT_COMPETITIVE"
                    matchedParent.sectionType == "SUBJECT_WISE" -> "SUBJECT_WISE"
                    matchedParentSlug in knownSubjectWiseRootSlugs && matchedParentSlug !in knownExplicitCompetitiveRootSlugs -> "SUBJECT_WISE"
                    else -> "GOVERNMENT_COMPETITIVE"
                }
                node = node.copy(
                    parentId = matchedParent.id.ifBlank { matchedParent.title },
                    parentName = matchedParent.title,
                    parentPath = parentFull,
                    fullPath = updatedFullPath,
                    folderPath = updatedFullPath,
                    pathSegments = updatedSegs,
                    depth = updatedDepth,
                    level = updatedDepth,
                    examName = matchedParent.examName.ifBlank { matchedParent.title },
                    examId = matchedParent.examId.ifBlank { cleanSlug(matchedParent.title) },
                    subExamId = node.id.ifBlank { cleanSlug(node.title) },
                    sectionType = resolvedSecType,
                    sectionTitle = if (resolvedSecType == "SUBJECT_WISE") "Subject Wise Study Matrix" else "Government & Competitive Exams",
                    category = if (resolvedSecType == "SUBJECT_WISE") "Subject Wise Study" else node.category
                )
            }

            // Re-verify sectionType against knownExplicitCompetitiveRootSlugs and knownSubjectWiseRootSlugs
            val rawMeaningfulSegs = FolderStructureSyncService.extractMeaningfulSegments(node.fullPath).toMutableList()

            // If this node's parent is a format box (e.g. "Short Practice Set") and rawMeaningfulSegs only has ["GK_GS"], prepend the format parent
            val formatParentRef = pNameClean.takeIf { FolderStructureSyncService.isFormatBoxSlug(it) }
                ?: pIdClean.takeIf { FolderStructureSyncService.isFormatBoxSlug(it) }
            if (!formatParentRef.isNullOrBlank() &&
                rawMeaningfulSegs.size == 1 &&
                !FolderStructureSyncService.isFormatBoxSlug(rawMeaningfulSegs.first())
            ) {
                rawMeaningfulSegs.add(0, formatParentRef)
            }

            // If rawMeaningfulSegs starts with a format box slug (e.g. ["Short Practice Set", "GK_GS"]), prepend explicit examName / examId if available
            val explicitExamLabel = listOf(node.examName, rawNode.examName, node.examId, rawNode.examId)
                .map { it.trim() }
                .firstOrNull {
                    it.isNotBlank() &&
                        !FolderStructureSyncService.isSectionContainerSegment(it) &&
                        !FolderStructureSyncService.isFormatBoxSlug(it) &&
                        !it.equals(node.title, ignoreCase = true) &&
                        cleanSlug(it) != cleanSlug(node.title)
                }
            if (rawMeaningfulSegs.isNotEmpty() &&
                FolderStructureSyncService.isFormatBoxSlug(rawMeaningfulSegs.first()) &&
                !explicitExamLabel.isNullOrBlank()
            ) {
                rawMeaningfulSegs.add(0, explicitExamLabel)
            }

            // If this node starts with a known Sub-Exam (e.g. "Master Cadre") that belongs to a Root Exam (e.g. "TEACHING"),
            // prepend the Root Exam so orphan ["Master Cadre"] or ["Master Cadre", "Mock Test"] nodes merge cleanly into ["TEACHING", "Master Cadre", ...]
            val firstSegSlug = rawMeaningfulSegs.firstOrNull()?.let { cleanSlug(it) }.orEmpty()
            val mappedRootExam = if (firstSegSlug.isNotBlank()) subExamToParentRootName[firstSegSlug] else null
            if (!mappedRootExam.isNullOrBlank() && rawMeaningfulSegs.none { cleanSlug(it) == cleanSlug(mappedRootExam) }) {
                rawMeaningfulSegs.add(0, mappedRootExam)
            }
            val meaningfulSegs = rawMeaningfulSegs.toList()

            val rootSlug = meaningfulSegs.firstOrNull()?.let { cleanSlug(it) }.orEmpty()
            val titleSlug = cleanSlug(node.title)
            val parentSlug = cleanSlug(node.parentName.ifBlank { node.parentId })

            val isCompetitiveRoot = FolderStructureSyncService.isKnownCompetitiveExamSlug(rootSlug) ||
                FolderStructureSyncService.isKnownCompetitiveExamSlug(titleSlug) ||
                (rootSlug in knownExplicitCompetitiveRootSlugs && rootSlug !in knownSubjectWiseRootSlugs)

            val shouldBeSubjectWise = !isCompetitiveRoot && (
                node.sectionType.equals("SUBJECT_WISE", ignoreCase = true) ||
                    rootSlug in knownSubjectWiseRootSlugs ||
                    (meaningfulSegs.size <= 1 && titleSlug in knownSubjectWiseRootSlugs) ||
                    parentSlug in knownSubjectWiseRootSlugs
                )

            val resolvedSecType = if (shouldBeSubjectWise) "SUBJECT_WISE" else "GOVERNMENT_COMPETITIVE"
            val stdRootCat = if (resolvedSecType == "SUBJECT_WISE") "Subject Wise Study" else "Competitive"
            val stdSecTitle = if (resolvedSecType == "SUBJECT_WISE") "Subject Wise Study Matrix" else "Government & Competitive Exams"

            // Standardize fullPath, parentPath, parentName, pathSegments, and depth from meaningful segments
            val finalMeaningful = meaningfulSegs.ifEmpty {
                listOf(node.title).filter { it.isNotBlank() && !FolderStructureSyncService.isSectionContainerSegment(it) }
            }
            if (finalMeaningful.isEmpty()) return@mapNotNull null
            // Never allow any folder node whose root segment is a Format Box (e.g. ["Short Practice Set"] or ["Short Practice Set", "GK_GS"] without a root exam)
            if (FolderStructureSyncService.isFormatBoxSlug(finalMeaningful.first())) return@mapNotNull null

            // Canonicalize format box display titles at any position >= 1 so "short_practice_set" / "Short Practice Set" always share a clean title
            val cleanFinalMeaningful = finalMeaningful.mapIndexed { idx, seg ->
                if (idx == 0) {
                    seg
                } else {
                    when (FolderStructureSyncService.normalizeLeafFolderSlug(cleanSlug(seg))) {
                        "mock_tests" -> "Mock Test"
                        "practice_tests" -> "Short Practice Set"
                        "pyq" -> "PYQ"
                        "study_notes" -> "Study Notes"
                        else -> seg
                    }
                }
            }
            val stdTitle = cleanFinalMeaningful.last()

            val stdFullPath = "$stdRootCat / ${cleanFinalMeaningful.joinToString(" / ")}"
            val stdParentPath = if (cleanFinalMeaningful.size > 1) {
                "$stdRootCat / ${cleanFinalMeaningful.dropLast(1).joinToString(" / ")}"
            } else {
                stdRootCat
            }
            val stdParentName = if (cleanFinalMeaningful.size > 1) {
                cleanFinalMeaningful[cleanFinalMeaningful.size - 2]
            } else {
                stdRootCat
            }
            val stdSegments = listOf(stdRootCat) + cleanFinalMeaningful
            val stdDepth = if (cleanFinalMeaningful.size >= 2) {
                cleanFinalMeaningful.size + 1
            } else {
                computeFolderDepth(
                    segments = stdSegments,
                    explicitDepth = node.depth,
                    folderName = stdTitle,
                    parentId = node.parentId,
                    parentName = stdParentName,
                    parentPath = stdParentPath,
                    fullPath = stdFullPath
                )
            }

            val stdParentId = if (cleanFinalMeaningful.size <= 1) {
                if (resolvedSecType == "SUBJECT_WISE") "subject_study" else "govt_exams"
            } else {
                cleanSlug(cleanFinalMeaningful.dropLast(1).joinToString("_"))
            }

            // Always ensure any nested folder (depth >= 3) has an exam-scoped ID (e.g. "ssc_short_practice_set_gk_gs")
            // so folders with identical names like "Short Practice Set" or "GK_GS" NEVER collide across exams!
            val rootExamPrefix = cleanSlug(cleanFinalMeaningful.first())
            val scopedNodeId = if (cleanFinalMeaningful.size >= 2 &&
                (node.id.isBlank() || FolderStructureSyncService.isFormatBoxSlug(node.id) || !cleanSlug(node.id).startsWith("${rootExamPrefix}_"))
            ) {
                cleanSlug(cleanFinalMeaningful.joinToString("_"))
            } else {
                node.id
            }

            node.copy(
                id = scopedNodeId,
                title = stdTitle,
                parentId = stdParentId,
                sectionType = resolvedSecType,
                sectionTitle = stdSecTitle,
                category = stdRootCat,
                rootCategory = stdRootCat,
                fullPath = stdFullPath,
                folderPath = stdFullPath,
                parentPath = stdParentPath,
                parentName = stdParentName,
                pathSegments = stdSegments,
                depth = stdDepth,
                level = stdDepth,
                examName = cleanFinalMeaningful.firstOrNull() ?: stdTitle,
                examId = cleanSlug(cleanFinalMeaningful.firstOrNull() ?: stdTitle),
                iconType = inferIconForFolder(stdTitle, resolvedSecType, node.iconType),
                iconName = inferIconForFolder(stdTitle, resolvedSecType, node.iconType)
            )
        }

        // Discover root exams (e.g. "teaching") that have explicit non-format Sub-Exam children (e.g. "Master Cadre")
        val rootExamToSubExamsMap = HashMap<String, MutableList<String>>()
        for (node in normalizedRawNodes) {
            val segs = FolderStructureSyncService.extractMeaningfulSegments(node.fullPath)
            if (segs.size >= 2) {
                val rSlug = cleanSlug(segs[0])
                val secondSeg = segs[1]
                if (rSlug.isNotBlank() &&
                    !FolderStructureSyncService.isSectionContainerSegment(secondSeg) &&
                    !FolderStructureSyncService.isFormatBoxSlug(secondSeg)
                ) {
                    val list = rootExamToSubExamsMap.getOrPut(rSlug) { mutableListOf() }
                    if (list.none { cleanSlug(it) == cleanSlug(secondSeg) }) {
                        list.add(secondSeg)
                    }
                }
            }
        }

        // If a root exam (like "TEACHING") has explicit non-format Sub-Exam folders (like "Master Cadre"),
        // drop any empty template 2-segment format box (e.g. ["TEACHING", "PYQ"]) that has no approved tests at that path.
        val hierarchyCleanNodes = normalizedRawNodes.filterNot { node ->
            val segs = FolderStructureSyncService.extractMeaningfulSegments(node.fullPath)
            if (segs.size == 2 && FolderStructureSyncService.isFormatBoxSlug(segs[1])) {
                val rSlug = cleanSlug(segs[0])
                val subExamsForRoot = rootExamToSubExamsMap[rSlug]
                val nodeCanon = FolderStructureSyncService.canonicalizeFolderPath(node.fullPath)
                !subExamsForRoot.isNullOrEmpty() && nodeCanon !in testReconstructedCanonPaths
            } else {
                false
            }
        }

        val byPath = LinkedHashMap<String, FileSystemNode>()

        fun keyForNode(sectionType: String, fullPath: String, idFallback: String): String {
            val sec = sectionType.ifBlank { "GOVERNMENT_COMPETITIVE" }.uppercase(java.util.Locale.ROOT)
            val canon = FolderStructureSyncService.canonicalizeFolderPath(fullPath)
            return if (canon.isNotBlank() && canon != "root") {
                "$sec::$canon"
            } else {
                "$sec::id_${idFallback.lowercase(java.util.Locale.ROOT)}"
            }
        }

        // 1. Add all direct non-deleted nodes
        for (node in hierarchyCleanNodes) {
            val nodeCanon = FolderStructureSyncService.canonicalizeFolderPath(node.fullPath)
            if (isCanonPathOrAncestorDeleted(nodeCanon, node.id, allDeletedCanonPaths, allDeletedIds)) continue

            val key = keyForNode(node.sectionType, node.fullPath, node.id)
            val existing = byPath[key]
            if (existing == null) {
                byPath[key] = node
            } else {
                val mergedRawMode = existing.paymentMode.ifBlank { node.paymentMode }
                val rawPrice = if (existing.price > 0) existing.price else node.price
                val rawDiamondPrice = if (existing.diamondPrice > 0) existing.diamondPrice else node.diamondPrice
                val rawBundlePrice = if (existing.bundlePrice > 0) existing.bundlePrice else node.bundlePrice
                val rawBundleDiamondPrice = if (existing.bundleDiamondPrice > 0) existing.bundleDiamondPrice else node.bundleDiamondPrice
                val mergedMode = resolvePaymentMode(
                    rawPaymentMode = mergedRawMode,
                    allowCash = if (existing.paymentMode.isNotBlank()) existing.allowCash else node.allowCash,
                    allowDiamonds = if (existing.paymentMode.isNotBlank()) existing.allowDiamonds else node.allowDiamonds,
                    priceInr = if (rawBundlePrice > 0) rawBundlePrice else rawPrice,
                    diamondPrice = if (rawBundleDiamondPrice > 0) rawBundleDiamondPrice else rawDiamondPrice
                )
                val mAllowCash = mergedMode != "DIAMOND_ONLY"
                val mAllowDiamonds = mergedMode != "CASH_ONLY"

                byPath[key] = existing.copy(
                    subtitle = existing.subtitle.ifBlank { node.subtitle },
                    firestorePath = existing.firestorePath.ifBlank { node.firestorePath },
                    hasChildren = existing.hasChildren || node.hasChildren,
                    subfolderNames = if (existing.subfolderNames.isNotEmpty()) existing.subfolderNames else node.subfolderNames,
                    subExamsList = if (existing.subExamsList.isNotEmpty()) existing.subExamsList else node.subExamsList,
                    sortOrder = if (existing.sortOrder != 0) existing.sortOrder else node.sortOrder,
                    isLocked = existing.isLocked || node.isLocked,
                    isPaid = existing.isPaid || node.isPaid,
                    price = if (!mAllowCash) 0 else rawPrice,
                    diamondPrice = if (!mAllowDiamonds) 0 else rawDiamondPrice,
                    isBatchBundle = existing.isBatchBundle || node.isBatchBundle,
                    hasDemoTests = existing.hasDemoTests || node.hasDemoTests,
                    allowFreeDemo = existing.allowFreeDemo || node.allowFreeDemo,
                    demoTestIds = (existing.demoTestIds + node.demoTestIds).distinct(),
                    bundleTestIds = (existing.bundleTestIds + node.bundleTestIds).distinct(),
                    bundlePrice = if (!mAllowCash) 0 else rawBundlePrice,
                    bundleDiamondPrice = if (!mAllowDiamonds) 0 else rawBundleDiamondPrice,
                    paymentMode = mergedMode,
                    allowCash = mAllowCash,
                    allowDiamonds = mAllowDiamonds
                )
            }
        }

        // 2. Reconstruct all ancestor folders from meaningful segments (depth >= 2) and non-deleted subfolderNames
        val snapshotNodes = byPath.values.toList()
        for (node in snapshotNodes) {
            val meaningful = FolderStructureSyncService.extractMeaningfulSegments(node.fullPath)
            if (meaningful.isNotEmpty()) {
                val mainExamOrSubj = meaningful.first()
                val mainSlug = cleanSlug(mainExamOrSubj)
                val secType = if (node.sectionType.equals("SUBJECT_WISE", ignoreCase = true) ||
                    (mainSlug in knownSubjectWiseRootSlugs && mainSlug !in knownExplicitCompetitiveRootSlugs) ||
                    isSubjectWiseHint(node.fullPath)
                ) {
                    "SUBJECT_WISE"
                } else {
                    "GOVERNMENT_COMPETITIVE"
                }
                val secTitle = if (secType == "SUBJECT_WISE") "Subject Wise Study Matrix" else "Government & Competitive Exams"
                val defaultRootCat = if (secType == "SUBJECT_WISE") "Subject Wise Study" else "Competitive"

                for (i in 0 until meaningful.lastIndex) {
                    val fName = meaningful[i]
                    if (FolderStructureSyncService.isSectionContainerSegment(fName)) continue
                    val computedDepth = i + 2
                    if (computedDepth == 2 && FolderStructureSyncService.isFormatBoxSlug(fName)) continue

                    val subMeaningful = meaningful.subList(0, i + 1)
                    val fPath = "$defaultRootCat / ${subMeaningful.joinToString(" / ")}"
                    val ancCanon = FolderStructureSyncService.canonicalizeFolderPath(fPath)
                    if (isCanonPathOrAncestorDeleted(ancCanon, cleanSlug(fName), allDeletedCanonPaths, allDeletedIds)) continue

                    val key = keyForNode(secType, fPath, fName)
                    if (!byPath.containsKey(key)) {
                        val pPath = if (i > 0) "$defaultRootCat / ${meaningful.subList(0, i).joinToString(" / ")}" else defaultRootCat
                        val pName = if (i > 0) meaningful[i - 1] else defaultRootCat
                        val iconType = inferIconForFolder(fName, secType, "")
                        val fsPath = FolderStructureSyncService.buildCandidateFirestorePaths(fPath, secType).firstOrNull().orEmpty()
                        byPath[key] = FileSystemNode(
                            id = cleanSlug(subMeaningful.joinToString("_")),
                            category = defaultRootCat,
                            title = fName,
                            examName = mainExamOrSubj,
                            level = computedDepth,
                            parentId = pName,
                            iconType = iconType,
                            iconName = iconType,
                            folderPath = fPath,
                            firestorePath = fsPath,
                            examId = cleanSlug(mainExamOrSubj),
                            subExamId = if (computedDepth >= 3) cleanSlug(fName) else "",
                            fullPath = fPath,
                            parentPath = pPath,
                            parentName = pName,
                            sectionType = secType,
                            sectionTitle = secTitle,
                            rootCategory = defaultRootCat,
                            depth = computedDepth,
                            pathSegments = listOf(defaultRootCat) + subMeaningful,
                            hasChildren = true,
                            status = "ACTIVE"
                        )
                    }
                }

                // Expand subfolderNames from Firebase folder documents (including nested subfolders under format boxes like Short Practice Set -> GK_GS)
                val parentCanon = FolderStructureSyncService.canonicalizeFolderPath(node.fullPath)
                if (parentCanon !in parentsWithLiveSubfolderDocs) {
                    val rootHasSubExams = meaningful.size == 1 && !rootExamToSubExamsMap[mainSlug].isNullOrEmpty()
                    for (subName in node.subfolderNames) {
                        val rawSub = subName.trim()
                        if (rawSub.isBlank() || FolderStructureSyncService.isSectionContainerSegment(rawSub)) continue
                        if (rootHasSubExams && FolderStructureSyncService.isFormatBoxSlug(rawSub)) continue
                        val subNormSlug = FolderStructureSyncService.normalizeLeafFolderSlug(cleanSlug(rawSub))
                        val cleanSub = when (subNormSlug) {
                            "mock_tests" -> "Mock Test"
                            "practice_tests" -> "Short Practice Set"
                            "pyq" -> "PYQ"
                            "study_notes" -> "Study Notes"
                            else -> rawSub
                        }
                        if (meaningful.any { FolderStructureSyncService.normalizeLeafFolderSlug(cleanSlug(it)) == subNormSlug }) continue

                        val childMeaningful = meaningful + cleanSub
                        val childPath = "$defaultRootCat / ${childMeaningful.joinToString(" / ")}"
                        val childCanon = FolderStructureSyncService.canonicalizeFolderPath(childPath)
                        val childId = cleanSlug(childMeaningful.joinToString("_"))
                        if (isCanonPathOrAncestorDeleted(childCanon, childId, allDeletedCanonPaths, allDeletedIds)) continue

                        val childKey = keyForNode(secType, childPath, childId)
                        if (!byPath.containsKey(childKey)) {
                            val childDepth = childMeaningful.size + 1
                            val childIcon = inferIconForFolder(cleanSub, secType, "")
                            val childFsPath = FolderStructureSyncService.buildCandidateFirestorePaths(childPath, secType).firstOrNull().orEmpty()
                            byPath[childKey] = FileSystemNode(
                                id = childId,
                                category = defaultRootCat,
                                title = cleanSub,
                                examName = mainExamOrSubj,
                                level = childDepth,
                                parentId = node.id.ifBlank { node.title },
                                iconType = childIcon,
                                iconName = childIcon,
                                folderPath = childPath,
                                firestorePath = childFsPath,
                                examId = mainSlug,
                                subExamId = cleanSlug(cleanSub),
                                fullPath = childPath,
                                parentPath = node.fullPath,
                                parentName = node.title,
                                sectionType = secType,
                                sectionTitle = secTitle,
                                rootCategory = defaultRootCat,
                                depth = childDepth,
                                pathSegments = listOf(defaultRootCat) + childMeaningful,
                                hasChildren = false,
                                status = "ACTIVE"
                            )
                        }
                    }
                }
            }
        }

        // 3. Final filter to guarantee no node whose ancestor was deleted remains
        val filteredValues = byPath.values.filterNot { n ->
            val c = FolderStructureSyncService.canonicalizeFolderPath(n.fullPath)
            isCanonPathOrAncestorDeleted(c, n.id, allDeletedCanonPaths, allDeletedIds)
        }

        val parentCanonSet = filteredValues.mapNotNull {
            val c = FolderStructureSyncService.canonicalizeFolderPath(it.parentPath)
            if (c.isNotBlank() && c != "root") "${it.sectionType}::$c" else null
        }.toSet()

        // 4. Deduplicate approvedTests by id and compute testCount + demo/batch info for every folder node
        val uniqueApprovedTests = approvedTests.distinctBy { it.id }

        val enrichedNodes = filteredValues.map { n ->
            val myCanon = "${n.sectionType}::${FolderStructureSyncService.canonicalizeFolderPath(n.fullPath)}"
            val reallyHasChildren = myCanon in parentCanonSet
            val nodeMeaningful = FolderStructureSyncService.extractMeaningfulSegments(n.fullPath)
            val nodeSlugs = nodeMeaningful.mapIndexed { idx, seg ->
                if (idx == nodeMeaningful.lastIndex) {
                    FolderStructureSyncService.normalizeFormatSlug(seg)
                } else {
                    FolderStructureSyncService.slugify(seg)
                }
            }.filter { it.isNotEmpty() }
            val nodeIdClean = n.id.trim().lowercase(java.util.Locale.ROOT)

            val matchingTests = if (nodeSlugs.isEmpty()) {
                emptyList()
            } else {
                uniqueApprovedTests.filter { t ->
                    val pathPrefixMatch = t.meaningfulSlugs.size >= nodeSlugs.size &&
                        t.meaningfulSlugs.indices.take(nodeSlugs.size).all { idx ->
                            val a = t.meaningfulSlugs[idx]
                            val b = nodeSlugs[idx]
                            a == b || FolderStructureSyncService.normalizeFormatSlug(a) == FolderStructureSyncService.normalizeFormatSlug(b)
                        }
                    val subExamFallbackMatch = t.meaningfulSlugs.size == 2 &&
                        t.meaningfulSlugs.first() == nodeSlugs.first() &&
                        FolderStructureSyncService.isFormatBoxSlug(t.meaningfulSlugs.last()) && (
                            (nodeSlugs.size == 2 && !FolderStructureSyncService.isFormatBoxSlug(nodeSlugs.last())) ||
                            (nodeSlugs.size == 3 && FolderStructureSyncService.normalizeFormatSlug(t.meaningfulSlugs.last()) == FolderStructureSyncService.normalizeFormatSlug(nodeSlugs.last()))
                        )
                    val idMatch = nodeIdClean.isNotBlank() &&
                        !FolderStructureSyncService.isFormatBoxSlug(nodeIdClean) &&
                        t.folderId.isNotBlank() &&
                        t.folderId.trim().lowercase(java.util.Locale.ROOT) == nodeIdClean &&
                        (t.meaningfulSlugs.isEmpty() || t.meaningfulSlugs.first() == nodeSlugs.first())
                    pathPrefixMatch || subExamFallbackMatch || idMatch
                }
            }

            val matchingTestCount = matchingTests.size
            val discoveredDemoIds = (n.demoTestIds + matchingTests.filter { it.isDemoOrFree }.map { it.id } + matchingTests.flatMap { it.demoTestIds }).distinct()
            val discoveredDemoIdsLower = discoveredDemoIds.map { it.lowercase(java.util.Locale.ROOT) }.toSet()
            val discoveredHasDemo = n.hasDemoTests || n.allowFreeDemo || discoveredDemoIds.isNotEmpty()
            val folderCanon = FolderStructureSyncService.canonicalizeFolderPath(n.fullPath)
            val folderPricingDoc = _testPricingControlMap.value[n.id]
                ?: _testPricingControlMap.value["folder_${n.id}"]
                ?: _testPricingControlMap.value[nodeIdClean]
                ?: _testPricingControlMap.value["folder_$nodeIdClean"]
                ?: _testPricingControlMap.value[folderCanon]

            val explicitFolderIsLocked = folderPricingDoc?.let { extractSafeBoolean(it, "isLocked", "locked", "isPaid", "paid") }
            val explicitFolderPaymentMode = folderPricingDoc?.getString("paymentMode")?.trim()?.uppercase()
            val explicitFolderPrice = folderPricingDoc?.let { extractSafePrice(it) }?.takeIf { it > 0 }
            val explicitFolderDiamonds = folderPricingDoc?.let { extractSafeDiamondPrice(it) }?.takeIf { it > 0 }
            val explicitFolderIsDemo = folderPricingDoc?.let { extractSafeBoolean(it, "isDemo", "isFreeDemo", "freeDemo", "demo") }

            val rawDiscoveredBundlePrice = when {
                explicitFolderIsLocked == false -> 0
                explicitFolderPrice != null && explicitFolderPrice > 0 -> explicitFolderPrice
                n.bundlePrice > 0 -> n.bundlePrice
                n.price > 0 -> n.price
                else -> (matchingTests.firstOrNull { it.bundlePrice > 0 }?.bundlePrice ?: 0)
            }
            val rawDiscoveredBundleDiamondPrice = when {
                explicitFolderIsLocked == false -> 0
                explicitFolderDiamonds != null && explicitFolderDiamonds > 0 -> explicitFolderDiamonds
                n.bundleDiamondPrice > 0 -> n.bundleDiamondPrice
                n.diamondPrice > 0 -> n.diamondPrice
                else -> (matchingTests.firstOrNull { it.bundleDiamondPrice > 0 }?.bundleDiamondPrice ?: 0)
            }
            val discoveredModeRaw = explicitFolderPaymentMode ?: n.paymentMode.ifBlank {
                matchingTests.firstOrNull { it.isLocked && !it.isDemoOrFree && it.paymentMode.isNotBlank() }?.paymentMode.orEmpty()
            }
            val discoveredMode = resolvePaymentMode(
                rawPaymentMode = discoveredModeRaw,
                allowCash = n.allowCash,
                allowDiamonds = n.allowDiamonds,
                priceInr = rawDiscoveredBundlePrice,
                diamondPrice = rawDiscoveredBundleDiamondPrice
            )
            val dAllowCash = discoveredMode != "DIAMOND_ONLY"
            val dAllowDiamonds = discoveredMode != "CASH_ONLY"
            val isExplicitlyFree = explicitFolderIsLocked == false || explicitFolderPaymentMode == "FREE"
            val discoveredBundlePrice = if (isExplicitlyFree || !dAllowCash) 0 else rawDiscoveredBundlePrice
            val discoveredBundleDiamondPrice = if (isExplicitlyFree || !dAllowDiamonds) 0 else rawDiscoveredBundleDiamondPrice
            val discoveredIsLocked = when {
                isExplicitlyFree -> false
                explicitFolderIsLocked == true -> true
                else -> (n.isLocked && n.paymentMode != "FREE") || discoveredBundlePrice > 0 || discoveredBundleDiamondPrice > 0
            }
            val discoveredBundleIds = if (discoveredIsLocked) {
                (n.bundleTestIds + matchingTests.filter { it.id.lowercase(java.util.Locale.ROOT) !in discoveredDemoIdsLower }.map { it.id } + matchingTests.flatMap { it.bundleTestIds }).distinct()
            } else {
                (n.bundleTestIds + matchingTests.filter { it.isLocked && !it.isDemoOrFree }.map { it.id } + matchingTests.flatMap { it.bundleTestIds }).distinct()
            }
            val discoveredIsBatch = !isExplicitlyFree && (explicitFolderIsLocked != false) && (n.isBatchBundle || (discoveredIsLocked && (discoveredHasDemo || discoveredBundleIds.size > 1 || matchingTestCount > 0)))

            n.copy(
                hasChildren = reallyHasChildren,
                testCount = matchingTestCount,
                isLocked = discoveredIsLocked,
                isPaid = if (isExplicitlyFree) false else (n.isPaid || discoveredBundlePrice > 0 || discoveredBundleDiamondPrice > 0),
                price = if (isExplicitlyFree || !dAllowCash) 0 else if (n.price > 0) n.price else discoveredBundlePrice,
                diamondPrice = if (isExplicitlyFree || !dAllowDiamonds) 0 else if (n.diamondPrice > 0) n.diamondPrice else discoveredBundleDiamondPrice,
                isBatchBundle = discoveredIsBatch,
                hasDemoTests = discoveredHasDemo,
                allowFreeDemo = discoveredHasDemo,
                demoTestIds = discoveredDemoIds,
                bundleTestIds = discoveredBundleIds,
                bundlePrice = if (isExplicitlyFree) 0 else discoveredBundlePrice,
                bundleDiamondPrice = if (isExplicitlyFree) 0 else discoveredBundleDiamondPrice,
                paymentMode = if (isExplicitlyFree) "FREE" else discoveredMode,
                allowCash = if (isExplicitlyFree) true else dAllowCash,
                allowDiamonds = if (isExplicitlyFree) true else dAllowDiamonds
            )
        }

        // 5. Propagate ancestor folder lock & pricing down to all descendant subfolders so no child folder inside a paid ₹100 parent folder is free
        val directComputedByKey = enrichedNodes.associateBy {
            "${it.sectionType}::${FolderStructureSyncService.canonicalizeFolderPath(it.fullPath)}"
        }

        return enrichedNodes.map { node ->
            val nodePricingDoc = _testPricingControlMap.value[node.id]
                ?: _testPricingControlMap.value["folder_${node.id}"]
                ?: _testPricingControlMap.value[FolderStructureSyncService.canonicalizeFolderPath(node.fullPath)]
            if (nodePricingDoc?.getBoolean("isLocked") == false ||
                nodePricingDoc?.getString("paymentMode")?.equals("FREE", ignoreCase = true) == true
            ) {
                return@map node.copy(
                    isLocked = false,
                    isPaid = false,
                    price = 0,
                    diamondPrice = 0,
                    bundlePrice = 0,
                    bundleDiamondPrice = 0,
                    paymentMode = "FREE"
                )
            }
            if (node.isLocked && (node.effectiveBundlePrice > 0 || node.effectiveBundleDiamondPrice > 0)) {
                return@map node
            }
            val meaningful = FolderStructureSyncService.extractMeaningfulSegments(node.fullPath)
            if (meaningful.size <= 1) return@map node

            val rootPrefix = if (node.sectionType == "SUBJECT_WISE") "Subject Wise Study" else "Competitive"
            var lockedAncestor: FileSystemNode? = null
            for (i in meaningful.lastIndex - 1 downTo 0) {
                val ancPath = "$rootPrefix / ${meaningful.subList(0, i + 1).joinToString(" / ")}"
                val ancKey = "${node.sectionType}::${FolderStructureSyncService.canonicalizeFolderPath(ancPath)}"
                val anc = directComputedByKey[ancKey]
                if (anc != null && anc.isLocked && (anc.effectiveBundlePrice > 0 || anc.effectiveBundleDiamondPrice > 0)) {
                    lockedAncestor = anc
                    break
                }
            }
            if (lockedAncestor == null) {
                node
            } else {
                node.copy(
                    isLocked = true,
                    isPaid = true,
                    price = lockedAncestor.price,
                    diamondPrice = lockedAncestor.diamondPrice,
                    isBatchBundle = true,
                    hasDemoTests = node.hasDemoTests || lockedAncestor.hasDemoTests,
                    allowFreeDemo = node.allowFreeDemo || lockedAncestor.allowFreeDemo,
                    demoTestIds = (node.demoTestIds + lockedAncestor.demoTestIds).distinct(),
                    bundleTestIds = (node.bundleTestIds + lockedAncestor.bundleTestIds).distinct(),
                    bundlePrice = lockedAncestor.bundlePrice,
                    bundleDiamondPrice = lockedAncestor.bundleDiamondPrice,
                    paymentMode = lockedAncestor.paymentMode,
                    allowCash = lockedAncestor.allowCash,
                    allowDiamonds = lockedAncestor.allowDiamonds
                )
            }
        }
    }

    private var combineFileSystemJob: kotlinx.coroutines.Job? = null
    private var saveEncryptedCacheJob: kotlinx.coroutines.Job? = null
    @Volatile private var hasInitialAppDirSnapshot = false
    @Volatile private var hasInitialTestsSnapshot = false
    @Volatile private var hasInitialCategoriesSnapshot = false
    @Volatile private var hasInitialFoldersSnapshot = false
    @Volatile private var initialStartupSyncGateOpen = false
    private val pendingInitialCategoryExamIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    @Volatile private var startupCachedBundle: LocalEncryptedCacheManager.AppCacheBundle? = null

    private val _isHomeCatalogReady = MutableStateFlow(false)
    val isHomeCatalogReady: StateFlow<Boolean> = _isHomeCatalogReady.asStateFlow()

    private fun checkAndOpenStartupSyncGate(): Boolean {
        if (!initialStartupSyncGateOpen &&
            hasInitialAppDirSnapshot &&
            hasInitialTestsSnapshot &&
            hasInitialCategoriesSnapshot &&
            hasInitialFoldersSnapshot &&
            pendingInitialCategoryExamIds.isEmpty()
        ) {
            initialStartupSyncGateOpen = true
        }
        return initialStartupSyncGateOpen
    }

    private fun combineAndEmitFileSystem() {
        if (!checkAndOpenStartupSyncGate()) return
        combineFileSystemJob?.cancel()
        combineFileSystemJob = repoScope.launch(Dispatchers.Default) {
            // Debounce catalog rebuilding by 200ms so rapid Firestore snapshot updates settle before rebuilding in-memory tree nodes
            kotlinx.coroutines.delay(200L)
            val categoriesAll = liveCategoriesRootList + liveCategoryExamsMap.values.flatten() + liveExamSubExamsMap.values.flatten()
            val liveSources = buildList {
                addAll(categoriesAll)
                addAll(appDirDocsList)
                addAll(makerxRegistryAppDirNodes)
                addAll(makerxRegistrySettingsNodes)
                addAll(foldersCollectionDocsList)
            }
            val testReconstructed = testReconstructedNodesFromTests
            val allApprovedTestSummaries = approvedTestsFromTestsCol
            val finalNodes = kotlinx.coroutines.withContext(Dispatchers.Default) {
                buildCompleteAppDirectoryNodes(
                    rawNodes = liveSources,
                    approvedTests = allApprovedTestSummaries,
                    testReconstructedNodes = testReconstructed
                )
            }
            // Never overwrite a populated catalog with an empty intermediate state, and only emit when the tree actually changes to prevent full-screen recomposition bursts
            if ((finalNodes.isNotEmpty() || _fileSystemNodes.value.isEmpty()) && finalNodes != _fileSystemNodes.value) {
                _fileSystemNodes.value = finalNodes
                updateActiveExamCategories(finalNodes, _selectedGoalCategory.value)
                updateActiveSubjectCategories(finalNodes)
            }
            if (finalNodes.isNotEmpty() || initialStartupSyncGateOpen) {
                _isHomeCatalogReady.value = true
            }

            // Debounce disk encryption I/O on Dispatchers.IO so UI & Default workers stay at 60 FPS
            saveEncryptedCacheJob?.cancel()
            saveEncryptedCacheJob = repoScope.launch(Dispatchers.IO) {
                kotlinx.coroutines.delay(600L)
                try {
                    val pricingMap = HashMap<String, LocalEncryptedCacheManager.CachedPricing>()
                    _testPricingControlMap.value.forEach { (k, doc) ->
                        val price = extractSafePrice(doc).toDouble()
                        val diamondPrice = extractSafeDiamondPrice(doc).toLong()
                        val isLocked = extractSafeBoolean(doc, "isLocked", "locked", "isPaid", "paid") ?: (price > 0.0 || diamondPrice > 0L)
                        val pMode = (doc.getString("paymentMode") ?: if (isLocked) "BOTH" else "FREE").uppercase()
                        val isDemo = extractSafeBoolean(doc, "isDemo", "isFreeDemo", "freeDemo", "demo") ?: false
                        val bundlePrice = extractSafeBundlePrice(doc, price.toInt()).toDouble()
                        val bundleDiamondPrice = extractSafeBundleDiamondPrice(doc, diamondPrice.toInt()).toLong()
                        pricingMap[k] = LocalEncryptedCacheManager.CachedPricing(
                            id = k,
                            isLocked = isLocked,
                            paymentMode = pMode,
                            price = price,
                            diamondPrice = diamondPrice,
                            isDemo = isDemo,
                            bundlePrice = bundlePrice,
                            bundleDiamondPrice = bundleDiamondPrice
                        )
                    }
                    val bundle = LocalEncryptedCacheManager.AppCacheBundle(
                        lastSyncTimestamp = LocalEncryptedCacheManager.getLastSyncTimestamp(),
                        lastSyncLocalMillis = System.currentTimeMillis(),
                        fileSystemNodes = finalNodes,
                        approvedTests = FolderStructureSyncService.cachedApprovedTestItems.value,
                        deletedItems = _deletedItemsRegistrySet.value,
                        pricingMap = pricingMap,
                        examFoldersLockMap = _examFoldersGlobalLockMap.value
                    )
                    LocalEncryptedCacheManager.saveCacheBundle(bundle)
                } catch (e: Throwable) {
                    android.util.Log.w("AppRepository", "Failed saving encrypted cache: ${e.message}")
                }
            }
        }
    }

    private fun formatCleanDisplayTitle(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.contains("_")) return trimmed
        return trimmed.split("_")
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.uppercase(java.util.Locale.ROOT)
            }
    }

    private fun cleanSlug(raw: String?): String =
        raw?.trim()?.lowercase(java.util.Locale.ROOT)?.replace(SLUG_REGEX, "_")?.trim('_') ?: ""

    fun updateActiveSubjectCategories(nodes: List<FileSystemNode>) {
        val hasAppDirectory = nodes.any { it.sectionType.isNotBlank() }
        val filtered = if (hasAppDirectory) {
            nodes.filter { node ->
                node.sectionType.equals("SUBJECT_WISE", ignoreCase = true) &&
                    isTrueRootFolderNode(node)
            }
            .distinctBy { cleanSlug(it.title) }
            .sortedWith(compareBy<FileSystemNode> { if (it.sortOrder > 0) it.sortOrder else Int.MAX_VALUE }.thenBy { it.title })
            .map { node ->
                val icon = inferIconForFolder(node.title, "SUBJECT_WISE", node.iconType)
                SubjectCategory(
                    id = node.id,
                    name = node.title,
                    iconType = icon,
                    topicCount = if (node.testCount > 0) node.testCount else 50,
                    studiedMinutes = 25
                )
            }
        } else {
            nodes.filter { node ->
                val upperCat = node.category.uppercase()
                val upperId = node.id.uppercase()
                val upperParent = node.parentId.uppercase()
                val matchCategory = upperCat.contains("SUBJECT") || upperId.contains("SUBJECT") || upperParent.contains("SUBJECT")
                matchCategory && isTrueRootFolderNode(node)
            }.distinctBy { cleanSlug(it.title) }
            .sortedWith(compareBy<FileSystemNode> { if (it.sortOrder > 0) it.sortOrder else Int.MAX_VALUE }.thenBy { it.title })
            .map { node ->
                SubjectCategory(
                    id = node.id,
                    name = node.title,
                    iconType = inferIconForFolder(node.title, "SUBJECT_WISE", node.iconType),
                    topicCount = if (node.testCount > 0) node.testCount else 50,
                    studiedMinutes = 25
                )
            }
        }
        _liveSubjectCategories.value = filtered
    }

    fun updateActiveExamCategories(nodes: List<FileSystemNode>, section: MainExamSection) {
        val hasAppDirectory = nodes.any { it.sectionType.isNotBlank() }
        val subjectSlugs = nodes.filter {
            it.sectionType.equals("SUBJECT_WISE", ignoreCase = true) && isTrueRootFolderNode(it)
        }.map { cleanSlug(it.title) }.toSet()

        if (hasAppDirectory && section == MainExamSection.COMPETITIVE) {
            val filtered = nodes.filter { node ->
                node.sectionType.equals("GOVERNMENT_COMPETITIVE", ignoreCase = true) &&
                    isTrueRootFolderNode(node) &&
                    cleanSlug(node.title) !in subjectSlugs
            }
            .distinctBy { cleanSlug(it.title) }
            .sortedWith(compareBy<FileSystemNode> { if (it.sortOrder > 0) it.sortOrder else Int.MAX_VALUE }.thenBy { it.title })
            .map { node ->
                val displayName = formatCleanDisplayTitle(node.title)
                ExamCategory(
                    id = node.id,
                    name = displayName,
                    subtitle = node.subtitle.ifBlank { node.sectionTitle },
                    iconType = inferIconForFolder(displayName, "GOVERNMENT_COMPETITIVE", node.iconType),
                    questionCount = if (node.testCount > 0) node.testCount else 100,
                    timeMinutes = 90
                )
            }
            _liveExamCategories.value = filtered
            _liveAllGovernmentExams.value = filtered
            return
        }

        val targetCategoryStr = when (section) {
            MainExamSection.COMPETITIVE -> "Competitive"
            MainExamSection.SCHOOL -> "School"
            MainExamSection.SKILLS -> "Skills"
            MainExamSection.COLLEGE -> "University"
        }
        val filtered = nodes.filter { node ->
            val matchCategory = node.category.equals(targetCategoryStr, ignoreCase = true) ||
                    node.category.contains(targetCategoryStr, ignoreCase = true)
            matchCategory && isTrueRootFolderNode(node) && cleanSlug(node.title) !in subjectSlugs
        }.distinctBy { cleanSlug(it.title) }
        .sortedWith(compareBy<FileSystemNode> { if (it.sortOrder > 0) it.sortOrder else Int.MAX_VALUE }.thenBy { it.title })
        .map { node ->
            val displayName = formatCleanDisplayTitle(node.title)
            ExamCategory(
                id = node.id,
                name = displayName,
                subtitle = node.subtitle.ifBlank { node.examName },
                iconType = node.iconType,
                questionCount = if (node.testCount > 0) node.testCount else 100,
                timeMinutes = 90
            )
        }
        _liveExamCategories.value = filtered
    }

    private fun purgeDescendantListenersAndNodes(prefixKey: String) {
        val matchingKeys = examSubExamsListeners.keys.filter { it == prefixKey || it.startsWith("$prefixKey::") }
        for (k in matchingKeys) {
            examSubExamsListeners.remove(k)?.remove()
            liveExamSubExamsMap.remove(k)
        }
    }

    /**
     * Recursively attaches real-time snapshot listeners to `subExams` (Level 3),
     * `folderTypes` (Level 4), `subSeries` (Level 5+), and `subfolders` (any level up to depth 8).
     * Immediately removes any deleted folder (`isDeleted == true`, `isActive == false`, `status == "DELETED"`)
     * and all its nested subfolders.
     */
    private fun attachRecursiveSubfolderListeners(
        keyPrefix: String,
        parentDocRef: com.google.firebase.firestore.DocumentReference,
        parentFirestorePath: String,
        examId: String,
        examName: String,
        parentName: String,
        parentFullPath: String,
        parentSegments: List<String>,
        currentDepth: Int,
        secType: String,
        secTitle: String,
        rootCat: String
    ) {
        // Limit recursion depth and total active subcollection listeners to keep Firestore lightweight & crash-free
        if (currentDepth > 5 || examSubExamsListeners.size >= 80) return

        val subCollectionNames = when (currentDepth) {
            3 -> listOf("subfolders", "subExams", "folderTypes")
            else -> listOf("subfolders", "folderTypes")
        }

        for (colName in subCollectionNames) {
            val listenerKey = "$keyPrefix::$colName"
            if (examSubExamsListeners.containsKey(listenerKey) || examSubExamsListeners.size >= 60) continue

            fun processSubcollectionSnapshot(snap: com.google.firebase.firestore.QuerySnapshot) {
                repoScope.launch(Dispatchers.Default) {
                    val validNodes = mutableListOf<FileSystemNode>()
                    val localDeletedCanons = mutableSetOf<String>()
                    val activeDocIds = mutableSetOf<String>()

                    if (snap.documents.isNotEmpty() && colName == "subfolders") {
                        val parentCanon = FolderStructureSyncService.canonicalizeFolderPath(parentFullPath)
                        if (parentCanon.isNotBlank()) parentsWithLiveSubfolderDocs.add(parentCanon)
                    }

                    for (sDoc in snap.documents) {
                        val sName = (sDoc.getString("name") ?: sDoc.getString("title") ?: sDoc.getString("folderName") ?: sDoc.id).trim()
                        val sFullPath = if (sName.isNotBlank()) normalizeFolderPath("$parentFullPath / $sName") else ""
                        val sCanon = FolderStructureSyncService.canonicalizeFolderPath(sFullPath)

                        if (FolderStructureSyncService.isFolderDocDeleted(sDoc) || sName.isBlank()) {
                            if (sCanon.isNotBlank()) localDeletedCanons.add(sCanon)
                            purgeDescendantListenersAndNodes("$listenerKey::${sDoc.id}")
                            continue
                        }

                        activeDocIds.add(sDoc.id)
                        val sOrder = try {
                            sDoc.getLong("order")?.toInt() ?: sDoc.getLong("sortOrder")?.toInt() ?: 0
                        } catch (_: Exception) { 0 }

                        val subNames = try {
                            (sDoc.get("subfolderNames") as? List<*>)
                                ?.mapNotNull { it?.toString()?.trim()?.takeIf { str -> str.isNotEmpty() } }
                                ?: emptyList()
                        } catch (_: Exception) { emptyList() }

                        val childSegments = parentSegments + sName
                        val childFsPath = "$parentFirestorePath/$colName/${sDoc.id}"
                        val rawIconUrlField = (sDoc.getString("iconUrl") ?: "").trim()
                        val explicitIcon = (sDoc.getString("iconType") ?: sDoc.getString("iconName") ?: sDoc.getString("icon") ?: rawIconUrlField).trim()
                        val status = (sDoc.getString("status") ?: "ACTIVE").trim().uppercase(java.util.Locale.ROOT)
                        val rawPriceVal = extractSafePrice(sDoc)
                        val rawDiamondPriceVal = extractSafeDiamondPrice(sDoc)
                        val rawSBundlePriceVal = extractSafeBundlePrice(sDoc, rawPriceVal)
                        val rawSBundleDiamondPriceVal = extractSafeBundleDiamondPrice(sDoc, rawDiamondPriceVal)
                        val (sMode, sAllowCash, sAllowDiamonds) = extractPaymentModeInfo(
                            doc = sDoc,
                            priceVal = if (rawSBundlePriceVal > 0) rawSBundlePriceVal else rawPriceVal,
                            diamondPriceVal = if (rawSBundleDiamondPriceVal > 0) rawSBundleDiamondPriceVal else rawDiamondPriceVal
                        )
                        val priceVal = if (!sAllowCash) 0 else rawPriceVal
                        val diamondPriceVal = if (!sAllowDiamonds) 0 else rawDiamondPriceVal
                        val sBundlePriceVal = if (!sAllowCash) 0 else rawSBundlePriceVal
                        val sBundleDiamondPriceVal = if (!sAllowDiamonds) 0 else rawSBundleDiamondPriceVal
                        val sDemoIds = extractSafeStringList(sDoc, "demoTestIds", "freeDemoTestIds")
                        val sBundleIds = extractSafeStringList(sDoc, "bundleTestIds", "lockedTestIds")
                        val sHasDemo = extractSafeBoolean(sDoc, "hasDemoTests", "allowFreeDemo", "hasFreeDemo") == true || sDemoIds.isNotEmpty()
                        val sIsBatch = extractSafeBoolean(sDoc, "isBatchBundle", "isBundle", "batchBundle") == true || sBundleIds.isNotEmpty()
                        val sExplicitLocked = extractSafeBoolean(sDoc, "isLocked", "locked")
                        val sExplicitPaid = extractSafeBoolean(sDoc, "isPaid", "paid", "is_paid")
                        val sHasAnyPrice = priceVal > 0 || diamondPriceVal > 0 || sBundlePriceVal > 0 || sBundleDiamondPriceVal > 0

                        val childMeaningful = FolderStructureSyncService.extractMeaningfulSegments(sFullPath)
                        val scopedId = cleanSlug(childMeaningful.joinToString("_")).ifBlank { cleanSlug("${examId}_${sDoc.id}") }

                        validNodes.add(
                            FileSystemNode(
                                id = scopedId,
                                category = rootCat,
                                title = sName,
                                subtitle = (sDoc.getString("hindiTitle") ?: sDoc.getString("subtitle") ?: "").trim(),
                                examName = examName,
                                level = currentDepth,
                                parentId = parentName,
                                subExamsList = subNames,
                                subfolderNames = subNames,
                                iconType = inferIconForFolder(sName, secType, explicitIcon),
                                iconName = inferIconForFolder(sName, secType, explicitIcon),
                                iconUrl = sanitizeHttpIconUrl(rawIconUrlField),
                                folderPath = sFullPath,
                                firestorePath = childFsPath,
                                examId = examId,
                                subExamId = cleanSlug(sName),
                                fullPath = sFullPath,
                                parentPath = parentFullPath,
                                parentName = parentName,
                                sectionType = secType,
                                sectionTitle = secTitle,
                                rootCategory = rootCat,
                                depth = currentDepth,
                                pathSegments = childSegments,
                                hasChildren = subNames.isNotEmpty(),
                                status = status,
                                sortOrder = sOrder,
                                isLocked = (sExplicitLocked == true) || sHasAnyPrice || status == "LOCKED",
                                isPaid = (sExplicitPaid == true) || sHasAnyPrice,
                                price = if (priceVal > 0) priceVal else sBundlePriceVal,
                                diamondPrice = if (diamondPriceVal > 0) diamondPriceVal else sBundleDiamondPriceVal,
                                isBatchBundle = sIsBatch,
                                hasDemoTests = sHasDemo,
                                allowFreeDemo = sHasDemo,
                                demoTestIds = sDemoIds,
                                bundleTestIds = sBundleIds,
                                bundlePrice = sBundlePriceVal,
                                bundleDiamondPrice = sBundleDiamondPriceVal,
                                paymentMode = sMode,
                                allowCash = sAllowCash,
                                allowDiamonds = sAllowDiamonds
                            )
                        )

                        // Recurse within depth limit (including into format folders like Short Practice Set that contain subject subfolders like GK_GS)
                        if (currentDepth < 5) {
                            attachRecursiveSubfolderListeners(
                                keyPrefix = "$listenerKey::${sDoc.id}",
                                parentDocRef = sDoc.reference,
                                parentFirestorePath = childFsPath,
                                examId = examId,
                                examName = examName,
                                parentName = sName,
                                parentFullPath = sFullPath,
                                parentSegments = childSegments,
                                currentDepth = currentDepth + 1,
                                secType = secType,
                                secTitle = secTitle,
                                rootCat = rootCat
                            )
                        }
                    }

                    // Purge listeners for any subfolder document that was hard-deleted from this collection
                    val childPrefix = "$listenerKey::"
                    val staleChildKeys = examSubExamsListeners.keys.filter { k ->
                        if (!k.startsWith(childPrefix)) return@filter false
                        val remainder = k.removePrefix(childPrefix)
                        val docIdSegment = remainder.substringBefore("::")
                        docIdSegment.isNotBlank() && docIdSegment !in activeDocIds
                    }
                    for (staleKey in staleChildKeys) {
                        examSubExamsListeners.remove(staleKey)?.remove()
                        liveExamSubExamsMap.remove(staleKey)
                    }

                    deletedFolderCanonPathsBySource[listenerKey] = localDeletedCanons
                    liveExamSubExamsMap[listenerKey] = validNodes
                    combineAndEmitFileSystem()
                }
            }

            val reg = parentDocRef.collection(colName)
                .addSnapshotListener { snap, err ->
                    if (err != null || snap == null) return@addSnapshotListener
                    processSubcollectionSnapshot(snap)
                }
            examSubExamsListeners[listenerKey] = reg
        }
    }

    private fun attachExamSubcollectionsListener(catDocId: String, examDoc: com.google.firebase.firestore.DocumentSnapshot) {
        val examId = examDoc.id
        val examName = (examDoc.getString("name") ?: examDoc.getString("title") ?: examId).trim()
        val isSubject = catDocId.contains("subject", ignoreCase = true)
        val secType = if (isSubject) "SUBJECT_WISE" else "GOVERNMENT_COMPETITIVE"
        val secTitle = if (isSubject) "Subject Wise Study Matrix" else "Government & Competitive Exams"
        val rootCat = if (isSubject) "Subject Wise Study" else "Competitive"
        val examFullPath = normalizeFolderPath("$rootCat / $examName")

        attachRecursiveSubfolderListeners(
            keyPrefix = "$catDocId::$examId",
            parentDocRef = examDoc.reference,
            parentFirestorePath = "categories/$catDocId/exams/$examId",
            examId = examId,
            examName = examName,
            parentName = examName,
            parentFullPath = examFullPath,
            parentSegments = listOf(rootCat, examName),
            currentDepth = 3,
            secType = secType,
            secTitle = secTitle,
            rootCat = rootCat
        )
    }

    private fun attachCategoryExamsCollectionListener(catDocId: String) {
        if (categoryExamsListeners.containsKey(catDocId)) return
        val isSubject = catDocId.contains("subject", ignoreCase = true)
        val rootCat = if (isSubject) "Subject Wise Study" else "Competitive"
        val examsCol = db.collection("categories").document(catDocId).collection("exams")

        fun processExamsSnapshot(examSnap: com.google.firebase.firestore.QuerySnapshot) {
            repoScope.launch(Dispatchers.Default) {
                val examNodes = mutableListOf<FileSystemNode>()
                val deletedExamCanons = mutableSetOf<String>()
                val activeExamIds = mutableSetOf<String>()

                for (eDoc in examSnap.documents) {
                    val eName = (eDoc.getString("name") ?: eDoc.getString("title") ?: eDoc.id).trim()
                    val eFullPath = if (eName.isNotBlank()) normalizeFolderPath("$rootCat / $eName") else ""
                    val eCanon = FolderStructureSyncService.canonicalizeFolderPath(eFullPath)
                    val eSlug = cleanSlug(eName)
                    val eDocIdLower = eDoc.id.trim().lowercase(java.util.Locale.ROOT)

                    val isExplicitlyDeleted = FolderStructureSyncService.isFolderDocDeleted(eDoc) ||
                        eDocIdLower in FolderStructureSyncService.liveDeletedRegistryIds ||
                        (eSlug.isNotBlank() && !FolderStructureSyncService.isGenericLeafOrFormatSlug(eSlug) && eSlug in FolderStructureSyncService.liveDeletedRegistryIds) ||
                        (eCanon.isNotBlank() && FolderStructureSyncService.liveDeletedCanonPaths.any { eCanon == it || eCanon.startsWith("$it/") })

                    if (isSyntheticDeletedOrGhostDoc(eDoc) || isExplicitlyDeleted || eName.isBlank()) {
                        if (eCanon.isNotBlank()) deletedExamCanons.add(eCanon)
                        purgeDescendantListenersAndNodes("$catDocId::${eDoc.id}")
                        continue
                    }

                    activeExamIds.add(eDoc.id)
                    examNodes.addAll(parseCategoryExamDoc(eDoc, catDocId))
                    attachExamSubcollectionsListener(catDocId, eDoc)
                }

                // Purge any exam listener whose exam document was hard-deleted from Firestore
                val prefix = "$catDocId::"
                val staleKeys = examSubExamsListeners.keys.filter { k ->
                    if (!k.startsWith(prefix)) return@filter false
                    val examIdSeg = k.removePrefix(prefix).substringBefore("::")
                    examIdSeg.isNotBlank() && examIdSeg !in activeExamIds
                }
                for (staleKey in staleKeys) {
                    examSubExamsListeners.remove(staleKey)?.remove()
                    liveExamSubExamsMap.remove(staleKey)
                }

                deletedFolderCanonPathsBySource["cat_exams::$catDocId"] = deletedExamCanons
                liveCategoryExamsMap[catDocId] = examNodes
                pendingInitialCategoryExamIds.remove(catDocId)
                combineAndEmitFileSystem()
            }
        }

        examsCol.get(com.google.firebase.firestore.Source.SERVER)
            .addOnSuccessListener { snap -> if (snap != null) processExamsSnapshot(snap) }
            .addOnFailureListener {
                examsCol.get().addOnSuccessListener { snap ->
                    if (snap != null) processExamsSnapshot(snap) else pendingInitialCategoryExamIds.remove(catDocId)
                }.addOnFailureListener {
                    pendingInitialCategoryExamIds.remove(catDocId)
                }
            }

        val listener = examsCol.addSnapshotListener { examSnap, examErr ->
            if (examErr != null || examSnap == null) {
                pendingInitialCategoryExamIds.remove(catDocId)
                return@addSnapshotListener
            }
            processExamsSnapshot(examSnap)
        }
        categoryExamsListeners[catDocId] = listener
    }

    private var isSyncInProgress = false
    private var hasStartedListeningToFileSystem = false

    private fun processCategoriesSnapshotInternal(snapshot: com.google.firebase.firestore.QuerySnapshot) {
        val protectedCatIds = setOf("govt_exams", "subject_study", "subject_wise")
        val rootNodes = mutableListOf<FileSystemNode>()
        val deletedCatCanons = mutableSetOf<String>()

        for (catDoc in snapshot.documents) {
            val catName = (catDoc.getString("name") ?: catDoc.getString("title") ?: catDoc.id).trim()
            val rawFullPath = (catDoc.getString("fullPath") ?: catDoc.getString("displayPath") ?: catDoc.getString("folderPath") ?: "").trim()
            val rawParentPath = (catDoc.getString("parentPath") ?: catDoc.getString("parentDisplayPath") ?: "").trim()

            val catSlug = cleanSlug(catName)
            val catDocIdLower = catDoc.id.trim().lowercase(java.util.Locale.ROOT)
            val isExplicitlyDeleted = FolderStructureSyncService.isFolderDocDeleted(catDoc) ||
                (catDoc.id !in protectedCatIds && (
                    catDocIdLower in FolderStructureSyncService.liveDeletedRegistryIds ||
                    (catSlug.isNotBlank() && !FolderStructureSyncService.isGenericLeafOrFormatSlug(catSlug) && catSlug in FolderStructureSyncService.liveDeletedRegistryIds) ||
                    (catName.lowercase(java.util.Locale.ROOT) in FolderStructureSyncService.liveDeletedRegistryIds)
                ))

            if (isSyntheticDeletedOrGhostDoc(catDoc) || isExplicitlyDeleted) {
                val canon = FolderStructureSyncService.canonicalizeFolderPath(rawFullPath.ifBlank { catName })
                if (canon.isNotBlank()) deletedCatCanons.add(canon)
                continue
            }

            if (catDoc.id !in protectedCatIds &&
                (rawFullPath.isNotBlank() || rawParentPath.isNotBlank() || !FolderStructureSyncService.isSectionContainerSegment(catName))
            ) {
                parseAppDirectoryDoc(catDoc)?.let { rootNodes.add(it) }
            }

            val isSubject = catName.contains("Subject", ignoreCase = true) || catDoc.id.contains("subject", ignoreCase = true)
            val secType = if (isSubject) "SUBJECT_WISE" else "GOVERNMENT_COMPETITIVE"
            val secTitle = if (isSubject) "Subject Wise Study Matrix" else "Government & Competitive Exams"
            val hindiTitle = (catDoc.getString("hindiTitle") ?: catDoc.getString("subtitle") ?: "").trim()
            val sortOrder = catDoc.getLong("order")?.toInt() ?: catDoc.getLong("sortOrder")?.toInt() ?: 0

            val subfolderNames = try {
                (catDoc.get("subfolderNames") as? List<*>)
                    ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                    ?: emptyList()
            } catch (_: Exception) { emptyList() }

            if (FolderStructureSyncService.isSectionContainerSegment(catName) || catDoc.id in protectedCatIds) {
                rootNodes.add(
                    FileSystemNode(
                        id = catDoc.id,
                        category = if (isSubject) "Subject Wise Study" else "Competitive",
                        title = catName,
                        subtitle = hindiTitle,
                        examName = catName,
                        level = 1,
                        parentId = "",
                        subExamsList = subfolderNames,
                        iconType = inferIconForFolder(catName, secType, (catDoc.getString("iconUrl") ?: "").trim()),
                        iconName = inferIconForFolder(catName, secType, ""),
                        folderPath = catName,
                        firestorePath = "categories/${catDoc.id}",
                        examId = catDoc.id,
                        fullPath = catName,
                        parentPath = "",
                        parentName = "",
                        sectionType = secType,
                        sectionTitle = secTitle,
                        rootCategory = if (isSubject) "Subject Wise Study" else "Competitive",
                        depth = 1,
                        pathSegments = listOf(catName),
                        hasChildren = true,
                        status = "ACTIVE",
                        sortOrder = sortOrder
                    )
                )
            }
        }
        deletedFolderCanonPathsBySource["categories_root"] = deletedCatCanons
        liveCategoriesRootList = rootNodes
    }

    private fun processAppDirectorySnapshotInternal(snapshot: com.google.firebase.firestore.QuerySnapshot) {
        val localDeletedCanons = mutableSetOf<String>()
        val localDeletedIds = mutableSetOf<String>()
        val parsedNodes = mutableListOf<FileSystemNode>()
        var parsedRegistryNodes = emptyList<FileSystemNode>()

        for (doc in snapshot.documents) {
            val docIdLower = doc.id.trim().lowercase(java.util.Locale.ROOT)
            if (docIdLower == "deleted_folders") {
                val paths = (doc.get("deletedPaths") as? List<*>) ?: emptyList<Any>()
                for (p in paths) {
                    val c = FolderStructureSyncService.canonicalizeFolderPath(p?.toString() ?: "")
                    if (c.isNotBlank()) localDeletedCanons.add(c)
                }
                val ids = (doc.get("deletedIds") as? List<*>) ?: emptyList<Any>()
                for (id in ids) {
                    val idStr = id?.toString()?.trim()?.lowercase(java.util.Locale.ROOT) ?: ""
                    if (idStr.isNotBlank()) localDeletedIds.add(idStr)
                }
                continue
            }
            if (docIdLower == "folder_structure") {
                continue
            }
            if (docIdLower == "makerx_folder_registry") {
                val (regNodes, regDelCanons) = parseMakerXFolderRegistryDoc(doc)
                parsedRegistryNodes = regNodes
                localDeletedCanons.addAll(regDelCanons)
                continue
            }
            if (docIdLower == "master_tree" || docIdLower == "manifest") {
                parsedNodes.addAll(parseMasterTreeDoc(doc))
                continue
            }
            if (FolderStructureSyncService.isFolderDocDeleted(doc)) {
                val rawPath = (
                    doc.getString("fullPath")
                        ?: doc.getString("displayPath")
                        ?: doc.getString("folderPath")
                        ?: doc.getString("name")
                        ?: ""
                    ).trim()
                val c = FolderStructureSyncService.canonicalizeFolderPath(rawPath)
                if (c.isNotBlank()) localDeletedCanons.add(c)
                localDeletedIds.add(docIdLower)
                continue
            }
            parseAppDirectoryDoc(doc)?.let { node ->
                parsedNodes.add(node)
            }
        }

        // Filter out any parsed nodes that match explicit deletions from deleted_folders
        parsedNodes.removeAll { node ->
            val nodeCanon = FolderStructureSyncService.canonicalizeFolderPath(node.fullPath)
            val nodeId = node.id.trim().lowercase(java.util.Locale.ROOT)
            (!FolderStructureSyncService.isGenericLeafOrFormatSlug(nodeId) && nodeId in localDeletedIds) ||
                (nodeCanon.isNotBlank() && localDeletedCanons.any { del ->
                    nodeCanon == del || nodeCanon.startsWith("$del/")
                })
        }

        explicitDeletedFolderCanonPaths = localDeletedCanons
        explicitDeletedFolderIds = localDeletedIds
        appDirDocsList = parsedNodes
        if (parsedRegistryNodes.isNotEmpty() || snapshot.documents.any { it.id == "makerx_folder_registry" }) {
            makerxRegistryAppDirNodes = parsedRegistryNodes
        }
    }

    private fun processSettingsRegistryDocInternal(doc: com.google.firebase.firestore.DocumentSnapshot) {
        val (regNodes, regDelCanons) = parseMakerXFolderRegistryDoc(doc)
        deletedFolderCanonPathsBySource["settings_makerx_registry"] = regDelCanons
        makerxRegistrySettingsNodes = regNodes
    }

    private fun processFoldersSnapshotInternal(snapshot: com.google.firebase.firestore.QuerySnapshot) {
        val localDeletedCanons = mutableSetOf<String>()
        val parsedFolders = mutableListOf<FileSystemNode>()

        for (doc in snapshot.documents) {
            if (FolderStructureSyncService.isFolderDocDeleted(doc)) {
                val rawPath = (
                    doc.getString("fullPath")
                        ?: doc.getString("displayPath")
                        ?: doc.getString("folderPath")
                        ?: doc.getString("path")
                        ?: doc.getString("name")
                        ?: ""
                    ).trim()
                val c = FolderStructureSyncService.canonicalizeFolderPath(rawPath)
                if (c.isNotBlank()) localDeletedCanons.add(c)
                continue
            }
            val node = parseAppDirectoryDoc(doc) ?: parseFolderStructureDoc(doc)
            if (node != null) parsedFolders.add(node)
        }

        deletedFolderCanonPathsBySource["folders_mirror"] = localDeletedCanons
        foldersCollectionDocsList = parsedFolders
    }

    private var liveTestsCollectionDocs: List<com.google.firebase.firestore.DocumentSnapshot> = emptyList()
    private var rebuildTestsJob: kotlinx.coroutines.Job? = null

    private fun processTestsForFoldersInternal(snapshot: com.google.firebase.firestore.QuerySnapshot) {
        val approvedDocs = snapshot.documents.filter { FolderStructureSyncService.isDocApproved(it) }
        liveTestsCollectionDocs = approvedDocs
        val (nodes, summaries) = parseApprovedTestDocsForFoldersAndCounts(approvedDocs)
        testReconstructedNodesFromTests = nodes
        approvedTestsFromTestsCol = summaries
    }

    private fun rebuildInMemoryTestsAndEmit() {
        rebuildTestsJob?.cancel()
        rebuildTestsJob = repoScope.launch(Dispatchers.Default) {
            try {
                // Strictly filter to only APPROVED and non-deleted tests from the 'tests' collection
                val approvedTestsDocs = liveTestsCollectionDocs.filter { FolderStructureSyncService.isDocApproved(it) }
                if (approvedTestsDocs.isNotEmpty()) {
                    val (nodes, summaries) = parseApprovedTestDocsForFoldersAndCounts(approvedTestsDocs)
                    testReconstructedNodesFromTests = nodes
                    approvedTestsFromTestsCol = summaries
                } else if (!hasInitialTestsSnapshot) {
                    // Do not wipe out startup cache while awaiting initial Firestore network snapshot!
                } else if (liveTestsCollectionDocs.isEmpty()) {
                    testReconstructedNodesFromTests = emptyList()
                    approvedTestsFromTestsCol = emptyList()
                }
                testReconstructedNodesFromSubmissions = emptyList()
                approvedTestsFromSubmissionsCol = emptyList()

                // Deduplicate by test.id = doc.getString("id") ?: doc.id
                val mergedById = LinkedHashMap<String, com.google.firebase.firestore.DocumentSnapshot>()
                for (doc in approvedTestsDocs) {
                    val key = (doc.getString("id") ?: doc.getString("testId") ?: doc.id).trim().lowercase(java.util.Locale.ROOT)
                    if (key.isBlank()) continue
                    val existing = mergedById[key]
                    if (existing == null) {
                        mergedById[key] = doc
                    } else {
                        val existingQSize = FolderStructureSyncService.extractQuestionsCountFast(existing)
                        val candidateQSize = FolderStructureSyncService.extractQuestionsCountFast(doc)
                        if (candidateQSize > existingQSize) {
                            mergedById[key] = doc
                        }
                    }
                }
                val combinedDocs = mergedById.values.toList()
                if (combinedDocs.isNotEmpty()) {
                    FolderStructureSyncService.inMemoryTestDocs = combinedDocs
                    val parsedItems = ArrayList<com.example.ui.screens.TestItem>(combinedDocs.size)
                    for (doc in combinedDocs) {
                        if (FolderStructureSyncService.isDocApproved(doc)) {
                            FolderStructureSyncService.parseFirestoreTestItem(doc, "", "")?.let {
                                parsedItems.add(it)
                            }
                        }
                    }
                    FolderStructureSyncService.updateCachedTests(FolderStructureSyncService.deduplicateTests(parsedItems))
                }
            } catch (e: Exception) {
                android.util.Log.w("AppRepository", "Error rebuilding in-memory tests: ${e.message}")
            }
            combineAndEmitFileSystem()
        }
    }

    private fun processExamFoldersSnapshotInternal(snap: com.google.firebase.firestore.QuerySnapshot) {
        val folderLockMap = HashMap(_examFoldersGlobalLockMap.value)
        for (doc in snap.documents) {
            val price = (doc.get("price") as? Number)?.toDouble() ?: 0.0
            val diamondPrice = (doc.get("diamondPrice") as? Number)?.toInt() ?: 0
            val bundlePrice = (doc.get("bundlePrice") as? Number)?.toDouble() ?: 0.0
            val isLockedDoc = doc.getBoolean("isLocked")
            val isFreeDoc = doc.getBoolean("isFree") == true || doc.getBoolean("free") == true
            val isUnlocked = (isLockedDoc == false) || isFreeDoc || (price <= 0.0 && diamondPrice <= 0 && bundlePrice <= 0.0)
            val isLocked = !isUnlocked

            val docId = doc.id.trim()
            if (docId.isNotBlank()) folderLockMap[docId.lowercase(java.util.Locale.ROOT)] = isLocked
            val fullPath = (doc.getString("fullPath") ?: doc.getString("folderPath") ?: "").trim()
            if (fullPath.isNotBlank()) folderLockMap[fullPath.lowercase(java.util.Locale.ROOT)] = isLocked
            val name = (doc.getString("name") ?: doc.getString("title") ?: "").trim()
            if (name.isNotBlank()) folderLockMap[name.lowercase(java.util.Locale.ROOT)] = isLocked
        }
        _examFoldersGlobalLockMap.value = folderLockMap
    }

    private fun processTestPricingControlSnapshotInternal(snap: com.google.firebase.firestore.QuerySnapshot) {
        val pricingMap = HashMap<String, com.google.firebase.firestore.DocumentSnapshot>()
        for (doc in snap.documents) {
            val dId = doc.id.trim()
            if (dId.isNotBlank()) {
                pricingMap[dId.lowercase(java.util.Locale.ROOT)] = doc
                pricingMap[dId] = doc
            }
            doc.getString("id")?.trim()?.let {
                if (it.isNotBlank()) {
                    pricingMap[it.lowercase(java.util.Locale.ROOT)] = doc
                    pricingMap[it] = doc
                }
            }
            doc.getString("itemId")?.trim()?.let {
                if (it.isNotBlank()) {
                    pricingMap[it.lowercase(java.util.Locale.ROOT)] = doc
                    pricingMap[it] = doc
                }
            }
            doc.getString("testId")?.trim()?.let {
                if (it.isNotBlank()) {
                    pricingMap[it.lowercase(java.util.Locale.ROOT)] = doc
                    pricingMap[it] = doc
                }
            }
            doc.getString("folderId")?.trim()?.let {
                if (it.isNotBlank()) {
                    pricingMap[it.lowercase(java.util.Locale.ROOT)] = doc
                    pricingMap[it] = doc
                    pricingMap["folder_${it.lowercase(java.util.Locale.ROOT)}"] = doc
                }
            }
            doc.getString("fullPath")?.trim()?.let {
                if (it.isNotBlank()) {
                    pricingMap[it.lowercase(java.util.Locale.ROOT)] = doc
                    val canon = FolderStructureSyncService.canonicalizeFolderPath(it)
                    if (canon.isNotBlank()) pricingMap[canon] = doc
                }
            }
        }
        _testPricingControlMap.value = pricingMap
        FolderStructureSyncService.livePricingControlMap = pricingMap
    }

    private fun processDeletedItemsSnapshotInternal(snap: com.google.firebase.firestore.QuerySnapshot) {
        val deletedIds = HashSet<String>()
        val deletedCanons = HashSet<String>()
        for (doc in snap.documents) {
            val isDeleted = doc.getBoolean("isDeleted") ?: true
            val status = doc.getString("status")?.trim()?.uppercase(java.util.Locale.ROOT) ?: "DELETED"
            if (isDeleted || status == "DELETED" || status == "REJECTED") {
                val dId = doc.id.trim()
                if (dId.isNotBlank()) {
                    deletedIds.add(dId)
                    deletedIds.add(dId.lowercase(java.util.Locale.ROOT))
                }
                doc.getString("id")?.trim()?.let {
                    if (it.isNotBlank()) {
                        deletedIds.add(it)
                        deletedIds.add(it.lowercase(java.util.Locale.ROOT))
                    }
                }
                doc.getString("itemId")?.trim()?.let {
                    if (it.isNotBlank()) {
                        deletedIds.add(it)
                        deletedIds.add(it.lowercase(java.util.Locale.ROOT))
                    }
                }
                doc.getString("testId")?.trim()?.let {
                    if (it.isNotBlank()) {
                        deletedIds.add(it)
                        deletedIds.add(it.lowercase(java.util.Locale.ROOT))
                    }
                }
                doc.getString("submissionId")?.trim()?.let {
                    if (it.isNotBlank()) {
                        deletedIds.add(it)
                        deletedIds.add(it.lowercase(java.util.Locale.ROOT))
                    }
                }
                val title = (doc.getString("title") ?: doc.getString("name") ?: "").trim()
                if (title.isNotBlank()) {
                    val slug = cleanSlug(title)
                    if (slug.isNotBlank() && !FolderStructureSyncService.isGenericLeafOrFormatSlug(slug)) {
                        deletedIds.add(slug)
                        deletedIds.add(title.lowercase(java.util.Locale.ROOT))
                    }
                }
                val rawPaths = listOfNotNull(
                    doc.getString("displayPath"),
                    doc.getString("fullPath"),
                    doc.getString("folderPath")
                )
                for (p in rawPaths) {
                    val canon = FolderStructureSyncService.canonicalizeFolderPath(p)
                    if (canon.isNotBlank()) {
                        deletedCanons.add(canon)
                    }
                }
            }
        }
        _deletedItemsRegistryIds = deletedIds
        _deletedItemsRegistryCanons = deletedCanons
        updateLiveDeletedSets()
    }

    private fun processRecycleBinSnapshotInternal(snap: com.google.firebase.firestore.QuerySnapshot) {
        val deletedIds = HashSet<String>()
        val deletedCanons = HashSet<String>()

        for (doc in snap.documents) {
            val isRestored = doc.getBoolean("isRestored") == true
            if (isRestored) continue

            val docId = doc.id.trim()
            if (docId.isNotBlank()) {
                deletedIds.add(docId)
                deletedIds.add(docId.lowercase(java.util.Locale.ROOT))
            }
            val altId = (doc.getString("id") ?: doc.getString("itemId") ?: doc.getString("testId") ?: "").trim()
            if (altId.isNotBlank()) {
                deletedIds.add(altId)
                deletedIds.add(altId.lowercase(java.util.Locale.ROOT))
            }

            val title = (doc.getString("title") ?: doc.getString("name") ?: "").trim()
            if (title.isNotBlank()) {
                val slug = cleanSlug(title)
                if (slug.isNotBlank() && !FolderStructureSyncService.isGenericLeafOrFormatSlug(slug)) {
                    deletedIds.add(slug)
                    deletedIds.add(title.lowercase(java.util.Locale.ROOT))
                }
            }

            val rawPaths = listOfNotNull(
                doc.getString("displayPath"),
                doc.getString("fullPath"),
                doc.getString("folderPath"),
                doc.getString("originalFirestorePath")
            )
            for (p in rawPaths) {
                val canon = FolderStructureSyncService.canonicalizeFolderPath(p)
                if (canon.isNotBlank()) {
                    deletedCanons.add(canon)
                }
            }

            val childIds = (doc.get("childItemIds") as? List<*>) ?: emptyList<Any>()
            for (c in childIds) {
                val cId = c?.toString()?.trim() ?: ""
                if (cId.isNotBlank()) {
                    deletedIds.add(cId)
                    deletedIds.add(cId.lowercase(java.util.Locale.ROOT))
                }
            }
        }

        _recycleBinDeletedIds = deletedIds
        _recycleBinDeletedCanons = deletedCanons
        updateLiveDeletedSets()
    }

    private val pendingSyncCallbacks = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()

    fun executeOneTimeServerSync(targetTs: Long, reason: String, onComplete: (() -> Unit)? = null) {
        if (onComplete != null) {
            pendingSyncCallbacks.add(onComplete)
        }
        if (isSyncInProgress) {
            android.util.Log.d("AppRepository", "Server sync already in progress, queuing callback ($reason)")
            return
        }
        isSyncInProgress = true
        android.util.Log.d("AppRepository", "Executing ONE-TIME SERVER SYNC (reason=$reason, ts=$targetTs)")

        repoScope.launch(Dispatchers.IO) {
            try {
                // 1. Fetch app_directory
                try {
                    val appDirSnap = com.google.android.gms.tasks.Tasks.await(
                        db.collection("app_directory").get(com.google.firebase.firestore.Source.SERVER)
                    )
                    if (appDirSnap != null) processAppDirectorySnapshotInternal(appDirSnap)
                } catch (e: Exception) {
                    android.util.Log.w("AppRepository", "Error fetching app_directory: ${e.message}")
                }

                // 2. Fetch settings/makerx_folder_registry
                try {
                    val settingsSnap = com.google.android.gms.tasks.Tasks.await(
                        db.collection("settings").document("makerx_folder_registry").get(com.google.firebase.firestore.Source.SERVER)
                    )
                    if (settingsSnap != null && settingsSnap.exists()) processSettingsRegistryDocInternal(settingsSnap)
                } catch (e: Exception) {
                    android.util.Log.w("AppRepository", "Error fetching settings registry: ${e.message}")
                }

                // 3. Fetch folders mirror collection
                try {
                    val foldersSnap = com.google.android.gms.tasks.Tasks.await(
                        db.collection("folders").get(com.google.firebase.firestore.Source.SERVER)
                    )
                    if (foldersSnap != null) processFoldersSnapshotInternal(foldersSnap)
                } catch (e: Exception) {
                    android.util.Log.w("AppRepository", "Error fetching folders: ${e.message}")
                }

                // 4. Fetch publicly approved tests from 'tests' collection only
                val allTestDocs = mutableListOf<com.google.firebase.firestore.DocumentSnapshot>()
                try {
                    val testsSnap = com.google.android.gms.tasks.Tasks.await(
                        db.collection("tests").get(com.google.firebase.firestore.Source.SERVER)
                    )
                    if (testsSnap != null) {
                        val approvedDocs = testsSnap.documents.filter { FolderStructureSyncService.isDocApproved(it) }
                        allTestDocs.addAll(approvedDocs)
                        processTestsForFoldersInternal(testsSnap)
                    }
                } catch (e: Exception) {
                    android.util.Log.w("AppRepository", "Error fetching tests: ${e.message}")
                }

                FolderStructureSyncService.inMemoryTestDocs = allTestDocs
                val parsedItems = mutableListOf<com.example.ui.screens.TestItem>()
                for (doc in allTestDocs) {
                    if (FolderStructureSyncService.isDocApproved(doc)) {
                        FolderStructureSyncService.parseFirestoreTestItem(doc, "", "")?.let {
                            parsedItems.add(it)
                        }
                    }
                }
                val deduplicatedApprovedTests = FolderStructureSyncService.deduplicateTests(parsedItems)
                FolderStructureSyncService.updateCachedTests(deduplicatedApprovedTests)

                // 5. Fetch exam_folders, test_series, batches
                try {
                    val examFoldersSnap = com.google.android.gms.tasks.Tasks.await(
                        db.collection("exam_folders").get(com.google.firebase.firestore.Source.SERVER)
                    )
                    if (examFoldersSnap != null) processExamFoldersSnapshotInternal(examFoldersSnap)
                } catch (e: Exception) {
                    android.util.Log.w("AppRepository", "Error fetching exam_folders: ${e.message}")
                }

                try {
                    val testSeriesSnap = com.google.android.gms.tasks.Tasks.await(
                        db.collection("test_series").get(com.google.firebase.firestore.Source.SERVER)
                    )
                    if (testSeriesSnap != null) processExamFoldersSnapshotInternal(testSeriesSnap)
                } catch (e: Exception) {
                    android.util.Log.w("AppRepository", "Error fetching test_series: ${e.message}")
                }

                try {
                    val batchesSnap = com.google.android.gms.tasks.Tasks.await(
                        db.collection("batches").get(com.google.firebase.firestore.Source.SERVER)
                    )
                    if (batchesSnap != null) processExamFoldersSnapshotInternal(batchesSnap)
                } catch (e: Exception) {
                    android.util.Log.w("AppRepository", "Error fetching batches: ${e.message}")
                }

                // 6. Dedicated Pricing Control: test_pricing_control
                try {
                    val pricingSnap = com.google.android.gms.tasks.Tasks.await(
                        db.collection("test_pricing_control").get(com.google.firebase.firestore.Source.SERVER)
                    )
                    if (pricingSnap != null) processTestPricingControlSnapshotInternal(pricingSnap)
                } catch (e: Exception) {
                    android.util.Log.w("AppRepository", "Error fetching test_pricing_control: ${e.message}")
                }

                // 7. Deleted Items Registry: deleted_items_registry
                try {
                    val deletedSnap = com.google.android.gms.tasks.Tasks.await(
                        db.collection("deleted_items_registry").get(com.google.firebase.firestore.Source.SERVER)
                    )
                    if (deletedSnap != null) processDeletedItemsSnapshotInternal(deletedSnap)
                } catch (e: Exception) {
                    android.util.Log.w("AppRepository", "Error fetching deleted_items_registry: ${e.message}")
                }

                // 7b. Recycle Bin: recycle_bin
                try {
                    val rbSnap = com.google.android.gms.tasks.Tasks.await(
                        db.collection("recycle_bin").get(com.google.firebase.firestore.Source.SERVER)
                    )
                    if (rbSnap != null) processRecycleBinSnapshotInternal(rbSnap)
                } catch (e: Exception) {
                    android.util.Log.w("AppRepository", "Error fetching recycle_bin: ${e.message}")
                }

                // 8. Categories collection
                try {
                    val catSnap = com.google.android.gms.tasks.Tasks.await(
                        db.collection("categories").get(com.google.firebase.firestore.Source.SERVER)
                    )
                    if (catSnap != null) processCategoriesSnapshotInternal(catSnap)
                } catch (e: Exception) {
                    android.util.Log.w("AppRepository", "Error fetching categories: ${e.message}")
                }

                // Finalize and save timestamp & catalog metadata bundle in encrypted storage
                initialStartupSyncGateOpen = true
                combineAndEmitFileSystem()
                LocalEncryptedCacheManager.saveLastSyncTimestamp(targetTs, reason)
                try {
                    val pricingMap = HashMap<String, LocalEncryptedCacheManager.CachedPricing>()
                    _testPricingControlMap.value.forEach { (k, doc) ->
                        val price = extractSafePrice(doc).toDouble()
                        val diamondPrice = extractSafeDiamondPrice(doc).toLong()
                        val isLocked = extractSafeBoolean(doc, "isLocked", "locked", "isPaid", "paid") ?: (price > 0.0 || diamondPrice > 0L)
                        val pMode = (doc.getString("paymentMode") ?: if (isLocked) "BOTH" else "FREE").uppercase()
                        val isDemo = extractSafeBoolean(doc, "isDemo", "isFreeDemo", "freeDemo", "demo") ?: false
                        val bundlePrice = extractSafeBundlePrice(doc, price.toInt()).toDouble()
                        val bundleDiamondPrice = extractSafeBundleDiamondPrice(doc, diamondPrice.toInt()).toLong()
                        pricingMap[k] = LocalEncryptedCacheManager.CachedPricing(
                            id = k,
                            isLocked = isLocked,
                            paymentMode = pMode,
                            price = price,
                            diamondPrice = diamondPrice,
                            isDemo = isDemo,
                            bundlePrice = bundlePrice,
                            bundleDiamondPrice = bundleDiamondPrice
                        )
                    }
                    val bundle = LocalEncryptedCacheManager.AppCacheBundle(
                        lastSyncTimestamp = targetTs,
                        lastSyncLocalMillis = System.currentTimeMillis(),
                        fileSystemNodes = _fileSystemNodes.value,
                        approvedTests = FolderStructureSyncService.cachedApprovedTestItems.value,
                        deletedItems = _deletedItemsRegistrySet.value,
                        pricingMap = pricingMap,
                        examFoldersLockMap = _examFoldersGlobalLockMap.value
                    )
                    LocalEncryptedCacheManager.saveCacheBundle(bundle)
                } catch (_: Throwable) {}
                android.util.Log.d("AppRepository", "One-time server sync COMPLETED successfully. Encrypted vault updated with timestamp=$targetTs")
            } catch (e: Exception) {
                android.util.Log.e("AppRepository", "Error in executeOneTimeServerSync: ${e.message}", e)
            } finally {
                isSyncInProgress = false
                val callbacksToRun = ArrayList(pendingSyncCallbacks)
                pendingSyncCallbacks.clear()
                try {
                    repoScope.launch(Dispatchers.Main) {
                        callbacksToRun.forEach { cb ->
                            try { cb.invoke() } catch (_: Exception) {}
                        }
                    }
                } catch (_: Exception) {}
            }
        }
    }

    fun forceSyncAllDataFromServer(onComplete: (() -> Unit)? = null) {
        isSyncInProgress = false
        val now = System.currentTimeMillis()
        executeOneTimeServerSync(now, "manual_user_force_sync", onComplete)
    }

    fun forceServerSync(onComplete: (() -> Unit)? = null) {
        forceSyncAllDataFromServer(onComplete)
    }

    fun startListeningToFileSystem() {
        if (hasStartedListeningToFileSystem) return
        hasStartedListeningToFileSystem = true

        if (LocalEncryptedCacheManager.getLastSyncTimestamp() == 0L || startupCachedBundle == null) {
            executeOneTimeServerSync(System.currentTimeMillis(), "initial_empty_cache_sync")
        }

        // Proactively start listening to primary category exam subcollections in parallel right at startup
        for (defaultCatId in listOf("govt_exams", "subject_study", "subject_wise")) {
            pendingInitialCategoryExamIds.add(defaultCatId)
            try {
                attachCategoryExamsCollectionListener(defaultCatId)
            } catch (_: Exception) {
                pendingInitialCategoryExamIds.remove(defaultCatId)
            }
        }

        // Testbook-Style Instant 0ms Cache Startup: Emit local encrypted cache bundle immediately
        startupCachedBundle?.let { bundle ->
            if (bundle.fileSystemNodes.isNotEmpty()) {
                _fileSystemNodes.value = bundle.fileSystemNodes
                if (FolderStructureSyncService.cachedApprovedTestItems.value.isEmpty()) {
                    FolderStructureSyncService.updateCachedTests(bundle.approvedTests)
                }
                updateActiveExamCategories(bundle.fileSystemNodes, _selectedGoalCategory.value)
                updateActiveSubjectCategories(bundle.fileSystemNodes)
            }
        }
        _isHomeCatalogReady.value = true

        // Safety fallback timer: open the startup sync gate after 250ms instead of 1800ms freeze
        repoScope.launch(Dispatchers.Default) {
            kotlinx.coroutines.delay(250L)
            pendingInitialCategoryExamIds.clear()
            if (!initialStartupSyncGateOpen) {
                initialStartupSyncGateOpen = true
                rebuildInMemoryTestsAndEmit()
            }
        }

        try {
            // 1. Live listener to `tests` collection ONLY (students never stream `admin_submissions`)
            try {
                db.collection("tests").addSnapshotListener { snap, err ->
                    hasInitialTestsSnapshot = true
                    if (err == null && snap != null) {
                        repoScope.launch(Dispatchers.Default) {
                            liveTestsCollectionDocs = snap.documents.filter { FolderStructureSyncService.isDocApproved(it) }
                            rebuildInMemoryTestsAndEmit()
                        }
                    }
                }
            } catch (e: Exception) {
                hasInitialTestsSnapshot = true
                android.util.Log.w("AppRepository", "Error listening to tests: ${e.message}")
            }

            // 3. Live listener to `app_directory` for instant folder structure & folder price updates (processed on background thread)
            try {
                db.collection("app_directory").addSnapshotListener { snap, err ->
                    hasInitialAppDirSnapshot = true
                    if (err == null && snap != null) {
                        repoScope.launch(Dispatchers.Default) {
                            processAppDirectorySnapshotInternal(snap)
                            combineAndEmitFileSystem()
                        }
                    }
                }
            } catch (e: Exception) {
                hasInitialAppDirSnapshot = true
                android.util.Log.w("AppRepository", "Error listening to app_directory: ${e.message}")
            }

            // 4. Live listener to `folders` mirror collection (processed on background thread)
            try {
                db.collection("folders").addSnapshotListener { snap, err ->
                    hasInitialFoldersSnapshot = true
                    if (err == null && snap != null) {
                        repoScope.launch(Dispatchers.Default) {
                            processFoldersSnapshotInternal(snap)
                            combineAndEmitFileSystem()
                        }
                    }
                }
            } catch (e: Exception) {
                hasInitialFoldersSnapshot = true
                android.util.Log.w("AppRepository", "Error listening to folders: ${e.message}")
            }

            // 5. Live listener to `settings/makerx_folder_registry` (processed on background thread)
            try {
                db.collection("settings").document("makerx_folder_registry").addSnapshotListener { snap, err ->
                    if (err == null && snap != null && snap.exists()) {
                        repoScope.launch(Dispatchers.Default) {
                            processSettingsRegistryDocInternal(snap)
                            combineAndEmitFileSystem()
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("AppRepository", "Error listening to makerx_folder_registry: ${e.message}")
            }

            // 5a. Live listeners to `exam_folders`, `test_series`, `batches` so new folders from Mekar-X appear immediately without app restart
            for (colName in listOf("exam_folders", "test_series", "batches")) {
                try {
                    db.collection(colName).addSnapshotListener { snap, err ->
                        if (err == null && snap != null) {
                            repoScope.launch(Dispatchers.Default) {
                                processExamFoldersSnapshotInternal(snap)
                                combineAndEmitFileSystem()
                            }
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.w("AppRepository", "Error listening to $colName: ${e.message}")
                }
            }

            // 5b. Live listener to `categories` collection and its exam/subfolder hierarchy (processed on background thread)
            try {
                db.collection("categories").addSnapshotListener { snap, err ->
                    if (err == null && snap != null) {
                        repoScope.launch(Dispatchers.Default) {
                            processCategoriesSnapshotInternal(snap)
                            val activeCatIds = snap.documents.map { it.id }.toSet()
                            pendingInitialCategoryExamIds.retainAll(activeCatIds)
                            for (catDoc in snap.documents) {
                                if (!liveCategoryExamsMap.containsKey(catDoc.id)) {
                                    pendingInitialCategoryExamIds.add(catDoc.id)
                                }
                                attachCategoryExamsCollectionListener(catDoc.id)
                            }
                            hasInitialCategoriesSnapshot = true
                            combineAndEmitFileSystem()
                        }
                    } else {
                        pendingInitialCategoryExamIds.clear()
                        hasInitialCategoriesSnapshot = true
                    }
                }
            } catch (e: Exception) {
                pendingInitialCategoryExamIds.clear()
                hasInitialCategoriesSnapshot = true
                android.util.Log.w("AppRepository", "Error listening to categories: ${e.message}")
            }

            // 6. Attach real-time listener to `test_pricing_control` for instant Paid/Free & Diamond/Rupee price overrides (processed on background thread)
            try {
                db.collection("test_pricing_control").addSnapshotListener { snap, err ->
                    if (err == null && snap != null) {
                        repoScope.launch(Dispatchers.Default) {
                            processTestPricingControlSnapshotInternal(snap)
                            rebuildInMemoryTestsAndEmit()
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("AppRepository", "Error listening to test_pricing_control: ${e.message}")
            }

            // 7. Attach real-time listener to `deleted_items_registry` for instant hiding of deleted tests/folders (processed on background thread)
            try {
                db.collection("deleted_items_registry").addSnapshotListener { snap, err ->
                    if (err == null && snap != null) {
                        repoScope.launch(Dispatchers.Default) {
                            processDeletedItemsSnapshotInternal(snap)
                            rebuildInMemoryTestsAndEmit()
                            combineAndEmitFileSystem()
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("AppRepository", "Error listening to deleted_items_registry: ${e.message}")
            }

            // 7b. Attach real-time listener to `recycle_bin` for instant hiding / restoring of soft-deleted items (processed on background thread)
            try {
                db.collection("recycle_bin").addSnapshotListener { snap, err ->
                    if (err == null && snap != null) {
                        repoScope.launch(Dispatchers.Default) {
                            processRecycleBinSnapshotInternal(snap)
                            rebuildInMemoryTestsAndEmit()
                            combineAndEmitFileSystem()
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("AppRepository", "Error listening to recycle_bin: ${e.message}")
            }

            // 8. Also listen to `admin_sync_registry/live_sync_signal` for broadcast sync triggers
            try {
                val syncSignalDocRef = db.collection("admin_sync_registry").document("live_sync_signal")
                syncSignalDocRef.addSnapshotListener { signalSnap, err ->
                    try {
                        if (err == null && signalSnap != null && signalSnap.exists()) {
                            val ts = signalSnap.getSafeTimestamp("timestamp")
                            val millis = signalSnap.getSafeTimestamp("millis")
                            val lastSyncMillis = signalSnap.getSafeTimestamp("lastSyncMillis")
                            val updatedTs = maxOf(ts, maxOf(millis, lastSyncMillis))
                            val action = signalSnap.getString("lastAction") ?: "admin_broadcast"
                            val lastSynced = LocalEncryptedCacheManager.getLastSyncTimestamp()
                            if (updatedTs > lastSynced || (updatedTs > 0L && lastSynced == 0L)) {
                                executeOneTimeServerSync(updatedTs, action)
                            }
                        }
                    } catch (t: Throwable) {
                        android.util.Log.w("AppRepository", "live_sync_signal event notice: ${t.message}")
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("AppRepository", "Error listening to live_sync_signal: ${e.message}")
            }

            // 9. Also listen to `settings/sync_metadata` for metadata sync triggers
            try {
                val syncMetaDocRef = db.collection("settings").document("sync_metadata")
                syncMetaDocRef.addSnapshotListener { metaSnap, err ->
                    try {
                        if (err == null && metaSnap != null && metaSnap.exists()) {
                            val ts = metaSnap.getSafeTimestamp("lastSyncTimestamp")
                            val millis = metaSnap.getSafeTimestamp("lastSyncMillis")
                            val updatedTs = maxOf(ts, millis)
                            val action = metaSnap.getString("action") ?: "metadata_change"
                            val lastSynced = LocalEncryptedCacheManager.getLastSyncTimestamp()
                            if (updatedTs > lastSynced || (updatedTs > 0L && lastSynced == 0L)) {
                                executeOneTimeServerSync(updatedTs, action)
                            }
                        }
                    } catch (t: Throwable) {
                        android.util.Log.w("AppRepository", "sync_metadata event notice: ${t.message}")
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("AppRepository", "Error listening to sync_metadata: ${e.message}")
            }
        } catch (e: Exception) {
            android.util.Log.w("AppRepository", "startListeningToFileSystem error: ${e.message}")
        }
    }

    /**
     * Realtime listener to Firestore 'app_directory' to dynamically populate exams.
     */
    fun startListeningToExamsAndSubjects() {
        // Handled by startListeningToFileSystem() reading from 'app_directory'
    }

    private var friendRequestsListenerReg: com.google.firebase.firestore.ListenerRegistration? = null
    private var firestoreUsersListenerReg: com.google.firebase.firestore.ListenerRegistration? = null
    private var cachedFirestoreUserDocs: List<com.google.firebase.firestore.DocumentSnapshot> = emptyList()
    private var cachedFriendRequestDocs: List<com.google.firebase.firestore.DocumentSnapshot> = emptyList()
    private var cachedDirectChatIds: Set<String> = emptySet()
    private val notifiedFriendRequestEvents = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private var isFirstFriendRequestsSnapshot = true

    private fun rebuildDirectChatUsersFromSnapshots() {
        repoScope.launch(Dispatchers.Default) {
            try {
                val currentUid = getEffectiveUserId()
                val savedRequests = loadSavedChatRequests(currentUid)
                val existingUsersById = _directChatUsers.value.associateBy { it.id }

                // Map of otherUserId -> Triple(ChatRequestStatus, note, timestamp)
                val reqMap = mutableMapOf<String, Triple<ChatRequestStatus, String?, Long>>()

                // Any user with whom we already have a direct_chats room is a connected friend
                for (chatDocId in cachedDirectChatIds) {
                    val parts = chatDocId.split("_")
                    if (parts.size == 2) {
                        val otherId = when {
                            parts[0] == currentUid -> parts[1]
                            parts[1] == currentUid -> parts[0]
                            else -> null
                        }
                        if (!otherId.isNullOrBlank() && otherId != currentUid) {
                            reqMap[otherId] = Triple(ChatRequestStatus.ACCEPTED, null, 0L)
                        }
                    }
                }

                for (doc in cachedFriendRequestDocs) {
                    try {
                        val fromUid = (doc.getSafeString("fromUid") ?: "").trim()
                        val toUid = (doc.getSafeString("toUid") ?: "").trim()
                        val fromName = (doc.getSafeString("fromName") ?: "").trim()
                        val statusStr = (doc.getSafeString("status") ?: "PENDING").trim().uppercase()
                        val note = doc.getSafeString("note")
                        val ts = doc.getSafeTimestampMillis("timestamp", "acceptedAt", "createdAt")

                        if (fromUid.isBlank() || toUid.isBlank() || fromUid == toUid) continue

                        if (fromUid == currentUid) {
                            val newStatus = if (statusStr == "ACCEPTED") ChatRequestStatus.ACCEPTED else ChatRequestStatus.PENDING_OUTGOING
                            persistChatRequestStatus(toUid, newStatus)

                            val prev = reqMap[toUid]
                            if (prev == null || newStatus == ChatRequestStatus.ACCEPTED || (prev.first != ChatRequestStatus.ACCEPTED && ts >= prev.third)) {
                                reqMap[toUid] = Triple(newStatus, note, ts)
                            }

                            val acceptEventKey = "accepted_${doc.id}_$currentUid"
                            if (isFirstFriendRequestsSnapshot) {
                                if (statusStr == "ACCEPTED") {
                                    notifiedFriendRequestEvents.add(acceptEventKey)
                                }
                            } else if (statusStr == "ACCEPTED" && notifiedFriendRequestEvents.add(acceptEventKey)) {
                                if (_chatNotificationsEnabled.value && !isUserInDoNotDisturbTestMode()) {
                                    val accepterName = doc.getSafeString("acceptedByName")?.takeIf { it.isNotBlank() }
                                        ?: cachedFirestoreUserDocs.find { it.id == toUid }?.getSafeString("name")
                                        ?: existingUsersById[toUid]?.name
                                        ?: "Your friend"
                                    NotificationHelper.sendNotification(
                                        context = context,
                                        title = "🎉 Request Accepted!",
                                        message = "$accepterName accepted your friend request! You can now chat."
                                    )
                                }
                            }
                        } else if (toUid == currentUid) {
                            val prev = reqMap[fromUid]
                            val newStatus = if (statusStr == "ACCEPTED") ChatRequestStatus.ACCEPTED else ChatRequestStatus.PENDING_INCOMING
                            if (newStatus == ChatRequestStatus.ACCEPTED) {
                                persistChatRequestStatus(fromUid, ChatRequestStatus.ACCEPTED)
                                reqMap[fromUid] = Triple(ChatRequestStatus.ACCEPTED, note, ts)
                            } else if (prev == null || (prev.first != ChatRequestStatus.ACCEPTED && prev.first != ChatRequestStatus.PENDING_OUTGOING)) {
                                reqMap[fromUid] = Triple(ChatRequestStatus.PENDING_INCOMING, note, ts)
                            }

                            val incomingEventKey = "incoming_${doc.id}_$currentUid"
                            if (isFirstFriendRequestsSnapshot) {
                                notifiedFriendRequestEvents.add(incomingEventKey)
                            } else if (statusStr == "PENDING" && notifiedFriendRequestEvents.add(incomingEventKey)) {
                                if (_chatNotificationsEnabled.value && !isUserInDoNotDisturbTestMode() && !isUserBlocked(fromUid)) {
                                    val senderDisplay = fromName.ifBlank {
                                        cachedFirestoreUserDocs.find { it.id == fromUid }?.getSafeString("name") ?: "A student"
                                    }
                                    NotificationHelper.sendNotification(
                                        context = context,
                                        title = "👋 New Friend Request",
                                        message = "$senderDisplay sent you a friend request!"
                                    )
                                }
                            }
                        }
                    } catch (e: Exception) {
                        android.util.Log.w("AppRepository", "Error parsing friend_request doc ${doc.id}: ${e.message}")
                    }
                }

                if (cachedFriendRequestDocs.isNotEmpty()) {
                    isFirstFriendRequestsSnapshot = false
                }

                val avatarColors = listOf(0xFF0284C7, 0xFF7C3AED, 0xFFDB2777, 0xFFD97706, 0xFF059669, 0xFF2563EB, 0xFFC026D3)
                val myLocalBlockedSet = prefs.getStringSet("chat_blocked_v2_$currentUid", emptySet()) ?: emptySet()
                val myLocalDeletedSet = prefs.getStringSet("chat_deleted_friends_v2_$currentUid", emptySet()) ?: emptySet()
                val nowMs = System.currentTimeMillis()
                val allParsedById = mutableMapOf<String, DirectChatUser>()

                val firestoreUsers = cachedFirestoreUserDocs.mapNotNull { doc ->
                    try {
                        val uid = doc.id
                        if (uid.isBlank() || uid == currentUid) return@mapNotNull null

                        val name = doc.getSafeString("name", "displayName") ?: "Aspirant"
                        val emailPrefix = doc.getSafeString("email")?.substringBefore("@")
                        val rawHandle = doc.getSafeString("handle") ?: ("@" + (emailPrefix ?: uid.take(6)))
                        val handle = if (rawHandle.startsWith("@")) rawHandle else "@$rawHandle"
                        val docPhone = doc.getSafeString("phone", "phoneNumber") ?: ""

                        val targetExam = doc.getSafeString("targetExam", "goal") ?: "Competitive Exams"
                        val bio = doc.getSafeString("bio")?.takeIf { it.isNotBlank() } ?: "Studying hard for my dream goal 🚀"

                        // Safe Online check: never throws regardless of Firestore field types
                        val rawIsOnline = try {
                            when (val v = doc.get("isOnline")) {
                                is Boolean -> v
                                is String -> v.equals("true", ignoreCase = true)
                                else -> false
                            }
                        } catch (_: Exception) { false }

                        val lastSeenMs = doc.getSafeTimestampMillis("lastSeenAt", "updatedAt", "lastActive")
                        val isOnline = rawIsOnline && lastSeenMs > 0L && (nowMs - lastSeenMs) <= 3 * 60 * 1000L

                        val liveReq = reqMap[uid]
                        val savedStatus = savedRequests[uid]
                        val hasExistingMessages = !_directMessages.value[uid].isNullOrEmpty()
                        val status = when {
                            liveReq != null -> liveReq.first
                            hasExistingMessages -> ChatRequestStatus.ACCEPTED
                            savedStatus == ChatRequestStatus.ACCEPTED ||
                                savedStatus == ChatRequestStatus.PENDING_OUTGOING ||
                                savedStatus == ChatRequestStatus.PENDING_INCOMING -> savedStatus
                            else -> ChatRequestStatus.NONE
                        }
                        val reqNote = liveReq?.second ?: existingUsersById[uid]?.requestMessage

                        val assignedColor = avatarColors[Math.abs(uid.hashCode()) % avatarColors.size]
                        val lastSeenText = if (isOnline) {
                            "online"
                        } else if (lastSeenMs > 0L) {
                            val timeStr = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(lastSeenMs))
                            val todayDay = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(nowMs))
                            val seenDay = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(lastSeenMs))
                            val diffHours = (nowMs - lastSeenMs) / (3600_000L)
                            if (todayDay == seenDay) {
                                "last seen today at $timeStr"
                            } else if (diffHours < 48) {
                                "last seen yesterday at $timeStr"
                            } else {
                                val dateStr = SimpleDateFormat("dd MMM", Locale.ENGLISH).format(Date(lastSeenMs))
                                "last seen $dateStr at $timeStr"
                            }
                        } else {
                            "offline"
                        }

                        val seqDigit = uid.toIntOrNull()
                            ?: doc.getSafeLong("userDigit")?.toInt()?.takeIf { it in 1..999999 }
                            ?: 1

                        val charId = doc.getSafeLong("userCharId")?.toInt() ?: 0
                        val poseIndex = doc.getSafeLong("userPoseIndex")?.toInt() ?: 0
                        val bgTheme = doc.getSafeLong("bgThemeIndex", "userBgThemeIndex")?.toInt() ?: 1
                        val avatarBg = doc.getSafeLong("profileBgColor", "avatarBgColor") ?: assignedColor
                        val streakVal = doc.getSafeLong("streak")?.toInt() ?: 0
                        val coinsVal = doc.getSafeLong("diamonds", "coins")?.toInt() ?: 0
                        val pUrl = doc.getSafeString("photoUrl", "avatarUrl") ?: ""
                        val jYear = doc.getSafeString("joinedDate")?.takeLast(4) ?: doc.getSafeString("joinYear") ?: "2024"
                        val cropMode = doc.getSafeString("avatarCropMode") ?: "full"

                        val prevUser = existingUsersById[uid]
                        val defaultLastMsg = when (status) {
                            ChatRequestStatus.ACCEPTED -> prevUser?.lastMessage?.takeIf {
                                it.isNotBlank() && it != "Registered Student"
                            } ?: "Connected on AceYourExam"
                            ChatRequestStatus.PENDING_OUTGOING -> reqNote?.let { "Request sent: $it" } ?: "Request sent"
                            ChatRequestStatus.PENDING_INCOMING -> reqNote ?: "Sent you a friend request"
                            else -> "Registered Student"
                        }

                        val mappedUser = DirectChatUser(
                            id = uid,
                            name = name,
                            username = handle,
                            targetExam = targetExam,
                            bio = bio,
                            avatarColor = assignedColor,
                            lastMessage = defaultLastMsg,
                            lastMessageTime = prevUser?.lastMessageTime ?: "Recently",
                            unreadCount = prevUser?.unreadCount ?: 0,
                            requestStatus = status,
                            isOnline = isOnline,
                            lastSeen = lastSeenText,
                            requestMessage = reqNote,
                            userDigit = seqDigit,
                            joinYear = jYear,
                            streak = streakVal,
                            coins = coinsVal,
                            userCharId = charId,
                            userPoseIndex = poseIndex,
                            avatarBgColor = avatarBg,
                            photoUrl = pUrl,
                            bgThemeIndex = bgTheme,
                            avatarCropMode = cropMode,
                            phone = docPhone
                        )
                        allParsedById[uid] = mappedUser
                        saveKnownUserMetadata(mappedUser, currentUid)

                        if (uid in myLocalBlockedSet || uid in myLocalDeletedSet) {
                            return@mapNotNull null
                        }
                        mappedUser
                    } catch (e: Exception) {
                        android.util.Log.w("AppRepository", "Error mapping user doc ${doc.id}: ${e.message}")
                        null
                    }
                }

                refreshBlockedAndDeletedLists(currentUid, allParsedById)

                _directChatUsers.value = firestoreUsers
                    .distinctBy { it.id }
                    .sortedWith(
                        compareBy<DirectChatUser> {
                            when (it.requestStatus) {
                                ChatRequestStatus.PENDING_INCOMING -> 0
                                ChatRequestStatus.ACCEPTED -> 1
                                ChatRequestStatus.PENDING_OUTGOING -> 2
                                else -> 3
                            }
                        }.thenBy { it.userDigit }
                    )
            } catch (e: Exception) {
                android.util.Log.w("AppRepository", "rebuildDirectChatUsersFromSnapshots error: ${e.message}")
            }
        }
    }

    /**
     * Realtime listener to Firestore 'users', 'friend_requests', and 'direct_chats' collections.
     */
    fun startListeningToFirestoreUsers() {
        if (!com.example.ui.screens.IS_CHAT_SYSTEM_ENABLED) return
        try {
            val db = this.db
            friendRequestsListenerReg?.remove()
            firestoreUsersListenerReg?.remove()

            friendRequestsListenerReg = db.collection("friend_requests")
                .addSnapshotListener { reqSnap, reqErr ->
                    if (reqErr == null && reqSnap != null) {
                        cachedFriendRequestDocs = reqSnap.documents
                        rebuildDirectChatUsersFromSnapshots()
                    }
                }

            firestoreUsersListenerReg = db.collection("users")
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) return@addSnapshotListener
                    cachedFirestoreUserDocs = snapshot.documents
                    rebuildDirectChatUsersFromSnapshots()
                }

            db.collection("direct_chats")
                .get()
                .addOnSuccessListener { snap ->
                    if (snap != null) {
                        cachedDirectChatIds = snap.documents.map { it.id }.toSet()
                        rebuildDirectChatUsersFromSnapshots()
                    }
                }
        } catch (e: Exception) {
            // Firebase offline
        }
    }

    // Telegram Study Groups & Official Channels
    private val _telegramGroups = MutableStateFlow<List<TelegramGroup>>(
        listOf(
            TelegramGroup(
                id = "group_ssc",
                name = "SSC CGL & CHSL Warriors",
                username = "@ssc_aspirants_aye",
                description = "Daily SSC Tier-1 & Tier-2 mock discussions, arithmetic tricks & GA capsules.",
                membersCount = 1,
                onlineCount = 1,
                avatarColor = 0xFF0F4739,
                lastMessage = "Welcome to SSC Discussion Channel!",
                lastMessageSender = "Admin",
                lastMessageTime = "Active",
                unreadCount = 0,
                isOfficialChannel = true,
                category = "SSC"
            ),
            TelegramGroup(
                id = "group_upsc",
                name = "UPSC CSE GS & CSAT Hub",
                username = "@upsc_hub_aye",
                description = "Daily answer writing, Yojana/Kurukshetra summaries & Prelims test series.",
                membersCount = 1,
                onlineCount = 1,
                avatarColor = 0xFF4F46E5,
                lastMessage = "Welcome to UPSC Discussion Channel!",
                lastMessageSender = "Admin",
                lastMessageTime = "Active",
                unreadCount = 0,
                isOfficialChannel = true,
                category = "UPSC"
            ),
            TelegramGroup(
                id = "group_railway",
                name = "RRB NTPC & Group D Circle",
                username = "@rrb_railway_aye",
                description = "General Science, Reasoning drills & previous year questions discussion.",
                membersCount = 1,
                onlineCount = 1,
                avatarColor = 0xFFE11D48,
                lastMessage = "Welcome to RRB Railway Group!",
                lastMessageSender = "Admin",
                lastMessageTime = "Active",
                unreadCount = 0,
                category = "Railway"
            ),
            TelegramGroup(
                id = "group_psssb",
                name = "PSSSB Punjab Exams Official",
                username = "@psssb_official_aye",
                description = "Official announcements, Punjab GK, Punjabi Grammar & syllabus updates.",
                membersCount = 1,
                onlineCount = 1,
                avatarColor = 0xFFD97706,
                lastMessage = "Welcome to PSSSB Group!",
                lastMessageSender = "Admin",
                lastMessageTime = "Active",
                unreadCount = 0,
                isOfficialChannel = true,
                category = "PSSSB"
            ),
            TelegramGroup(
                id = "group_bank",
                name = "Banking & IBPS PO Circle",
                username = "@banking_circle_aye",
                description = "DI sets, Puzzles, Banking Awareness & English Cloze test practice.",
                membersCount = 1,
                onlineCount = 1,
                avatarColor = 0xFF0D9488,
                lastMessage = "Welcome to Banking Discussion Group!",
                lastMessageSender = "Admin",
                lastMessageTime = "Active",
                unreadCount = 0,
                category = "Banking"
            ),
            TelegramGroup(
                id = "group_defence",
                name = "NDA & CDS Cadets Circle",
                username = "@defence_cadets_aye",
                description = "Math shortcuts, English comprehension & SSB interview preparation.",
                membersCount = 1,
                onlineCount = 1,
                avatarColor = 0xFF16A34A,
                lastMessage = "Welcome to Defence Cadets Group!",
                lastMessageSender = "Admin",
                lastMessageTime = "Active",
                unreadCount = 0,
                category = "Defence"
            )
        )
    )
    val telegramGroups: StateFlow<List<TelegramGroup>> = _telegramGroups.asStateFlow()

    // Group Messages Map per group ID - real-time empty by default, loaded from Firestore
    private val _groupMessages = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
    val groupMessages: StateFlow<Map<String, List<ChatMessage>>> = _groupMessages.asStateFlow()

    private val _liveExamCategories = MutableStateFlow<List<ExamCategory>>(emptyList())
    val examCategoriesFlow: StateFlow<List<ExamCategory>> = _liveExamCategories.asStateFlow()

    private val _liveSubjectCategories = MutableStateFlow<List<SubjectCategory>>(emptyList())
    val subjectCategoriesFlow: StateFlow<List<SubjectCategory>> = _liveSubjectCategories.asStateFlow()

    private val _liveAllGovernmentExams = MutableStateFlow<List<ExamCategory>>(emptyList())
    val allGovernmentExamsFlow: StateFlow<List<ExamCategory>> = _liveAllGovernmentExams.asStateFlow()

    // Dynamic Competitive Exams list strictly from Firebase
    val examCategories: List<ExamCategory>
        get() = _liveExamCategories.value

    // Dynamic list of all government exams strictly from Firebase
    val allGovernmentExams: List<ExamCategory>
        get() = _liveAllGovernmentExams.value.ifEmpty { _liveExamCategories.value }

    // Dynamic Subject Categories strictly from Firebase
    val subjectCategories: List<SubjectCategory>
        get() = _liveSubjectCategories.value

    // Daily Study Target in minutes (default 60 minutes)
    private val _dailyStudyTargetMinutes = MutableStateFlow(prefs.getInt("daily_study_target_minutes", 60))
    val dailyStudyTargetMinutes: StateFlow<Int> = _dailyStudyTargetMinutes.asStateFlow()

    // Dynamic AdminX Study Timer Reward Configuration (Diamonds per 60 mins & per-target custom tiers)
    private val _studyRewardDiamondsPerHour = MutableStateFlow(prefs.getInt("adminx_study_diamonds_per_hour", 50))
    val studyRewardDiamondsPerHour: StateFlow<Int> = _studyRewardDiamondsPerHour.asStateFlow()

    private val _customTargetRewardMap = MutableStateFlow<Map<Int, Int>>(emptyMap())
    val customTargetRewardMap: StateFlow<Map<Int, Int>> = _customTargetRewardMap.asStateFlow()

    fun calculateDailyTargetDiamondReward(targetMinutes: Int): Int {
        val safeTarget = targetMinutes.coerceIn(1, 1440)
        val customMap = _customTargetRewardMap.value
        customMap[safeTarget]?.let { if (it > 0) return it }
        val perHour = _studyRewardDiamondsPerHour.value.coerceAtLeast(1)
        return maxOf(1, kotlin.math.round((safeTarget * perHour.toDouble()) / 60.0).toInt())
    }

    private fun startListeningToStudyRewardConfig() {
        val parseRewardConfig: (com.google.firebase.firestore.DocumentSnapshot?) -> Unit = { snap ->
            if (snap != null && snap.exists()) {
                val perHour = (snap.get("diamondsPerHour") as? Number)?.toInt()
                    ?: (snap.get("diamondsPer60Min") as? Number)?.toInt()
                    ?: ((snap.get("diamondsPerMinute") as? Number)?.toDouble()?.let { (it * 60.0).toInt() })
                if (perHour != null && perHour > 0) {
                    _studyRewardDiamondsPerHour.value = perHour
                    prefs.edit().putInt("adminx_study_diamonds_per_hour", perHour).apply()
                }
                val tierMap = mutableMapOf<Int, Int>()
                val rawTiers = (snap.get("targetRewards") as? Map<*, *>)
                    ?: (snap.get("rewardTiers") as? Map<*, *>)
                    ?: (snap.get("studyTargetRewards") as? Map<*, *>)
                rawTiers?.forEach { (k, v) ->
                    val mins = k?.toString()?.filter { it.isDigit() }?.toIntOrNull()
                    val dias = (v as? Number)?.toInt() ?: v?.toString()?.toIntOrNull()
                    if (mins != null && mins > 0 && dias != null && dias >= 0) {
                        tierMap[mins] = dias
                    }
                }
                if (tierMap.isNotEmpty()) {
                    _customTargetRewardMap.value = tierMap
                }
            }
        }
        try {
            db.collection("settings").document("study_timer_rewards")
                .addSnapshotListener { snap, _ -> parseRewardConfig(snap) }
            db.collection("payment_config").document("diamond_settings")
                .addSnapshotListener { snap, _ -> parseRewardConfig(snap) }
        } catch (_: Exception) {}
    }

    fun setDailyStudyTargetMinutes(mins: Int) {
        val safeMins = mins.coerceIn(1, 1440)
        _dailyStudyTargetMinutes.value = safeMins
        prefs.edit().putInt("daily_study_target_minutes", safeMins).apply()
        checkAndAwardDailyTargetDiamonds()
        syncUserDataToFirestore()
    }

    // Today's studied seconds & minutes (strictly 0 on a new day, counted ONLY in foreground while screen is ON)
    private val _todayStudySeconds = MutableStateFlow(
        run {
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val savedDate = prefs.getString("today_study_date", "")
            if (savedDate != todayStr) {
                prefs.edit()
                    .putString("today_study_date", todayStr)
                    .putInt("today_study_seconds", 0)
                    .putInt("today_study_minutes", 0)
                    .putBoolean("study_timer_bg_leak_fixed_v2", true)
                    .apply()
                0
            } else {
                var rawSecs = prefs.getInt("today_study_seconds", 0).coerceAtLeast(0)
                // One-time calibration to remove the 15-minute background heartbeat leak on existing session
                if (!prefs.getBoolean("study_timer_bg_leak_fixed_v2", false)) {
                    if (rawSecs > 900) {
                        rawSecs = (rawSecs - 900).coerceAtLeast(60)
                    }
                    prefs.edit()
                        .putInt("today_study_seconds", rawSecs)
                        .putInt("today_study_minutes", rawSecs / 60)
                        .putBoolean("study_timer_bg_leak_fixed_v2", true)
                        .apply()
                }
                rawSecs
            }
        }
    )
    val todayStudySeconds: StateFlow<Int> = _todayStudySeconds.asStateFlow()

    private val _todayStudyMinutes = MutableStateFlow(_todayStudySeconds.value / 60)
    val todayStudyMinutes: StateFlow<Int> = _todayStudyMinutes.asStateFlow()

    val isAppInForeground: StateFlow<Boolean> = _isAppInForeground.asStateFlow()

    @Volatile
    private var lastForegroundElapsedRealtimeMs: Long = android.os.SystemClock.elapsedRealtime()

    private fun isDeviceScreenInteractive(): Boolean {
        return try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
            val isInteractive = pm?.isInteractive ?: true
            val isLocked = km?.isKeyguardLocked ?: false
            isInteractive && !isLocked
        } catch (_: Throwable) {
            true
        }
    }

    @Volatile
    private var lastResumeMetadataCheckMs: Long = 0L

    /**
     * Pillar 1: Debounced, silent background metadata check when the app returns to foreground
     * (runs at most once every 60 seconds on Dispatchers.IO).
     */
    fun triggerSilentMetadataCheckOnResume() {
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastResumeMetadataCheckMs < 60_000L) return
        lastResumeMetadataCheckMs = nowMs

        repoScope.launch(Dispatchers.IO) {
            try {
                val signalSnap = try {
                    com.google.android.gms.tasks.Tasks.await(
                        db.collection("admin_sync_registry")
                            .document("live_sync_signal")
                            .get(com.google.firebase.firestore.Source.SERVER)
                    )
                } catch (_: Exception) {
                    null
                }
                val signalTs = signalSnap?.getSafeTimestamp("timestamp") ?: 0L
                val signalAction = signalSnap?.getString("lastAction") ?: "on_resume_sync"
                val lastSyncedTs = LocalEncryptedCacheManager.getLastSyncTimestamp()

                if (signalTs > lastSyncedTs) {
                    executeOneTimeServerSync(signalTs, signalAction)
                } else {
                    // Also silently verify approved tests from public 'tests' collection in background
                    val testsSnap = try {
                        com.google.android.gms.tasks.Tasks.await(
                            db.collection("tests").get(com.google.firebase.firestore.Source.SERVER)
                        )
                    } catch (_: Exception) {
                        null
                    }
                    if (testsSnap != null) {
                        val approvedDocs = testsSnap.documents.filter { FolderStructureSyncService.isDocApproved(it) }
                        liveTestsCollectionDocs = approvedDocs
                        rebuildInMemoryTestsAndEmit()
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("AppRepository", "Silent resume metadata check notice: ${e.message}")
            }
        }
    }

    fun onAppForegrounded() {
        lastForegroundElapsedRealtimeMs = android.os.SystemClock.elapsedRealtime()
        _isAppInForeground.value = true
        triggerSilentMetadataCheckOnResume()
    }

    fun onAppBackgrounded() {
        _isAppInForeground.value = false
        lastForegroundElapsedRealtimeMs = 0L
        prefs.edit()
            .putInt("today_study_seconds", _todayStudySeconds.value)
            .putInt("today_study_minutes", _todayStudyMinutes.value)
            .apply()
    }

    private fun startForegroundStudyUsageTicker() {
        repoScope.launch(Dispatchers.Default) {
            while (true) {
                kotlinx.coroutines.delay(1000L)
                try {
                    val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    val savedDate = prefs.getString("today_study_date", "")
                    if (savedDate != todayStr) {
                        _todayStudySeconds.value = 0
                        _todayStudyMinutes.value = 0
                        prefs.edit()
                            .putString("today_study_date", todayStr)
                            .putInt("today_study_seconds", 0)
                            .putInt("today_study_minutes", 0)
                            .apply()
                        lastForegroundElapsedRealtimeMs = android.os.SystemClock.elapsedRealtime()
                        continue
                    }

                    // Strictly count ONLY when Activity is in foreground AND phone screen is ON & unlocked
                    if (_isAppInForeground.value && isDeviceScreenInteractive()) {
                        val nowElapsed = android.os.SystemClock.elapsedRealtime()
                        val prevElapsed = lastForegroundElapsedRealtimeMs
                        lastForegroundElapsedRealtimeMs = nowElapsed
                        // Anti-cheat monotonic validation: only credit 1 second if real device uptime advanced normally
                        if (prevElapsed > 0L) {
                            val deltaMs = nowElapsed - prevElapsed
                            if (deltaMs in 400L..3500L) {
                                val newSecs = _todayStudySeconds.value + 1
                                val newMins = newSecs / 60
                                _todayStudySeconds.value = newSecs
                                if (_todayStudyMinutes.value != newMins) {
                                    _todayStudyMinutes.value = newMins
                                    val map = _dailyStudyMinutesMap.value.toMutableMap()
                                    map[todayStr] = newMins
                                    _dailyStudyMinutesMap.value = map
                                }
                                if (newSecs % 5 == 0 || _todayStudyMinutes.value * 60 == newSecs) {
                                    prefs.edit()
                                        .putString("today_study_date", todayStr)
                                        .putInt("today_study_seconds", newSecs)
                                        .putInt("today_study_minutes", newMins)
                                        .apply()
                                }
                                checkAndAwardDailyTargetDiamonds()
                                if (newSecs % 60 == 0) {
                                    syncUserDataToFirestore()
                                    syncDailyRecordToFirestore(todayStr)
                                }
                            }
                        }
                    } else {
                        lastForegroundElapsedRealtimeMs = 0L
                    }
                } catch (_: Throwable) {}
            }
        }
    }

    fun addStudyMinutes(mins: Int) {
        if (mins <= 0) return
        val addedSecs = mins * 60
        _todayStudySeconds.update { it + addedSecs }
        _todayStudyMinutes.value = _todayStudySeconds.value / 60
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        prefs.edit()
            .putString("today_study_date", todayStr)
            .putInt("today_study_seconds", _todayStudySeconds.value)
            .putInt("today_study_minutes", _todayStudyMinutes.value)
            .apply()
        checkAndAwardDailyTargetDiamonds()
    }

    /**
     * Awards diamonds for EVERY completed target cycle!
     * Example: If target = 30 mins (+5 💎 per cycle):
     * - At 30 mins (Cycle 1): +5 💎 awarded (total 5 💎)
     * - Timer keeps running continuously!
     * - At 60 mins / 1 hour (Cycle 2): +5 💎 awarded (total 10 💎)
     * - At 90 mins (Cycle 3): +5 💎 awarded (total 15 💎), and so on!
     */
    private fun checkAndAwardDailyTargetDiamonds() {
        val studied = _todayStudyMinutes.value
        val target = _dailyStudyTargetMinutes.value
        if (studied < target || target <= 0) return

        val completedCycles = studied / target
        if (completedCycles <= 0) return

        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val rewardKey = "daily_target_diamonds_awarded_$todayStr"
        val alreadyAwardedToday = prefs.getInt(rewardKey, 0)
        val rewardPerCycle = calculateDailyTargetDiamondReward(target)
        val totalRewardForCompletedCycles = completedCycles * rewardPerCycle

        if (totalRewardForCompletedCycles > alreadyAwardedToday) {
            val deltaDiamonds = totalRewardForCompletedCycles - alreadyAwardedToday
            val nowMs = System.currentTimeMillis()
            lastLocalDiamondMutationMs = nowMs
            val baseExact = maxOf(_userDiamondsExact.value, _userDiamonds.value.toDouble())
            val newExact = (baseExact + deltaDiamonds.toDouble()).coerceAtLeast(0.0)

            saveScopedDiamondsState(
                exact = newExact,
                updatedAtMs = nowMs,
                spentToZero = false
            )
            prefs.edit()
                .putInt(rewardKey, totalRewardForCompletedCycles)
                .apply()

            try {
                com.example.util.NotificationHelper.sendNotification(
                    context,
                    "🎉 Study Target Round #$completedCycles Completed! (+$deltaDiamonds 💎)",
                    "Shabaash! Aapne aaj ${completedCycles * target} min padhai poori kar li aur +$deltaDiamonds Diamonds jeete! Timer aage agle round ke liye chal raha hai."
                )
            } catch (_: Throwable) {}

            com.example.widget.WidgetHelper.updateAllWidgets(context)
            syncUserDataToFirestore()
        }
    }

    fun getPastWeekStudyRecords(): List<DailyStudyRecord> {
        val target = _dailyStudyTargetMinutes.value
        val todayMins = _todayStudyMinutes.value
        return listOf(
            DailyStudyRecord(dateLabel = "23 Sep", dayName = "Wed", minutesStudied = 55, targetMinutes = target),
            DailyStudyRecord(dateLabel = "24 Sep", dayName = "Thu", minutesStudied = 70, targetMinutes = target),
            DailyStudyRecord(dateLabel = "25 Sep", dayName = "Fri", minutesStudied = 90, targetMinutes = target),
            DailyStudyRecord(dateLabel = "26 Sep", dayName = "Sat", minutesStudied = 40, targetMinutes = target),
            DailyStudyRecord(dateLabel = "27 Sep", dayName = "Sun", minutesStudied = 85, targetMinutes = target),
            DailyStudyRecord(dateLabel = "28 Sep", dayName = "Mon", minutesStudied = 65, targetMinutes = target),
            DailyStudyRecord(dateLabel = "Today", dayName = "Tue", minutesStudied = todayMins, targetMinutes = target)
        )
    }

    // Leaderboard users: Real-time top performers list with Daily & Weekly reset
    private val _leaderboardUsers = MutableStateFlow<List<LeaderboardUser>>(emptyList())
    val leaderboardUsers: StateFlow<List<LeaderboardUser>> = _leaderboardUsers.asStateFlow()

    private val _leaderboardPeriod = MutableStateFlow("TODAY") // "TODAY", "WEEKLY", "ALL_TIME"
    val leaderboardPeriod: StateFlow<String> = _leaderboardPeriod.asStateFlow()

    fun setLeaderboardPeriod(period: String) {
        _leaderboardPeriod.value = period
        startListeningToLeaderboard()
    }

    fun startListeningToLeaderboard() {
        try {
            val period = _leaderboardPeriod.value
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val lastResetDate = prefs.getString("last_leaderboard_daily_reset_date", "")
            if (lastResetDate != todayStr) {
                prefs.edit().putString("last_leaderboard_daily_reset_date", todayStr).apply()
            }

            // Aggregate real test attempts from Firestore 'user_attempts' + 'users'
            val userAttemptsByUid = java.util.concurrent.ConcurrentHashMap<String, MutableList<Pair<Double, Int>>>()
            var latestUsersDocs: List<com.google.firebase.firestore.DocumentSnapshot> = emptyList()

            fun recomputeLeaderboard() {
                val currentUid = getEffectiveUserId()
                val myLocalAttempts = _testAttempts.value.filter { !it.isSuspectedCheat }

                val rawList = latestUsersDocs.mapNotNull { doc ->
                    val uid = doc.id
                    val name = doc.getString("name")?.takeIf { it.isNotBlank() } ?: "Aspirant"
                    val handle = doc.getString("handle")?.takeIf { it.isNotBlank() } ?: ("@" + uid.take(6))
                    val streak = doc.getLong("streak")?.toInt() ?: 1
                    val todayMins = doc.getLong("todayStudyMinutes")?.toInt() ?: 0
                    val targetExam = doc.getString("targetExam") ?: "Competitive Exams"
                    val userDigit = doc.getLong("userDigit")?.toInt() ?: (Math.abs(uid.hashCode()) % 9000 + 1000)
                    val profileBgColor = doc.getLong("profileBgColor") ?: 0xFF0284C7
                    val docCharId = doc.getLong("userCharId")?.toInt() ?: 0
                    val docPoseIndex = doc.getLong("userPoseIndex")?.toInt() ?: 1
                    val docBio = doc.getString("bio") ?: ""
                    val docJoined = doc.getString("joinedDate") ?: "Jan 2026"
                    val docBgTheme = doc.getLong("bgThemeIndex")?.toInt() ?: doc.getLong("userBgThemeIndex")?.toInt() ?: 1
                    val docCropMode = doc.getString("avatarCropMode") ?: "full"

                    val remoteAttemptPairs = userAttemptsByUid[uid].orEmpty()
                    val docTotalTests = if (uid == currentUid && myLocalAttempts.isNotEmpty()) {
                        maxOf(myLocalAttempts.size, remoteAttemptPairs.size, doc.getLong("totalTestsAttempted")?.toInt() ?: 0)
                    } else if (remoteAttemptPairs.isNotEmpty()) {
                        remoteAttemptPairs.size
                    } else {
                        doc.getLong("totalTestsAttempted")?.toInt() ?: 0
                    }

                    val realTotalScore: Double = when {
                        uid == currentUid && myLocalAttempts.isNotEmpty() -> {
                            myLocalAttempts.sumOf { it.score.coerceAtLeast(0.0) }
                        }
                        remoteAttemptPairs.isNotEmpty() -> {
                            remoteAttemptPairs.sumOf { it.first.coerceAtLeast(0.0) }
                        }
                        else -> {
                            doc.getSafeDouble("totalTestScore")
                                ?: doc.getSafeDouble("testPoints")
                                ?: doc.getSafeDouble("points")
                                ?: 0.0
                        }
                    }

                    // Exclude users who have NOT attempted any test or have 0 score (Zero dummy data!)
                    if (docTotalTests <= 0 || realTotalScore <= 0.0) {
                        return@mapNotNull null
                    }

                    val docAccuracy: Int = when {
                        uid == currentUid && myLocalAttempts.isNotEmpty() -> {
                            myLocalAttempts.map { it.accuracyPercentage }.average().toInt().coerceIn(0, 100)
                        }
                        remoteAttemptPairs.isNotEmpty() -> {
                            remoteAttemptPairs.map { it.second }.average().toInt().coerceIn(0, 100)
                        }
                        else -> {
                            (doc.getLong("accuracyPercentage")?.toInt()
                                ?: doc.getDouble("accuracyPercentage")?.toInt()
                                ?: 0).coerceIn(0, 100)
                        }
                    }

                    val studyHours = if (period == "TODAY") {
                        "${todayMins / 60}h ${todayMins % 60}m"
                    } else {
                        "${(streak * 2) + (todayMins / 60)}h"
                    }

                    LeaderboardUser(
                        rank = 1,
                        name = name,
                        accuracy = docAccuracy,
                        studyTime = studyHours,
                        isUser = uid == currentUid,
                        username = handle,
                        targetExam = targetExam,
                        joinedDate = docJoined,
                        averageScore = realTotalScore / docTotalTests.coerceAtLeast(1),
                        totalTests = docTotalTests,
                        goal = "AIR < 100",
                        streakDays = streak,
                        points = realTotalScore,
                        uid = uid,
                        userDigit = userDigit,
                        avatarBgColor = profileBgColor,
                        userCharId = docCharId,
                        userPoseIndex = docPoseIndex,
                        bio = docBio,
                        photoUrl = "",
                        bgThemeIndex = docBgTheme,
                        avatarCropMode = docCropMode
                    )
                }.toMutableList()

                // Ensure current logged-in user appears if they have attempted tests locally even before Firestore users snapshot updates
                if (myLocalAttempts.isNotEmpty() && rawList.none { it.uid == currentUid }) {
                    val myScore = myLocalAttempts.sumOf { it.score.coerceAtLeast(0.0) }
                    if (myScore > 0.0) {
                        val myAcc = myLocalAttempts.map { it.accuracyPercentage }.average().toInt().coerceIn(0, 100)
                        val tMins = _todayStudyMinutes.value
                        rawList.add(
                            LeaderboardUser(
                                rank = 1,
                                name = _userName.value.ifBlank { "You" },
                                accuracy = myAcc,
                                studyTime = "${tMins / 60}h ${tMins % 60}m",
                                isUser = true,
                                username = _userHandle.value,
                                targetExam = _userGoal.value,
                                joinedDate = _joinedDate.value,
                                averageScore = myScore / myLocalAttempts.size,
                                totalTests = myLocalAttempts.size,
                                goal = "AIR < 100",
                                streakDays = _userStreak.value,
                                points = myScore,
                                uid = currentUid,
                                userDigit = currentUid.toIntOrNull() ?: 1,
                                avatarBgColor = _userProfileBgColor.value,
                                userCharId = _userCharId.value,
                                userPoseIndex = _userPoseIndex.value,
                                bio = _userBio.value,
                                photoUrl = "",
                                bgThemeIndex = _userBgThemeIndex.value,
                                avatarCropMode = _userAvatarCropMode.value
                            )
                        )
                    }
                }

                // Rank strictly by real test scores (highest score first, then accuracy) - ZERO dummy users!
                val sorted = rawList
                    .sortedWith(compareByDescending<LeaderboardUser> { it.points }.thenByDescending { it.accuracy })
                    .mapIndexed { index, user -> user.copy(rank = index + 1) }

                _leaderboardUsers.value = sorted
            }

            db.collection("user_attempts")
                .addSnapshotListener { snap, err ->
                    if (err == null && snap != null) {
                        userAttemptsByUid.clear()
                        for (doc in snap.documents) {
                            if (doc.getBoolean("isSuspectedCheat") == true) continue
                            val uid = (doc.getString("userId") ?: "").trim()
                            if (uid.isBlank()) continue
                            val totalQs = doc.getSafeLong("totalQuestions")?.toInt() ?: 0
                            val elapsedSecs = (doc.getSafeLong("timeTakenSeconds") ?: doc.getSafeLong("timeSpentSeconds"))?.toInt() ?: 0
                            val pctScore = doc.getSafeDouble("percentage") ?: 0.0
                            val minRealisticSecs = (totalQs * 2).coerceAtLeast(15)
                            if (totalQs > 0 && elapsedSecs < minRealisticSecs && pctScore > 85.0) continue
                            val scoreVal = doc.getSafeDouble("finalScore") ?: doc.getSafeDouble("score") ?: 0.0
                            val accVal = (doc.getSafeLong("accuracy") ?: doc.getSafeLong("accuracyPercentage"))?.toInt() ?: 0
                            val correctVal = doc.getSafeLong("correctCount")?.toInt() ?: 0
                            val wrongVal = (doc.getSafeLong("wrongCount") ?: doc.getSafeLong("incorrectCount"))?.toInt() ?: 0
                            if (correctVal == 0 && wrongVal == 0 && scoreVal <= 0.0) continue
                            val list = userAttemptsByUid.getOrPut(uid) { mutableListOf() }
                            list.add(Pair(scoreVal, accVal))
                        }
                        recomputeLeaderboard()
                    }
                }

            db.collection("users")
                .limit(100)
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) return@addSnapshotListener
                    latestUsersDocs = snapshot.documents
                    recomputeLeaderboard()
                }
        } catch (e: Exception) {
            android.util.Log.w("AppRepository", "startListeningToLeaderboard error: ${e.message}")
        }
    }

    // Live Friends & Chat List (Zero dummy entries)
    val friendsList: List<FriendItem> = emptyList()

    // Add Friends suggestions (Zero dummy entries)
    private val _discoverFriends = MutableStateFlow<List<FriendItem>>(emptyList())
    val discoverFriends: StateFlow<List<FriendItem>> = _discoverFriends.asStateFlow()

    // Real Mock Exam Questions for interactive testing
    val mockQuestions = listOf(
        MockQuestion(
            1,
            "Polity",
            "Which Article of the Indian Constitution provides for the Right to Constitutional Remedies?",
            listOf("Article 19", "Article 21", "Article 32", "Article 44"),
            2,
            "Article 32 is termed the 'Heart and Soul of the Constitution' by Dr. B.R. Ambedkar."
        ),
        MockQuestion(
            2,
            "History",
            "Who founded the Maurya Empire in ancient India?",
            listOf("Ashoka", "Chandragupta Maurya", "Bindusara", "Harsha"),
            1,
            "Chandragupta Maurya founded the Maurya Empire in 322 BCE with the guidance of Chanakya."
        ),
        MockQuestion(
            3,
            "Geography",
            "Which is the longest river in peninsular India?",
            listOf("Krishna", "Godavari", "Mahanadi", "Cauvery"),
            1,
            "Godavari is the largest peninsular river and is often referred to as Dakshin Ganga."
        ),
        MockQuestion(
            4,
            "Economy",
            "What does 'Repo Rate' stand for?",
            listOf(
                "Rate at which RBI lends short-term money to commercial banks",
                "Rate at which commercial banks deposit funds with RBI",
                "Long-term borrowing rate of central government",
                "Exchange rate between Rupee and US Dollar"
            ),
            0,
            "Repo Rate is the rate at which the central bank (RBI) lends money to commercial banks against securities."
        ),
        MockQuestion(
            5,
            "Reasoning",
            "If EXAM is coded as 5-24-1-13, what is the code for ACE?",
            listOf("1-3-5", "1-2-3", "2-4-6", "3-5-7"),
            0,
            "Each letter is represented by its English alphabetical position: A=1, C=3, E=5."
        )
    )

    // Dynamic Notice Board announcements
    private val _noticesFlow = MutableStateFlow<List<NoticeItem>>(loadInitialNotices())
    val noticesFlow: StateFlow<List<NoticeItem>> = _noticesFlow.asStateFlow()
    val notices: List<NoticeItem> get() = _noticesFlow.value

    private fun normalizeNoticeCategory(raw: String): String {
        val lower = raw.trim().lowercase(Locale.ROOT)
        return when {
            lower.contains("test") || lower.contains("mock") || lower.contains("quiz") -> "Test"
            lower.contains("folder") || lower.contains("exam") || lower.contains("batch") -> "Folder"
            else -> "Notice"
        }
    }

    private fun loadInitialNotices(): List<NoticeItem> {
        val dummyIds = setOf("n1", "n2", "n3", "n4")
        val savedJson = prefs.getString("cached_notices_json", null)
        if (!savedJson.isNullOrBlank()) {
            try {
                val list = mutableListOf<NoticeItem>()
                val arr = JSONArray(savedJson)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.optString("id", "notice_$i")
                    if (id in dummyIds) continue
                    list.add(
                        NoticeItem(
                            id = id,
                            title = obj.optString("title", "Announcement"),
                            date = obj.optString("date", "Recent"),
                            category = normalizeNoticeCategory(obj.optString("category", "Notice")),
                            description = obj.optString("description", ""),
                            isUrgent = obj.optBoolean("isUrgent", false),
                            link = obj.optString("link", "").takeIf { it.isNotBlank() },
                            timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis())
                        )
                    )
                }
                return list
            } catch (_: Exception) {}
        }
        return emptyList()
    }

    // Real-time App Version Control & Mandatory Force Update State
    fun markUpdateInstalled(versionCode: Int) {
        val (installedCode, _) = resolveInstalledVersionPair()
        val safeCode = maxOf(versionCode, installedCode)
        prefs.edit()
            .putBoolean("user_installed_update_$versionCode", true)
            .putInt("locally_confirmed_installed_version_code", safeCode)
            .apply()
        val current = _appVersionControlState.value
        _appVersionControlState.value = current.copy(
            currentVersionCode = maxOf(current.currentVersionCode, safeCode)
        )
    }

    fun isUpdateDismissedOrInstalled(versionCode: Int): Boolean {
        val (installedCode, _) = resolveInstalledVersionPair()
        return installedCode >= versionCode
    }

    private fun resolveInstalledVersionPair(): Pair<Int, String> {
        val buildCode = try { com.example.BuildConfig.VERSION_CODE } catch (_: Exception) { 3 }
        val buildName = try { com.example.BuildConfig.VERSION_NAME } catch (_: Exception) { "0.0.1" }
        return try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                pInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode
            }
            val name = pInfo.versionName?.takeIf { it.isNotBlank() } ?: buildName
            val actualCode = if (code > 0) code else buildCode
            prefs.edit().putInt("locally_confirmed_installed_version_code", actualCode).apply()
            Pair(actualCode, name)
        } catch (_: Exception) {
            prefs.edit().putInt("locally_confirmed_installed_version_code", buildCode).apply()
            Pair(buildCode, buildName)
        }
    }

    private fun loadInitialVersionControlState(): AppVersionControlState {
        val (installedCode, installedName) = resolveInstalledVersionPair()
        val savedJson = prefs.getString("cached_app_version_control_json", null)
        if (!savedJson.isNullOrBlank()) {
            try {
                val obj = JSONObject(savedJson)
                val blockedArr = obj.optJSONArray("blockedVersions")
                val blockedList = mutableListOf<String>()
                if (blockedArr != null) {
                    for (i in 0 until blockedArr.length()) {
                        val v = blockedArr.optString(i).trim()
                        if (v.isNotBlank()) blockedList.add(v)
                    }
                }
                val whatsNewArr = obj.optJSONArray("whatsNew")
                val whatsNewList = mutableListOf<String>()
                if (whatsNewArr != null) {
                    for (i in 0 until whatsNewArr.length()) {
                        val w = whatsNewArr.optString(i).trim()
                        if (w.isNotBlank()) whatsNewList.add(w)
                    }
                }
                return AppVersionControlState(
                    currentVersionCode = installedCode,
                    currentVersionName = installedName,
                    minRequiredVersionCode = obj.optInt("minRequiredVersionCode", installedCode),
                    latestVersionCode = obj.optInt("latestVersionCode", installedCode),
                    latestVersionName = obj.optString("latestVersionName", installedName),
                    forceUpdate = obj.optBoolean("forceUpdate", false),
                    blockedVersions = blockedList,
                    updateTitle = obj.optString("updateTitle", "New Update Available! 🚀"),
                    updateMessage = obj.optString(
                        "updateMessage",
                        "AceYourExam ka naya version launch ho chuka hai! Naye features, security updates aur latest test series ke liye abhi app update karein. Purana version ab band kar diya gaya hai."
                    ),
                    whatsNew = if (whatsNewList.isNotEmpty()) whatsNewList else listOf(
                        "✨ New Exam Tests & Real-Time Folder Sync",
                        "💎 Improved Study Timer & Diamond Rewards",
                        "🔒 Enhanced Paid Test Security & Faster Performance"
                    ),
                    updateUrl = obj.optString(
                        "updateUrl",
                        "https://play.google.com/store/apps/details?id=com.aistudio.aceyourexam.kqrzvw"
                    ),
                    apkDirectUrl = obj.optString(
                        "apkDirectUrl",
                        ""
                    )
                )
            } catch (_: Exception) {}
        }
        return AppVersionControlState(
            currentVersionCode = installedCode,
            currentVersionName = installedName,
            minRequiredVersionCode = installedCode,
            latestVersionCode = installedCode,
            latestVersionName = installedName,
            updateUrl = "https://play.google.com/store/apps/details?id=com.aistudio.aceyourexam.kqrzvw",
            apkDirectUrl = ""
        )
    }

    private fun persistVersionControlState(state: AppVersionControlState) {
        try {
            val obj = JSONObject()
            obj.put("minRequiredVersionCode", state.minRequiredVersionCode)
            obj.put("latestVersionCode", state.latestVersionCode)
            obj.put("latestVersionName", state.latestVersionName)
            obj.put("forceUpdate", state.forceUpdate)
            val blockedArr = JSONArray()
            state.blockedVersions.forEach { blockedArr.put(it) }
            obj.put("blockedVersions", blockedArr)
            obj.put("updateTitle", state.updateTitle)
            obj.put("updateMessage", state.updateMessage)
            val whatsNewArr = JSONArray()
            state.whatsNew.forEach { whatsNewArr.put(it) }
            obj.put("whatsNew", whatsNewArr)
            obj.put("updateUrl", state.updateUrl)
            obj.put("apkDirectUrl", state.apkDirectUrl)
            prefs.edit().putString("cached_app_version_control_json", obj.toString()).apply()
        } catch (_: Exception) {}
    }

    private val _appVersionControlState = MutableStateFlow(loadInitialVersionControlState())
    val appVersionControlState: StateFlow<AppVersionControlState> = _appVersionControlState.asStateFlow()

    // Dynamic Video Sessions from Firestore
    private val _videoSessionsFlow = MutableStateFlow<List<VideoSessionItem>>(loadInitialVideoSessions())
    val videoSessions: StateFlow<List<VideoSessionItem>> = _videoSessionsFlow.asStateFlow()

    private fun loadInitialVideoSessions(): List<VideoSessionItem> {
        val savedJson = prefs.getString("cached_video_sessions_json", null)
        if (!savedJson.isNullOrBlank()) {
            try {
                val list = mutableListOf<VideoSessionItem>()
                val arr = JSONArray(savedJson)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    list.add(
                        VideoSessionItem(
                            id = obj.optString("id", "video_$i"),
                            title = obj.optString("title", "Live Class"),
                            videoUrl = obj.optString("videoUrl", obj.optString("link", "")),
                            thumbnailUrl = obj.optString("thumbnailUrl", obj.optString("pic", "")),
                            duration = obj.optString("duration", ""),
                            subject = obj.optString("subject", "General"),
                            instructor = obj.optString("instructor", "Faculty"),
                            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                        )
                    )
                }
                if (list.isNotEmpty()) return list
            } catch (_: Exception) {}
        }
        return listOf(
            VideoSessionItem("v1", "Complete Arithmetic & Short Tricks Masterclass", "https://www.youtube.com/watch?v=dQw4w9WgXcQ", "https://images.unsplash.com/photo-1635070041078-e363dbe005cb?w=600", "45 mins", "Maths", "Academic Faculty", System.currentTimeMillis() - 3600000L),
            VideoSessionItem("v2", "Logical Reasoning & Syllogism Top 50 PYQs", "https://www.youtube.com/watch?v=dQw4w9WgXcQ", "https://images.unsplash.com/photo-1434030216411-0b793f4b4173?w=600", "60 mins", "Reasoning", "Exam Specialist", System.currentTimeMillis() - 7200000L),
            VideoSessionItem("v3", "General Science & Static GK Revision Marathon", "https://www.youtube.com/watch?v=dQw4w9WgXcQ", "https://images.unsplash.com/photo-1532094349884-543bc11b234d?w=600", "90 mins", "General Knowledge", "Faculty", System.currentTimeMillis() - 10800000L)
        )
    }

    // Paid Test Series, Diamond Store & Access Control
    private val _paymentConfig = MutableStateFlow(PaymentConfig())
    val paymentConfig: StateFlow<PaymentConfig> = _paymentConfig.asStateFlow()

    private fun parsePaymentConfigDoc(doc: com.google.firebase.firestore.DocumentSnapshot): PaymentConfig? {
        if (!doc.exists()) return null
        val adminUpiId = (
            doc.getString("adminUpiId")
                ?: doc.getString("upiId")
                ?: doc.getString("upi")
                ?: ""
            ).trim()
        val merchantName = (
            doc.getString("merchantName")
                ?: doc.getString("receiverName")
                ?: doc.getString("merchant")
                ?: "AceYourExam"
            ).trim().ifBlank { "AceYourExam" }

        fun extractPositiveInt(vararg keys: String): Int? {
            for (k in keys) {
                val raw = doc.get(k) ?: continue
                val v = when (raw) {
                    is Number -> raw.toDouble().toInt()
                    is String -> raw.replace(Regex("[^0-9.]"), "").trim().toDoubleOrNull()?.toInt()
                    else -> null
                } ?: continue
                if (v > 0) return v
            }
            return null
        }

        val rawPackages = (doc.get("diamondPackages") ?: doc.get("plans") ?: doc.get("packages")) as? List<*>
        val parsedPackages = rawPackages?.mapIndexedNotNull { idx, item ->
            val map = item as? Map<*, *> ?: return@mapIndexedNotNull null
            val id = (map["id"] ?: "pack_${idx + 1}").toString().trim().ifBlank { "pack_${idx + 1}" }
            val diamonds = when (val d = map["diamonds"] ?: map["diamondCount"] ?: map["amount"] ?: map["baseDiamonds"]) {
                is Number -> d.toInt()
                is String -> d.replace(Regex("[^0-9]"), "").toIntOrNull() ?: 0
                else -> 0
            }
            val priceInr = when (val p = map["priceInr"] ?: map["price"] ?: map["rupees"] ?: map["cost"] ?: map["baseRupees"]) {
                is Number -> p.toInt()
                is String -> p.replace(Regex("[^0-9.]"), "").toDoubleOrNull()?.toInt() ?: 0
                else -> 0
            }
            val label = (map["label"] ?: map["title"] ?: map["name"] ?: "Diamond Pack").toString().trim().ifBlank { "Diamond Pack" }
            if (diamonds > 0 && priceInr > 0) {
                DiamondPackage(
                    id = id,
                    diamonds = diamonds,
                    priceInr = priceInr,
                    label = label
                )
            } else null
        }.orEmpty()

        val firstPack = parsedPackages.firstOrNull()
        val baseDiamonds = (
            extractPositiveInt("baseDiamonds", "diamondRate", "diamondsPerPack", "diamonds", "defaultDiamonds")
                ?: firstPack?.diamonds
                ?: 100
            ).coerceAtLeast(1)
        val baseRupees = (
            extractPositiveInt("baseRupees", "rupeeRate", "basePrice", "priceInRupees", "rupees", "price")
                ?: firstPack?.priceInr
                ?: 49
            ).coerceAtLeast(1)

        val effectivePackages = if (parsedPackages.isNotEmpty()) {
            parsedPackages
        } else {
            listOf(
                DiamondPackage("pack_1", baseDiamonds, baseRupees, "Starter Pack"),
                DiamondPackage("pack_2", (baseDiamonds * 2.5).toInt(), baseRupees * 2, "Popular Pack"),
                DiamondPackage("pack_3", baseDiamonds * 6, baseRupees * 4, "Value Pack"),
                DiamondPackage("pack_4", baseDiamonds * 15, baseRupees * 10, "Mega Exam Pack")
            )
        }

        return PaymentConfig(
            adminUpiId = adminUpiId,
            merchantName = merchantName,
            baseDiamonds = baseDiamonds,
            baseRupees = baseRupees,
            diamondPackages = effectivePackages
        )
    }

    fun startListeningToPaymentConfig() {
        val configSnaps = java.util.concurrent.ConcurrentHashMap<String, com.google.firebase.firestore.DocumentSnapshot>()

        fun recomputePaymentConfig() {
            val priorityKeys = listOf(
                "app_settings/payment_config",
                "payment_config/diamond_settings",
                "app_directory/payment_config",
                "settings/payment_config",
                "settings/diamond_settings"
            )
            val configs = priorityKeys.mapNotNull { key -> configSnaps[key]?.let { parsePaymentConfigDoc(it) } }
            if (configs.isEmpty()) return

            val adminUpiId = configs.firstOrNull { it.adminUpiId.isNotBlank() }?.adminUpiId.orEmpty()
            val merchantName = configs.firstOrNull { it.merchantName.isNotBlank() && it.merchantName != "AceYourExam" }?.merchantName
                ?: configs.first().merchantName
            val customRateCfg = configs.firstOrNull { it.baseDiamonds != 100 || it.baseRupees != 49 } ?: configs.first()
            val customPackCfg = configs.firstOrNull { it.diamondPackages.isNotEmpty() } ?: customRateCfg

            _paymentConfig.value = PaymentConfig(
                adminUpiId = adminUpiId,
                merchantName = merchantName,
                baseDiamonds = customRateCfg.baseDiamonds,
                baseRupees = customRateCfg.baseRupees,
                diamondPackages = customPackCfg.diamondPackages
            )
        }

        val docPaths = listOf(
            "app_settings" to "payment_config",
            "payment_config" to "diamond_settings",
            "app_directory" to "payment_config",
            "settings" to "payment_config",
            "settings" to "diamond_settings"
        )
        for ((col, docId) in docPaths) {
            try {
                db.collection(col).document(docId)
                    .addSnapshotListener { snap, err ->
                        if (err == null && snap != null && snap.exists()) {
                            configSnaps["$col/$docId"] = snap
                            recomputePaymentConfig()
                        }
                    }
            } catch (_: Exception) {}
        }
    }

    private fun loadAccessExpiryFromPrefs(): Map<String, Long> {
        val jsonStr = prefs.getString("access_expiry_timestamps_json", null) ?: return emptyMap()
        return try {
            val jsonObj = org.json.JSONObject(jsonStr)
            val map = mutableMapOf<String, Long>()
            val keys = jsonObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = jsonObj.optLong(k, 0L)
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun saveAccessExpiryToPrefs(map: Map<String, Long>) {
        try {
            val jsonObj = org.json.JSONObject()
            for ((k, v) in map) {
                jsonObj.put(k, v)
            }
            prefs.edit().putString("access_expiry_timestamps_json", jsonObj.toString()).apply()
        } catch (_: Exception) {}
    }

    private val _purchasedTestIds = MutableStateFlow<Set<String>>(
        prefs.getStringSet("purchased_test_ids_set", emptySet()) ?: emptySet()
    )
    val purchasedTestIds: StateFlow<Set<String>> = _purchasedTestIds.asStateFlow()

    private val _unlockedFolderIds = MutableStateFlow<Set<String>>(
        prefs.getStringSet("unlocked_folder_ids_set", emptySet()) ?: emptySet()
    )
    val unlockedFolderIds: StateFlow<Set<String>> = _unlockedFolderIds.asStateFlow()

    private val _unlockAllTests = MutableStateFlow(prefs.getBoolean("unlock_all_tests", false))
    val unlockAllTests: StateFlow<Boolean> = _unlockAllTests.asStateFlow()

    private val _revokedTestIds = MutableStateFlow<Set<String>>(
        prefs.getStringSet("revoked_test_ids_set", emptySet()) ?: emptySet()
    )
    val revokedTestIds: StateFlow<Set<String>> = _revokedTestIds.asStateFlow()

    private val _revokedFolderIds = MutableStateFlow<Set<String>>(
        prefs.getStringSet("revoked_folder_ids_set", emptySet()) ?: emptySet()
    )
    val revokedFolderIds: StateFlow<Set<String>> = _revokedFolderIds.asStateFlow()

    private val _accessExpiryTimestamps = MutableStateFlow<Map<String, Long>>(loadAccessExpiryFromPrefs())
    val accessExpiryTimestamps: StateFlow<Map<String, Long>> = _accessExpiryTimestamps.asStateFlow()

    private val _latestUserDocSnapshot = MutableStateFlow<com.google.firebase.firestore.DocumentSnapshot?>(null)
    val latestUserDocSnapshot: StateFlow<com.google.firebase.firestore.DocumentSnapshot?> = _latestUserDocSnapshot.asStateFlow()

    private fun syncEntitlementsFromDocSnapshot(snapshot: com.google.firebase.firestore.DocumentSnapshot) {
        _latestUserDocSnapshot.value = snapshot

        // 1. Gather all revocation keys from snapshot
        val genericRevokedItems = buildList {
            listOf("revokedBatches", "bannedBatches", "revokedItemIds", "revokedItems", "revokedFolderIds", "revokedFolders", "revokedFolderPaths", "revokedTestIds", "revokedTests", "blockedBatchIds", "bannedFolderIds", "bannedTestIds").forEach { fieldName ->
                val raw = snapshot.get(fieldName)
                if (raw is List<*>) {
                    raw.forEach { it?.toString()?.trim()?.let { s -> if (s.isNotBlank()) add(s) } }
                } else if (raw is Map<*, *>) {
                    raw.filter { it.value == true || it.value == "true" || it.value == 1 || it.value == 1L }.keys.forEach { it?.toString()?.trim()?.let { s -> if (s.isNotBlank()) add(s) } }
                }
            }
        }.map { it.trim() }.filter { it.isNotBlank() }.toSet()

        _revokedTestIds.value = genericRevokedItems
        prefs.edit().putStringSet("revoked_test_ids_set", genericRevokedItems).apply()

        _revokedFolderIds.value = genericRevokedItems
        prefs.edit().putStringSet("revoked_folder_ids_set", genericRevokedItems).apply()

        // 2. Gather access expiry timestamps
        val parsedExpiryMap = mutableMapOf<String, Long>()
        listOf("accessExpiryTimestamps", "planExpiryTimestamps", "batchExpiryTimestamps", "folderExpiryMap", "testExpiryMap").forEach { fieldName ->
            val remoteExpiryMap = snapshot.get(fieldName) as? Map<*, *>
            if (remoteExpiryMap != null) {
                for ((k, v) in remoteExpiryMap) {
                    val keyStr = k?.toString()?.trim() ?: continue
                    if (keyStr.isBlank()) continue
                    val exp = when (v) {
                        is Number -> v.toLong()
                        is String -> v.toLongOrNull() ?: 0L
                        is com.google.firebase.Timestamp -> v.toDate().time
                        else -> 0L
                    }
                    parsedExpiryMap[keyStr] = exp
                }
            }
        }
        _accessExpiryTimestamps.value = parsedExpiryMap
        saveAccessExpiryToPrefs(parsedExpiryMap)

        val now = System.currentTimeMillis()
        val lowerRevoked = genericRevokedItems.map { it.lowercase(Locale.ROOT) }.toSet()

        // 3. Sync Purchased Tests (strictly filtering out revoked or expired)
        val remotePurchasedList = buildList {
            (snapshot.get("purchasedTestIds") as? List<*>)?.let { addAll(it) }
            (snapshot.get("purchasedTests") as? List<*>)?.let { addAll(it) }
            (snapshot.get("unlockedTests") as? List<*>)?.let { addAll(it) }
        }
        if (remotePurchasedList.isNotEmpty() || snapshot.contains("purchasedTestIds") || snapshot.contains("unlockedTests")) {
            val remotePurchasedSet = remotePurchasedList
                .mapNotNull { it?.toString()?.trim() }
                .filter { s -> s.isNotBlank() && s.lowercase(Locale.ROOT) !in lowerRevoked && (parsedExpiryMap[s] ?: 0L).let { exp -> exp == 0L || now < exp } }
                .toSet()
            _purchasedTestIds.value = remotePurchasedSet
            prefs.edit().putStringSet("purchased_test_ids_set", remotePurchasedSet).apply()
        }

        // 4. Sync Unlocked Folders (strictly filtering out revoked or expired)
        val remoteFolderList = buildList {
            (snapshot.get("unlockedFolderIds") as? List<*>)?.let { addAll(it) }
            (snapshot.get("unlockedFolders") as? List<*>)?.let { addAll(it) }
            (snapshot.get("unlockedFolderPaths") as? List<*>)?.let { addAll(it) }
            (snapshot.get("purchasedTestSeries") as? List<*>)?.let { addAll(it) }
            (snapshot.get("purchasedBatches") as? List<*>)?.let { addAll(it) }
            (snapshot.get("unlockedBatches") as? List<*>)?.let { addAll(it) }
        }
        if (remoteFolderList.isNotEmpty() || snapshot.contains("unlockedFolderIds") || snapshot.contains("purchasedBatches") || snapshot.contains("unlockedBatches")) {
            val remoteFolderSet = remoteFolderList
                .mapNotNull { it?.toString()?.trim() }
                .filter { s -> s.isNotBlank() && s.lowercase(Locale.ROOT) !in lowerRevoked && (parsedExpiryMap[s] ?: 0L).let { exp -> exp == 0L || now < exp } }
                .toSet()
            _unlockedFolderIds.value = remoteFolderSet
            prefs.edit().putStringSet("unlocked_folder_ids_set", remoteFolderSet).apply()
        }

        if (snapshot.contains("unlockAllTests") || snapshot.contains("allTestsUnlocked")) {
            val remoteUnlockAll = snapshot.getBoolean("unlockAllTests") == true || snapshot.getBoolean("allTestsUnlocked") == true
            if (remoteUnlockAll != _unlockAllTests.value) {
                _unlockAllTests.value = remoteUnlockAll
                prefs.edit().putBoolean("unlock_all_tests", remoteUnlockAll).apply()
            }
        }

        // 5. Restore diamonds from user_access_control / students / users snapshot if positive and local is 0
        val snapDiamondsExact = parseDocDiamondsExact(snapshot)
        if (snapDiamondsExact != null && snapDiamondsExact > 0.0 && _userDiamonds.value == 0) {
            val uid = getEffectiveUserId()
            val emailKey = resolveCurrentEmailKey()
            val adminReset = snapshot.getBoolean("adminResetDiamonds") == true
            val spentToZero = snapshot.getBoolean("diamondsSpentToZero") == true || wasScopedDiamondsSpentToZero(uid, emailKey)
            if (!adminReset && !spentToZero) {
                val remoteTs = snapshot.getSafeTimestamp("diamondsUpdatedAt").takeIf { it > 0L } ?: System.currentTimeMillis()
                saveScopedDiamondsState(
                    exact = snapDiamondsExact,
                    updatedAtMs = remoteTs,
                    uid = uid,
                    email = emailKey,
                    spentToZero = false
                )
                com.example.widget.WidgetHelper.updateAllWidgets(context)
            }
        }
    }

    fun isTestRevoked(testId: String, userDoc: com.google.firebase.firestore.DocumentSnapshot? = null): Boolean {
        val clean = testId.trim()
        if (clean.isBlank()) return false
        val now = System.currentTimeMillis()
        val localRevoked = _revokedTestIds.value
        if (clean in localRevoked || clean.lowercase(Locale.ROOT) in localRevoked.map { it.lowercase(Locale.ROOT) }) return true
        val doc = userDoc ?: _latestUserDocSnapshot.value
        val remoteRevoked = buildList {
            listOf("revokedBatches", "bannedBatches", "revokedItemIds", "revokedItems", "revokedTestIds", "revokedTests", "blockedBatchIds", "bannedFolderIds", "bannedTestIds").forEach { fieldName ->
                val raw = doc?.get(fieldName)
                if (raw is List<*>) raw.forEach { it?.toString()?.trim()?.let { s -> if (s.isNotBlank()) add(s) } }
                else if (raw is Map<*, *>) raw.filter { it.value == true || it.value == "true" || it.value == 1 || it.value == 1L }.keys.forEach { it?.toString()?.trim()?.let { s -> if (s.isNotBlank()) add(s) } }
            }
        }.map { it.lowercase(Locale.ROOT) }
        if (clean.lowercase(Locale.ROOT) in remoteRevoked) return true

        val exp = _accessExpiryTimestamps.value[clean] ?: 0L
        return exp in 1L..now
    }

    fun isFolderRevoked(folderIdOrPath: String, userDoc: com.google.firebase.firestore.DocumentSnapshot? = null): Boolean {
        val clean = folderIdOrPath.trim()
        if (clean.isBlank()) return false
        val now = System.currentTimeMillis()
        val localRevoked = _revokedFolderIds.value
        if (clean in localRevoked || clean.lowercase(Locale.ROOT) in localRevoked.map { it.lowercase(Locale.ROOT) }) return true
        val doc = userDoc ?: _latestUserDocSnapshot.value
        val remoteRevoked = buildList {
            listOf("revokedBatches", "bannedBatches", "revokedItemIds", "revokedItems", "revokedFolderIds", "revokedFolders", "revokedFolderPaths", "blockedBatchIds", "bannedFolderIds", "bannedTestIds").forEach { fieldName ->
                val raw = doc?.get(fieldName)
                if (raw is List<*>) raw.forEach { it?.toString()?.trim()?.let { s -> if (s.isNotBlank()) add(s) } }
                else if (raw is Map<*, *>) raw.filter { it.value == true || it.value == "true" || it.value == 1 || it.value == 1L }.keys.forEach { it?.toString()?.trim()?.let { s -> if (s.isNotBlank()) add(s) } }
            }
        }.map { it.lowercase(Locale.ROOT) }
        if (clean.lowercase(Locale.ROOT) in remoteRevoked) return true

        val exp = _accessExpiryTimestamps.value[clean] ?: 0L
        return exp in 1L..now
    }

    fun isItemValidityActive(key: String, userDoc: com.google.firebase.firestore.DocumentSnapshot? = null): Boolean {
        val now = System.currentTimeMillis()
        val remoteExpiryMap = userDoc?.get("accessExpiryTimestamps") as? Map<*, *>
        if (remoteExpiryMap != null && remoteExpiryMap.containsKey(key)) {
            val exp = when (val v = remoteExpiryMap[key]) {
                is Number -> v.toLong()
                is String -> v.toLongOrNull() ?: 0L
                is com.google.firebase.Timestamp -> v.toDate().time
                else -> 0L
            }
            return exp == 0L || now < exp
        }
        val localExp = _accessExpiryTimestamps.value[key]
        if (localExp != null) {
            return localExp == 0L || now < localExp
        }
        // Older grandfathered purchases default to active (lifetime access)
        return true
    }

    fun isTestPurchased(testId: String, userDoc: com.google.firebase.firestore.DocumentSnapshot? = null): Boolean {
        if (isTestRevoked(testId, userDoc)) return false
        val isVip = _unlockAllTests.value || userDoc?.getBoolean("unlockAllTests") == true || userDoc?.getBoolean("allTestsUnlocked") == true
        if (isVip) return true
        val remotePurchased = buildList {
            (userDoc?.get("purchasedTestIds") as? List<*>)?.let { addAll(it) }
            (userDoc?.get("purchasedTests") as? List<*>)?.let { addAll(it) }
            (userDoc?.get("unlockedTests") as? List<*>)?.let { addAll(it) }
        }.mapNotNull { it?.toString()?.trim() }
        val isPurchased = testId in _purchasedTestIds.value || testId in remotePurchased
        if (!isPurchased) return false
        return isItemValidityActive(testId, userDoc)
    }

    fun isFolderUnlocked(folderIdOrPath: String, userDoc: com.google.firebase.firestore.DocumentSnapshot? = null): Boolean {
        if (isFolderRevoked(folderIdOrPath, userDoc)) return false
        val isVip = _unlockAllTests.value || userDoc?.getBoolean("unlockAllTests") == true || userDoc?.getBoolean("allTestsUnlocked") == true
        if (isVip) return true
        if (folderIdOrPath.isBlank()) return false
        val clean = folderIdOrPath.trim()
        val set = _unlockedFolderIds.value
        val remoteFolders = buildList {
            (userDoc?.get("unlockedFolderIds") as? List<*>)?.let { addAll(it) }
            (userDoc?.get("unlockedFolders") as? List<*>)?.let { addAll(it) }
            (userDoc?.get("unlockedFolderPaths") as? List<*>)?.let { addAll(it) }
            (userDoc?.get("purchasedTestSeries") as? List<*>)?.let { addAll(it) }
            (userDoc?.get("purchasedBatches") as? List<*>)?.let { addAll(it) }
            (userDoc?.get("unlockedBatches") as? List<*>)?.let { addAll(it) }
        }.mapNotNull { it?.toString()?.trim() }
        val isUnlocked = clean in set || clean.lowercase(Locale.ROOT) in set.map { it.lowercase(Locale.ROOT) } ||
                         clean in remoteFolders || clean.lowercase(Locale.ROOT) in remoteFolders.map { it.lowercase(Locale.ROOT) }
        if (!isUnlocked) return false
        return isItemValidityActive(clean, userDoc)
    }

    private fun writeBatchUnlockToFirestore(
        folderIds: List<String>,
        folderPaths: List<String>,
        bundleTestIds: List<String>,
        diamondPriceSpent: Int = 0,
        expiryMillis: Long = 0L
    ) {
        val cleanFolderIds = folderIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val cleanFolderPaths = folderPaths.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val cleanTestIds = bundleTestIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()

        try {
            val uid = getEffectiveUserId()
            val emailKey = resolveCurrentEmailKey(explicitUid = uid)

            val entitlementMap = hashMapOf<String, Any>(
                "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
            )
            if (cleanFolderIds.isNotEmpty()) {
                entitlementMap["unlockedFolderIds"] = com.google.firebase.firestore.FieldValue.arrayUnion(*cleanFolderIds.toTypedArray())
                entitlementMap["purchasedTestSeries"] = com.google.firebase.firestore.FieldValue.arrayUnion(*cleanFolderIds.toTypedArray())
            }
            if (cleanFolderPaths.isNotEmpty()) {
                entitlementMap["unlockedFolderPaths"] = com.google.firebase.firestore.FieldValue.arrayUnion(*cleanFolderPaths.toTypedArray())
            }
            if (cleanTestIds.isNotEmpty()) {
                entitlementMap["purchasedTestIds"] = com.google.firebase.firestore.FieldValue.arrayUnion(*cleanTestIds.toTypedArray())
            }

            // Record expiry timestamp in accessExpiryTimestamps map
            val allKeys = (cleanFolderIds + cleanFolderPaths + cleanTestIds).distinct()
            if (allKeys.isNotEmpty()) {
                for (k in allKeys) {
                    entitlementMap["accessExpiryTimestamps.$k"] = expiryMillis
                }
                val localMap = _accessExpiryTimestamps.value.toMutableMap()
                for (k in allKeys) {
                    localMap[k] = expiryMillis
                }
                _accessExpiryTimestamps.value = localMap
                saveAccessExpiryToPrefs(localMap)
            }

            val userUpdateMap = HashMap<String, Any>(entitlementMap)
            val nowMs = System.currentTimeMillis()
            if (diamondPriceSpent > 0) {
                // spendDiamonds(diamondPriceSpent) has already deducted the exact amount from _userDiamonds & _userDiamondsExact!
                // Write the exact post-deduction balance instead of FieldValue.increment to prevent double-deduction or negative clamp to 0!
                userUpdateMap["diamonds"] = _userDiamonds.value
                userUpdateMap["diamondsExact"] = _userDiamondsExact.value
                userUpdateMap["diamondsV3Reset"] = true
                userUpdateMap["diamondsUpdatedAt"] = nowMs
                entitlementMap["diamonds"] = _userDiamonds.value
                entitlementMap["diamondsExact"] = _userDiamondsExact.value
                entitlementMap["diamondsUpdatedAt"] = nowMs
            }

            if (uid.isNotBlank()) {
                db.collection("users").document(uid).set(userUpdateMap, SetOptions.merge())
                db.collection("students").document(uid).set(entitlementMap, SetOptions.merge())
            }
            if (isValidRealEmail(emailKey)) {
                db.collection("user_access_control").document(emailKey).set(entitlementMap, SetOptions.merge())
            }
        } catch (_: Exception) {}
    }

    fun unlockFolderPurchase(
        folderIdOrPath: String,
        bundleFolderPath: String = "",
        bundleTestIds: List<String> = emptyList(),
        expiryMillis: Long = 0L
    ) {
        val clean = folderIdOrPath.trim()
        val cleanPath = bundleFolderPath.trim()
        val cleanTests = bundleTestIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (clean.isBlank() && cleanPath.isBlank() && cleanTests.isEmpty()) return

        val updatedFolders = _unlockedFolderIds.value.toMutableSet().apply {
            if (clean.isNotBlank()) add(clean)
            if (cleanPath.isNotBlank()) add(cleanPath)
        }
        _unlockedFolderIds.value = updatedFolders
        prefs.edit().putStringSet("unlocked_folder_ids_set", updatedFolders).apply()

        if (cleanTests.isNotEmpty()) {
            val updatedTests = _purchasedTestIds.value.toMutableSet().apply { addAll(cleanTests) }
            _purchasedTestIds.value = updatedTests
            prefs.edit().putStringSet("purchased_test_ids_set", updatedTests).apply()
        }

        syncUserDataToFirestore()
        writeBatchUnlockToFirestore(
            folderIds = listOfNotNull(clean.takeIf { it.isNotBlank() }),
            folderPaths = listOfNotNull(cleanPath.takeIf { it.isNotBlank() }, clean.takeIf { it.contains("/") }),
            bundleTestIds = cleanTests,
            diamondPriceSpent = 0,
            expiryMillis = expiryMillis
        )
    }

    fun unlockFolderWithDiamonds(
        folderIdsToUnlock: List<String>,
        diamondPrice: Int,
        bundleFolderPaths: List<String> = emptyList(),
        bundleTestIds: List<String> = emptyList(),
        expiryMillis: Long = 0L
    ): Boolean {
        val cleanIds = folderIdsToUnlock.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val cleanPaths = (bundleFolderPaths + cleanIds.filter { it.contains("/") }).map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val cleanTests = bundleTestIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanIds.isEmpty() && cleanPaths.isEmpty() && cleanTests.isEmpty()) return false
        if (diamondPrice > 0 && !spendDiamonds(diamondPrice)) return false

        val updatedFolders = _unlockedFolderIds.value.toMutableSet().apply {
            addAll(cleanIds)
            addAll(cleanPaths)
        }
        _unlockedFolderIds.value = updatedFolders
        prefs.edit().putStringSet("unlocked_folder_ids_set", updatedFolders).apply()

        if (cleanTests.isNotEmpty()) {
            val updatedTests = _purchasedTestIds.value.toMutableSet().apply { addAll(cleanTests) }
            _purchasedTestIds.value = updatedTests
            prefs.edit().putStringSet("purchased_test_ids_set", updatedTests).apply()
        }

        writeBatchUnlockToFirestore(
            folderIds = cleanIds,
            folderPaths = cleanPaths,
            bundleTestIds = cleanTests,
            diamondPriceSpent = diamondPrice,
            expiryMillis = expiryMillis
        )
        return true
    }

    fun unlockTestPurchase(
        testId: String,
        price: Int = 0,
        bundleTestIds: List<String> = emptyList(),
        bundleFolderId: String = "",
        bundleFolderPath: String = "",
        expiryMillis: Long = 0L
    ) {
        val cleanId = testId.trim()
        val allTestIds = (listOf(cleanId) + bundleTestIds).map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (allTestIds.isEmpty()) return

        val updatedTests = _purchasedTestIds.value.toMutableSet().apply { addAll(allTestIds) }
        _purchasedTestIds.value = updatedTests
        prefs.edit().putStringSet("purchased_test_ids_set", updatedTests).apply()

        val folderIds = listOfNotNull(bundleFolderId.trim().takeIf { it.isNotBlank() })
        val folderPaths = listOfNotNull(bundleFolderPath.trim().takeIf { it.isNotBlank() })
        if (folderIds.isNotEmpty() || folderPaths.isNotEmpty()) {
            val updatedFolders = _unlockedFolderIds.value.toMutableSet().apply {
                addAll(folderIds)
                addAll(folderPaths)
            }
            _unlockedFolderIds.value = updatedFolders
            prefs.edit().putStringSet("unlocked_folder_ids_set", updatedFolders).apply()
        }

        syncUserDataToFirestore()
        writeBatchUnlockToFirestore(
            folderIds = folderIds,
            folderPaths = folderPaths,
            bundleTestIds = allTestIds,
            diamondPriceSpent = 0,
            expiryMillis = expiryMillis
        )

        try {
            val uid = getEffectiveUserId()
            for (tid in allTestIds) {
                val data = hashMapOf(
                    "testId" to tid,
                    "purchasedAt" to Timestamp.now(),
                    "price" to price,
                    "expiryMillis" to expiryMillis,
                    "status" to "ACTIVE"
                )
                db.collection("users").document(uid).collection("purchased_tests").document(tid).set(data)
            }
        } catch (_: Exception) {}
    }

    fun unlockTestWithDiamonds(
        testId: String,
        diamondPrice: Int,
        bundleTestIds: List<String> = emptyList(),
        bundleFolderId: String = "",
        bundleFolderPath: String = "",
        expiryMillis: Long = 0L
    ): Boolean {
        val cleanId = testId.trim()
        val allTestIds = (listOf(cleanId) + bundleTestIds).map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (allTestIds.isEmpty()) return false
        if (diamondPrice > 0 && !spendDiamonds(diamondPrice)) return false

        val updatedTests = _purchasedTestIds.value.toMutableSet().apply { addAll(allTestIds) }
        _purchasedTestIds.value = updatedTests
        prefs.edit().putStringSet("purchased_test_ids_set", updatedTests).apply()

        val folderIds = listOfNotNull(bundleFolderId.trim().takeIf { it.isNotBlank() })
        val folderPaths = listOfNotNull(bundleFolderPath.trim().takeIf { it.isNotBlank() })
        if (folderIds.isNotEmpty() || folderPaths.isNotEmpty()) {
            val updatedFolders = _unlockedFolderIds.value.toMutableSet().apply {
                addAll(folderIds)
                addAll(folderPaths)
            }
            _unlockedFolderIds.value = updatedFolders
            prefs.edit().putStringSet("unlocked_folder_ids_set", updatedFolders).apply()
        }

        writeBatchUnlockToFirestore(
            folderIds = folderIds,
            folderPaths = folderPaths,
            bundleTestIds = allTestIds,
            diamondPriceSpent = diamondPrice,
            expiryMillis = expiryMillis
        )

        try {
            val uid = getEffectiveUserId()
            for (tid in allTestIds) {
                val data = hashMapOf(
                    "testId" to tid,
                    "purchasedAt" to Timestamp.now(),
                    "diamondPrice" to diamondPrice,
                    "expiryMillis" to expiryMillis,
                    "status" to "ACTIVE"
                )
                db.collection("users").document(uid).collection("purchased_tests").document(tid).set(data)
            }
        } catch (_: Exception) {}
        return true
    }

    fun creditPurchasedDiamonds(diamondsToAdd: Int, packageId: String = "", priceInr: Int = 0) {
        if (diamondsToAdd <= 0) return
        val nowMs = System.currentTimeMillis()
        lastLocalDiamondMutationMs = nowMs
        lastLocalAppearanceMutationMs = nowMs
        val uid = getEffectiveUserId()
        val emailKey = resolveCurrentEmailKey()
        val baseExact = maxOf(_userDiamondsExact.value, _userDiamonds.value.toDouble(), readScopedDiamondsExact(uid, emailKey))
        val newExact = (baseExact + diamondsToAdd.toDouble()).coerceAtLeast(0.0)
        val newInt = newExact.toInt().coerceAtLeast(0)
        saveScopedDiamondsState(
            exact = newExact,
            updatedAtMs = nowMs,
            uid = uid,
            email = emailKey,
            spentToZero = false
        )
        com.example.widget.WidgetHelper.updateAllWidgets(context)

        try {
            val diamondUpdate = hashMapOf<String, Any>(
                "diamonds" to newInt,
                "diamondsExact" to newExact,
                "diamondsSpentToZero" to false,
                "diamondsV3Reset" to true,
                "diamondsUpdatedAt" to nowMs,
                "lastDiamondPurchaseAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                "updatedAt" to nowMs
            )
            if (uid.isNotBlank()) {
                db.collection("users").document(uid).set(diamondUpdate, SetOptions.merge())
                db.collection("students").document(uid).set(diamondUpdate, SetOptions.merge())
            }
            if (isValidRealEmail(emailKey)) {
                db.collection("user_access_control").document(emailKey).set(diamondUpdate, SetOptions.merge())
            }
        } catch (_: Exception) {}
    }

    val testEngine = MockTestEngine(context, prefs)

    // Test Attempts History Persistence (loaded asynchronously in init to keep constructor fast)
    private val _testAttempts = MutableStateFlow<List<TestAttemptRecord>>(emptyList())
    val testAttempts: StateFlow<List<TestAttemptRecord>> = _testAttempts.asStateFlow()

    private fun loadSavedTestAttempts(): List<TestAttemptRecord> {
        val jsonStr = prefs.getString("saved_test_attempts_json", null) ?: return emptyList()
        return try {
            val array = JSONArray(jsonStr)
            val list = mutableListOf<TestAttemptRecord>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val testIdVal = obj.optString("testId", "").trim()
                val totalQs = obj.optInt("totalQuestions", 0)
                if (testIdVal.isBlank() || totalQs <= 0) continue

                val answersObj = obj.optJSONObject("userAnswers") ?: JSONObject()
                val answersMap = mutableMapOf<String, Int>()
                answersObj.keys().forEach { k -> answersMap[k] = answersObj.optInt(k, 0) }

                val scoreVal = obj.optDouble("score", obj.optDouble("finalScore", 0.0)).let {
                    if (it.isNaN()) 0.0 else it
                }
                val correctCountVal = obj.optInt("correctCount", 0)
                val incorrectCountVal = obj.optInt("incorrectCount", obj.optInt("wrongCount", 0))
                val unattemptedCountVal = obj.optInt("unattemptedCount", (totalQs - correctCountVal - incorrectCountVal).coerceAtLeast(0))

                // Filter out legacy false 0-score unattempted records that were created without any answered question
                if (correctCountVal == 0 && incorrectCountVal == 0 && answersMap.isEmpty() && scoreVal <= 0.0 && !obj.optBoolean("explicitlySubmittedEmpty", false)) {
                    continue
                }

                val marksPerQ = obj.optDouble("marksPerCorrect", obj.optDouble("positiveMarks", 1.0)).let {
                    if (it.isNaN() || it <= 0.0) 1.0 else it
                }
                val negMarks = obj.optDouble("negativeMarks", 0.0).let {
                    if (it.isNaN() || it < 0.0) 0.0 else it
                }
                val maxMarksVal = obj.optDouble("maxMarks", obj.optDouble("totalMarks", (totalQs * marksPerQ).coerceAtLeast(1.0))).let {
                    if (it.isNaN() || it <= 0.0) (totalQs * marksPerQ).coerceAtLeast(1.0) else it
                }
                val pctVal = obj.optDouble("percentage", if (maxMarksVal > 0.0) ((scoreVal / maxMarksVal) * 100.0).coerceIn(0.0, 100.0) else 0.0)
                val posScoreVal = obj.optDouble("positiveScore", correctCountVal * marksPerQ)
                val negPenaltyVal = obj.optDouble("negativePenalty", incorrectCountVal * negMarks)
                val timeSpentVal = obj.optInt("timeSpentSeconds", obj.optInt("timeTakenSeconds", 0))
                val minRealisticSeconds = (totalQs * 2).coerceAtLeast(15)
                val isSuspectedCheatVal = obj.optBoolean("isSuspectedCheat", timeSpentVal < minRealisticSeconds && pctVal > 85.0)

                list.add(
                    TestAttemptRecord(
                        attemptId = obj.optString("attemptId", "att_$i"),
                        testId = testIdVal,
                        testTitle = obj.optString("testTitle", "Test"),
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                        dateFormatted = obj.optString("dateFormatted", "Recent"),
                        score = scoreVal,
                        totalQuestions = totalQs,
                        correctCount = correctCountVal,
                        incorrectCount = incorrectCountVal,
                        unattemptedCount = unattemptedCountVal,
                        accuracyPercentage = obj.optInt("accuracyPercentage", obj.optInt("accuracy", 0)),
                        timeSpentSeconds = timeSpentVal,
                        language = obj.optString("language", "English"),
                        userAnswers = answersMap,
                        maxMarks = maxMarksVal,
                        marksPerCorrect = marksPerQ,
                        negativeMarks = negMarks,
                        subject = obj.optString("subject", ""),
                        topic = obj.optString("topic", ""),
                        attemptNumber = obj.optInt("attemptNumber", 1).coerceAtLeast(1),
                        percentage = pctVal,
                        positiveScore = posScoreVal,
                        negativePenalty = negPenaltyVal,
                        isSuspectedCheat = isSuspectedCheatVal
                    )
                )
            }
            list
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    init {
        // Priority 0 (Testbook-Style Instant Cache-First Startup):
        // Populate _fileSystemNodes and test catalog from LocalEncryptedCacheManager BEFORE making any network calls,
        // and set _isHomeCatalogReady.value = true immediately so SplashScreen finishes in 600ms without freezing or waiting on network round-trips.
        try {
            LocalEncryptedCacheManager.init(context)
            val cachedBundle = LocalEncryptedCacheManager.loadCacheBundle()
            if (cachedBundle != null) {
                startupCachedBundle = cachedBundle
                if (_deletedItemsRegistrySet.value.isEmpty() && cachedBundle.deletedItems.isNotEmpty()) {
                    _deletedItemsRegistrySet.value = cachedBundle.deletedItems
                    FolderStructureSyncService.liveDeletedRegistryIds = cachedBundle.deletedItems
                }
                if (_examFoldersGlobalLockMap.value.isEmpty() && cachedBundle.examFoldersLockMap.isNotEmpty()) {
                    _examFoldersGlobalLockMap.value = cachedBundle.examFoldersLockMap
                }
                if (cachedBundle.fileSystemNodes.isNotEmpty()) {
                    val delIds = cachedBundle.deletedItems
                    val filteredNodes = cachedBundle.fileSystemNodes.filterNot { n ->
                        val cleanId = n.id.trim().lowercase(java.util.Locale.ROOT)
                        val cleanTitle = cleanSlug(n.title)
                        (!FolderStructureSyncService.isGenericLeafOrFormatSlug(cleanId) && cleanId in delIds) ||
                            (!FolderStructureSyncService.isGenericLeafOrFormatSlug(cleanTitle) && cleanTitle in delIds)
                    }
                    _fileSystemNodes.value = filteredNodes
                    updateActiveExamCategories(filteredNodes, _selectedGoalCategory.value)
                    updateActiveSubjectCategories(filteredNodes)
                }
                if (cachedBundle.approvedTests.isNotEmpty()) {
                    FolderStructureSyncService.updateCachedTests(cachedBundle.approvedTests)
                }
            }
        } catch (e: Throwable) {
            android.util.Log.w("AppRepository", "Error loading encrypted cache on startup: ${e.message}")
        } finally {
            repoScope.launch(Dispatchers.Default) {
                kotlinx.coroutines.delay(1000L)
                _isHomeCatalogReady.value = true
            }
        }

        // Priority 1: Run background server synchronization asynchronously on Dispatchers.IO so the UI thread stays 100% free at 60 FPS
        repoScope.launch(Dispatchers.IO) {
            try {
                startListeningToFileSystem()
                startListeningToPaymentConfig()
                startListeningToStudyRewardConfig()
                startForegroundStudyUsageTicker()
                registerOfflineAttemptSyncNetworkObserver()
                flushPendingOfflineTestAttempts()
            } catch (e: Throwable) {
                android.util.Log.w("AppRepository", "startListeningToFileSystem error: ${e.message}")
            }
        }

        // Priority 2: Load local saved attempts & session state on background thread so UI thread is never blocked
        repoScope.launch(Dispatchers.IO) {
            try {
                val localAttempts = loadSavedTestAttempts()
                if (localAttempts.isNotEmpty() && _testAttempts.value.isEmpty()) {
                    _testAttempts.value = localAttempts
                }
            } catch (_: Throwable) {}

            try {
                val activeProjectId = try {
                    com.google.firebase.FirebaseApp.getInstance().options.projectId?.takeIf { it.isNotBlank() }
                        ?: try {
                            val resId = context.resources.getIdentifier("project_id", "string", context.packageName)
                            if (resId != 0) context.getString(resId).takeIf { it.isNotBlank() } else null
                        } catch (_: Throwable) { null }
                        ?: ""
                } catch (_: Throwable) {
                    ""
                }
                if (activeProjectId.isNotBlank()) {
                    val lastProjectId = prefs.getString("connected_firebase_project_id", null)
                    if (lastProjectId != activeProjectId) {
                        prefs.edit()
                            .putString("connected_firebase_project_id", activeProjectId)
                            .putBoolean("has_assigned_sequential_uid", false)
                            .remove("custom_ad_banners_json")
                            .apply()
                    }
                }
            } catch (_: Throwable) {}

            try {
                com.example.util.GoogleAuthHelper.initSession(context)
            } catch (_: Throwable) {}

            try {
                if (!_isGuestMode.value || com.example.util.GoogleAuthHelper.isLoggedIn) {
                    startUserAccessControlRealtimeListener(
                        rawEmail = resolveCurrentEmailKey(),
                        rawUid = getEffectiveUserId()
                    )
                }
            } catch (e: Throwable) {
                android.util.Log.w("AppRepository", "init accessControlListener error: ${e.message}")
            }

            if (!_isGuestMode.value || com.example.util.GoogleAuthHelper.isLoggedIn) {
                try {
                    val email = resolveCurrentEmailKey()
                    val authUid = com.example.util.GoogleAuthHelper.currentUser?.uid
                    val resolvedUid = resolveAndMigrateSequentialUid(
                        email = email,
                        authUid = authUid,
                        handle = _userHandle.value
                    )
                    reloadScopedStreakForUid(resolvedUid)
                    recordDailyLogin()
                    ensureHistoricalStreakDatesForHighest()
                } catch (e: Throwable) {
                    android.util.Log.w("AppRepository", "recordDailyLogin error: ${e.message}")
                }
            }

            try {
                fetchTestAttemptsFromFirestore()
            } catch (e: Throwable) {
                android.util.Log.w("AppRepository", "fetchTestAttemptsFromFirestore error: ${e.message}")
            }

            // Stagger non-critical background listeners so initial UI & folder rendering is 100% lag-free
            kotlinx.coroutines.delay(400L)

            try {
                startListeningToUserData()
            } catch (e: Throwable) {
                android.util.Log.w("AppRepository", "startListeningToUserData error: ${e.message}")
            }

            try {
                startListeningToFirestoreUsers()
                startListeningToAllAcceptedChatsForNotifications()
            } catch (e: Throwable) {
                android.util.Log.w("AppRepository", "startListeningToFirestoreUsers error: ${e.message}")
            }

            try {
                val db = this@AppRepository.db

                // Real-time App Version Control & Force Update Listener
                val processVersionDoc: (com.google.firebase.firestore.DocumentSnapshot?) -> Unit = { doc ->
                    if (doc != null && doc.exists()) {
                        repoScope.launch(Dispatchers.Default) {
                            val (installedCode, installedName) = resolveInstalledVersionPair()
                            val minCode = (doc.get("minRequiredVersionCode") as? Number)?.toInt()
                                ?: (doc.get("minVersionCode") as? Number)?.toInt()
                                ?: (doc.get("minimumVersionCode") as? Number)?.toInt()
                                ?: (doc.get("requiredVersionCode") as? Number)?.toInt()
                                ?: doc.getString("minRequiredVersionCode")?.trim()?.toIntOrNull()
                                ?: doc.getString("minVersionCode")?.trim()?.toIntOrNull()
                                ?: installedCode

                            val latestCode = (doc.get("latestVersionCode") as? Number)?.toInt()
                                ?: (doc.get("versionCode") as? Number)?.toInt()
                                ?: (doc.get("currentVersionCode") as? Number)?.toInt()
                                ?: doc.getString("latestVersionCode")?.trim()?.toIntOrNull()
                                ?: doc.getString("versionCode")?.trim()?.toIntOrNull()
                                ?: minCode

                            val rawLatestName = (doc.getString("latestVersionName")
                                ?: doc.getString("versionName")
                                ?: doc.getString("latestVersion")
                                ?: doc.getString("version")
                                ?: if (latestCode > installedCode) "$latestCode.0" else installedName).trim()

                            // If Firestore contains a legacy 2.x or 1.x version from old testing, normalize to current 0.0.1 baseline
                            val latestName = if (rawLatestName.startsWith("2.") || rawLatestName.startsWith("1.")) {
                                installedName
                            } else {
                                rawLatestName
                            }

                            val forceFlag = doc.getBoolean("forceUpdate")
                                ?: doc.getBoolean("isForceUpdate")
                                ?: doc.getBoolean("mandatoryUpdate")
                                ?: doc.getBoolean("blockOldVersions")
                                ?: (minCode > installedCode)

                            val rawBlocked = doc.get("blockedVersions") ?: doc.get("disabledVersions")
                            val blockedList = when (rawBlocked) {
                                is List<*> -> rawBlocked.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                                is String -> rawBlocked.split(",").mapNotNull { it.trim().takeIf { s -> s.isNotEmpty() } }
                                else -> emptyList()
                            }

                            val rawWhatsNew = doc.get("whatsNew") ?: doc.get("releaseNotes") ?: doc.get("features")
                            val whatsNewList = when (rawWhatsNew) {
                                is List<*> -> rawWhatsNew.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                                is String -> rawWhatsNew.split("\n", "•").mapNotNull { it.trim().takeIf { s -> s.isNotEmpty() } }
                                else -> emptyList()
                            }

                            val title = (doc.getString("updateTitle")
                                ?: doc.getString("title")
                                ?: "New Update Available! 🚀").trim()

                            val message = (doc.getString("updateMessage")
                                ?: doc.getString("message")
                                ?: doc.getString("description")
                                ?: "AceYourExam ka naya version (v$latestName) launch ho chuka hai! Naye features, security updates aur latest test series ke liye abhi app update karein. Purana version ab band kar diya gaya hai.").trim()

                            val playStoreUrl = (doc.getString("updateUrl")
                                ?: doc.getString("playStoreUrl")
                                ?: doc.getString("storeUrl")
                                ?: doc.getString("downloadUrl")
                                ?: doc.getString("link")
                                ?: "https://play.google.com/store/apps/details?id=com.aistudio.aceyourexam.kqrzvw").trim().ifBlank {
                                "https://play.google.com/store/apps/details?id=com.aistudio.aceyourexam.kqrzvw"
                            }

                            val apkDirectUrl = (doc.getString("apkDirectUrl")
                                ?: doc.getString("apkUrl")
                                ?: doc.getString("directDownloadUrl")
                                ?: "").trim()

                            val newState = AppVersionControlState(
                                currentVersionCode = installedCode,
                                currentVersionName = installedName,
                                minRequiredVersionCode = minCode,
                                latestVersionCode = maxOf(latestCode, minCode),
                                latestVersionName = latestName,
                                forceUpdate = forceFlag,
                                blockedVersions = blockedList,
                                updateTitle = title,
                                updateMessage = message,
                                whatsNew = if (whatsNewList.isNotEmpty()) whatsNewList else listOf(
                                    "✨ New Exam Tests & Real-Time Folder Sync",
                                    "💎 Improved Study Timer & Diamond Rewards",
                                    "🔒 Enhanced Paid Test Security & Faster Performance"
                                ),
                                updateUrl = playStoreUrl,
                                apkDirectUrl = apkDirectUrl
                            )
                            _appVersionControlState.value = newState
                            persistVersionControlState(newState)
                        }
                    }
                }

                val versionControlRef = db.collection("app_config").document("version_control")
                versionControlRef.addSnapshotListener { doc, _ -> processVersionDoc(doc) }

                // Seed/Normalize app_config/version_control so AdminX and AceYourExam are synchronized to 0.0.1
                versionControlRef.get().addOnSuccessListener { doc ->
                    val (installedCode, installedName) = resolveInstalledVersionPair()
                    val remoteName = doc?.getString("latestVersionName")?.trim() ?: ""
                    val isLegacyDoc = remoteName.startsWith("2.") || remoteName.startsWith("1.") || doc == null || !doc.exists()

                    if (isLegacyDoc) {
                        val seedData = mapOf(
                            "minRequiredVersionCode" to 1,
                            "latestVersionCode" to installedCode,
                            "latestVersionName" to installedName,
                            "forceUpdate" to false,
                            "blockedVersions" to emptyList<String>(),
                            "updateTitle" to "AceYourExam v$installedName",
                            "updateMessage" to "AceYourExam ka naya version (v$installedName) launch ho chuka hai! Naye features, security updates aur latest test series ke liye app taiyaar hai.",
                            "whatsNew" to listOf(
                                "✨ Real-Time Test Series Sync",
                                "💎 Study Timer & Diamond Rewards",
                                "🔒 Safe & Secure Google Play Updates"
                            ),
                            "updateUrl" to "https://play.google.com/store/apps/details?id=com.aistudio.aceyourexam.kqrzvw",
                            "apkDirectUrl" to "",
                            "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                        )
                        versionControlRef.set(seedData, com.google.firebase.firestore.SetOptions.merge())
                        db.collection("app_settings").document("version_control").set(seedData, com.google.firebase.firestore.SetOptions.merge())
                    }
                }

                val processBanners: (com.google.firebase.firestore.QuerySnapshot?) -> Unit = { snapshot ->
                    if (snapshot != null && !snapshot.isEmpty) {
                        repoScope.launch(Dispatchers.Default) {
                            val remoteBanners = mutableListOf<AdBanner>()
                            for (doc in snapshot.documents) {
                                val id = doc.id
                                val title = doc.getString("title") ?: doc.getString("name") ?: ""
                                val subtitle = doc.getString("subtitle") ?: doc.getString("description") ?: ""
                                val imageUrl = (doc.getString("imageUrl")
                                    ?: doc.getString("photoUrl")
                                    ?: doc.getString("photo")
                                    ?: doc.getString("pic")
                                    ?: doc.getString("image")
                                    ?: doc.getString("bannerUrl")
                                    ?: doc.getString("bannerPic")
                                    ?: doc.getString("img")
                                    ?: doc.getString("image_url"))?.takeIf { it.isNotBlank() }
                                val actionUrl = doc.getString("actionUrl")
                                    ?: doc.getString("targetUrl")
                                    ?: doc.getString("link")
                                    ?: doc.getString("url")
                                    ?: doc.getString("action_url")
                                    ?: doc.getString("clickUrl")
                                    ?: "mock_tests"
                                val badgeText = doc.getString("badgeText") ?: doc.getString("badge") ?: "FEATURED"
                                val startColor = doc.getLong("bgGradientStart") ?: 0xFF0F4739
                                val endColor = doc.getLong("bgGradientEnd") ?: 0xFF10392D
                                remoteBanners.add(
                                    AdBanner(
                                        id = id,
                                        title = title,
                                        subtitle = subtitle,
                                        imageUrl = imageUrl,
                                        actionUrl = actionUrl,
                                        badgeText = badgeText,
                                        bgGradientStart = startColor,
                                        bgGradientEnd = endColor
                                    )
                                )
                            }
                            if (remoteBanners.isNotEmpty()) {
                                _adBanners.value = remoteBanners
                                persistAdBanners(remoteBanners)
                            }
                        }
                    }
                }
                db.collection("hero_banners").addSnapshotListener { s, _ -> processBanners(s) }
                db.collection("home_banners").addSnapshotListener { s, _ -> processBanners(s) }
                db.collection("banners").addSnapshotListener { s, _ -> processBanners(s) }

                // Real-time Notice Board listener (merges AdminX notices + auto-generated Test & Folder notices)
                val adminNoticesMap = java.util.concurrent.ConcurrentHashMap<String, NoticeItem>()
                val autoContentNoticesMap = java.util.concurrent.ConcurrentHashMap<String, NoticeItem>()

                fun publishMergedNotices() {
                    val merged = (adminNoticesMap.values + autoContentNoticesMap.values)
                        .filter { it.id !in setOf("n1", "n2", "n3", "n4") }
                        .distinctBy { it.id }
                        .sortedByDescending { it.timestampMillis }
                        .take(80)
                    _noticesFlow.value = merged
                    persistNotices(merged)
                }

                val processNotices: (String, com.google.firebase.firestore.QuerySnapshot?) -> Unit = { sourcePrefix, snapshot ->
                    if (snapshot != null) {
                        repoScope.launch(Dispatchers.Default) {
                            val currentSourceIds = mutableSetOf<String>()
                            for (doc in snapshot.documents) {
                                val isActive = doc.getBoolean("isActive") ?: doc.getBoolean("active") ?: true
                                val isDeleted = doc.getBoolean("isDeleted") ?: doc.getBoolean("deleted") ?: false
                                if (!isActive || isDeleted) continue

                                val key = "${sourcePrefix}_${doc.id}"
                                currentSourceIds.add(key)
                                val title = (doc.getString("title") ?: doc.getString("name") ?: doc.getString("heading") ?: "Official Notice").trim()
                                val description = (doc.getString("description") ?: doc.getString("message") ?: doc.getString("body") ?: doc.getString("content") ?: "").trim()
                                val rawCat = doc.getString("category") ?: doc.getString("type") ?: "Notice"
                                val category = normalizeNoticeCategory(rawCat)
                                val isUrgent = doc.getBoolean("isUrgent") ?: doc.getBoolean("urgent") ?: doc.getBoolean("important") ?: false
                                val link = (doc.getString("link") ?: doc.getString("url") ?: doc.getString("targetUrl") ?: doc.getString("actionUrl"))?.takeIf { it.isNotBlank() }
                                val timeMillis = try {
                                    doc.getTimestamp("timestamp")?.toDate()?.time
                                        ?: doc.getTimestamp("createdAt")?.toDate()?.time
                                        ?: doc.getTimestamp("updatedAt")?.toDate()?.time
                                        ?: (doc.get("timestampMillis") as? Number)?.toLong()
                                        ?: (doc.get("createdAtMillis") as? Number)?.toLong()
                                        ?: System.currentTimeMillis()
                                } catch (_: Exception) { System.currentTimeMillis() }
                                val dateStr = doc.getString("date")?.takeIf { it.isNotBlank() }
                                    ?: SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date(timeMillis))

                                adminNoticesMap[key] = NoticeItem(
                                    id = doc.id,
                                    title = title,
                                    date = dateStr,
                                    category = category,
                                    description = description,
                                    isUrgent = isUrgent,
                                    link = link,
                                    timestampMillis = timeMillis
                                )
                            }
                            val toRemove = adminNoticesMap.keys.filter { it.startsWith("${sourcePrefix}_") && it !in currentSourceIds }
                            toRemove.forEach { adminNoticesMap.remove(it) }
                            publishMergedNotices()
                        }
                    }
                }
                db.collection("notices").addSnapshotListener { s, _ -> processNotices("notices", s) }
                db.collection("notifications").addSnapshotListener { s, _ -> processNotices("notifications", s) }
                db.collection("announcements").addSnapshotListener { s, _ -> processNotices("announcements", s) }

                // Auto-generate real-time Test & Folder notices from live Firestore tests & folders
                val processAutoTestNotices: (String, com.google.firebase.firestore.QuerySnapshot?) -> Unit = { prefix, snapshot ->
                    if (snapshot != null) {
                        repoScope.launch(Dispatchers.Default) {
                            val seenKeys = mutableSetOf<String>()
                            for (doc in snapshot.documents) {
                                if (!FolderStructureSyncService.isDocApproved(doc)) continue
                                val title = (doc.getString("title") ?: doc.getString("testTitle") ?: doc.getString("name") ?: "").trim()
                                if (title.isBlank()) continue
                                val examName = (doc.getString("examName") ?: doc.getString("category") ?: doc.getString("folderName") ?: "Competitive Exam").trim()
                                val totalQ = (doc.get("totalQuestions") as? Number)?.toInt()
                                    ?: (doc.get("questionCount") as? Number)?.toInt()
                                    ?: (doc.get("questions") as? List<*>)?.size ?: 0
                                val durationMin = (doc.get("durationMinutes") as? Number)?.toInt()
                                    ?: (doc.get("duration") as? Number)?.toInt() ?: 0
                                val timeMillis = try {
                                    doc.getTimestamp("updatedAt")?.toDate()?.time
                                        ?: doc.getTimestamp("createdAt")?.toDate()?.time
                                        ?: (doc.get("updatedAt") as? Number)?.toLong()
                                        ?: (doc.get("createdAt") as? Number)?.toLong()
                                        ?: (doc.get("timestamp") as? Number)?.toLong()
                                        ?: 0L
                                } catch (_: Exception) { 0L }
                                val effectiveTime = if (timeMillis > 0L) timeMillis else System.currentTimeMillis() - 3600_000L
                                val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(effectiveTime))
                                val key = "auto_test_${doc.id}"
                                seenKeys.add(key)
                                val detailsParts = mutableListOf<String>()
                                if (examName.isNotBlank()) detailsParts.add("Folder: $examName")
                                if (totalQ > 0) detailsParts.add("$totalQ Questions")
                                if (durationMin > 0) detailsParts.add("$durationMin Mins")
                                val desc = "New Test Uploaded: \"$title\" (${detailsParts.joinToString(" • ")}). Open the exam folder to attempt now!"

                                autoContentNoticesMap[key] = NoticeItem(
                                    id = key,
                                    title = "New Test Live: $title",
                                    date = dateStr,
                                    category = "Test",
                                    description = desc,
                                    isUrgent = false,
                                    link = null,
                                    timestampMillis = effectiveTime
                                )
                            }
                            if (prefix == "tests") {
                                publishMergedNotices()
                            } else {
                                publishMergedNotices()
                            }
                        }
                    }
                }
                // In-Memory Real-Time Notice Generator from local encrypted/cached tests & folders (0 Firestore reads!)
                repoScope.launch(Dispatchers.Default) {
                    FolderStructureSyncService.cachedApprovedTestItems.collect { testItems ->
                        for (test in testItems) {
                            val key = "auto_test_${test.id}"
                            val examName = test.folderName.ifBlank { test.subject }.ifBlank { "Competitive Exam" }
                            val totalQ = test.questions
                            val durationMin = test.durationMinutes
                            val timeMillis = System.currentTimeMillis() - 3600_000L
                            val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(timeMillis))
                            val detailsParts = mutableListOf<String>()
                            if (examName.isNotBlank()) detailsParts.add("Folder: $examName")
                            if (totalQ > 0) detailsParts.add("$totalQ Questions")
                            if (durationMin > 0) detailsParts.add("$durationMin Mins")
                            val desc = "New Test Uploaded: \"${test.title}\" (${detailsParts.joinToString(" • ")}). Open the exam folder to attempt now!"

                            autoContentNoticesMap[key] = NoticeItem(
                                id = key,
                                title = "New Test Live: ${test.title}",
                                date = dateStr,
                                category = "Test",
                                description = desc,
                                isUrgent = false,
                                link = null,
                                timestampMillis = timeMillis
                            )
                        }
                        publishMergedNotices()
                    }
                }

                repoScope.launch(Dispatchers.Default) {
                    _fileSystemNodes.collect { nodes ->
                        for (node in nodes) {
                            if (node.level > 3) continue
                            val key = "auto_folder_${node.id}"
                            val folderName = node.title
                            val sectionName = node.sectionTitle.ifBlank { "Exam Folder" }
                            val timeMillis = System.currentTimeMillis() - 7200_000L
                            val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(timeMillis))
                            val desc = "Exam Folder \"$folderName\" is available under $sectionName with updated test series, PYQs, and study materials."

                            autoContentNoticesMap[key] = NoticeItem(
                                id = key,
                                title = "Folder Updated: $folderName",
                                date = dateStr,
                                category = "Folder",
                                description = desc,
                                isUrgent = false,
                                link = null,
                                timestampMillis = timeMillis
                            )
                        }
                        publishMergedNotices()
                    }
                }

                // Real-time Video Sessions listener
                val processVideos: (com.google.firebase.firestore.QuerySnapshot?) -> Unit = { snapshot ->
                    if (snapshot != null && !snapshot.isEmpty) {
                        repoScope.launch(Dispatchers.Default) {
                            val list = mutableListOf<VideoSessionItem>()
                            for (doc in snapshot.documents) {
                                val id = doc.id
                                val title = doc.getString("title") ?: doc.getString("name") ?: "Video Lecture"
                                val videoUrl = (doc.getString("videoUrl") ?: doc.getString("link") ?: doc.getString("url") ?: doc.getString("videoLink") ?: "").trim()
                                val thumbnailUrl = (doc.getString("thumbnailUrl") ?: doc.getString("pic") ?: doc.getString("photo") ?: doc.getString("imageUrl") ?: doc.getString("image") ?: "").trim()
                                val duration = (doc.getString("duration") ?: doc.getString("time") ?: "").trim()
                                val subject = (doc.getString("subject") ?: doc.getString("section") ?: "General").trim()
                                val instructor = (doc.getString("instructor") ?: doc.getString("teacher") ?: doc.getString("faculty") ?: "Faculty").trim()
                                val timeMillis = doc.getSafeTimestamp("createdAt").takeIf { it > 0L }
                                    ?: doc.getSafeTimestamp("createdAtMillis").takeIf { it > 0L }
                                    ?: System.currentTimeMillis()

                                if (videoUrl.isNotBlank() || title.isNotBlank()) {
                                    list.add(
                                        VideoSessionItem(
                                            id = id,
                                            title = title,
                                            videoUrl = videoUrl,
                                            thumbnailUrl = thumbnailUrl,
                                            duration = duration,
                                            subject = subject,
                                            instructor = instructor,
                                            createdAtMillis = timeMillis
                                        )
                                    )
                                }
                            }
                            if (list.isNotEmpty()) {
                                val sorted = list.sortedByDescending { it.createdAtMillis }
                                _videoSessionsFlow.value = sorted
                                persistVideoSessions(sorted)
                            }
                        }
                    }
                }
                db.collection("video_sessions").addSnapshotListener { s, _ -> processVideos(s) }
                db.collection("videos").addSnapshotListener { s, _ -> processVideos(s) }

                // Start live content notifiers & daily target notifications
                startNewContentAutoNotifier()
                startDailyStudyNotificationScheduler()
            } catch (_: Throwable) {}
        }
    }

    private fun persistNotices(list: List<NoticeItem>) {
        try {
            val arr = JSONArray()
            for (item in list.take(50)) {
                val obj = JSONObject()
                obj.put("id", item.id)
                obj.put("title", item.title)
                obj.put("date", item.date)
                obj.put("category", item.category)
                obj.put("description", item.description)
                obj.put("isUrgent", item.isUrgent)
                obj.put("link", item.link ?: "")
                obj.put("timestampMillis", item.timestampMillis)
                arr.put(obj)
            }
            prefs.edit().putString("cached_notices_json", arr.toString()).apply()
        } catch (_: Exception) {}
    }

    private fun persistVideoSessions(list: List<VideoSessionItem>) {
        try {
            val arr = JSONArray()
            for (item in list.take(50)) {
                val obj = JSONObject()
                obj.put("id", item.id)
                obj.put("title", item.title)
                obj.put("videoUrl", item.videoUrl)
                obj.put("thumbnailUrl", item.thumbnailUrl)
                obj.put("duration", item.duration)
                obj.put("subject", item.subject)
                obj.put("instructor", item.instructor)
                obj.put("createdAtMillis", item.createdAtMillis)
                arr.put(obj)
            }
            prefs.edit().putString("cached_video_sessions_json", arr.toString()).apply()
        } catch (_: Exception) {}
    }

    fun recordAppActivity() {
        prefs.edit().putLong("last_app_active_millis", System.currentTimeMillis()).apply()
    }

    fun addNoticeInternal(
        title: String,
        category: String,
        description: String,
        isUrgent: Boolean = false,
        link: String? = null
    ) {
        val newNotice = NoticeItem(
            id = "local_${System.currentTimeMillis()}",
            title = title,
            date = "Just now",
            category = category,
            description = description,
            isUrgent = isUrgent,
            link = link,
            timestampMillis = System.currentTimeMillis()
        )
        val updated = (listOf(newNotice) + _noticesFlow.value.filter { it.title != title }).take(50)
        _noticesFlow.value = updated
        persistNotices(updated)
    }

    private fun startNewContentAutoNotifier() {
        // Handled locally via existing snapshot listeners without attaching duplicate Firestore listeners
        // or writing notice documents back to Firestore on every snapshot event.
    }

    private fun startDailyStudyNotificationScheduler() {
        // Automatic background notification loop disabled so opening the app never triggers unwanted vibrations or popups.
    }

    private fun checkAndSendStudyNotifications() {
        val now = System.currentTimeMillis()
        val cal = java.util.Calendar.getInstance()
        val currentHour = cal.get(java.util.Calendar.HOUR_OF_DAY)
        val todayDateStr = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(now))

        val targetMin = _dailyStudyTargetMinutes.value.coerceAtLeast(15)
        val studiedMin = _todayStudyMinutes.value
        val remainingMin = (targetMin - studiedMin).coerceAtLeast(0)

        val lastActiveTime = prefs.getLong("last_app_active_millis", now)
        val lastNotifTime = prefs.getLong("last_study_notif_sent_time", 0L)
        val morningSentDate = prefs.getString("morning_6am_notif_date", "")
        val nightSentDate = prefs.getString("night_10pm_notif_date", "")

        // 1. 30 Minutes after last app session:
        val inactiveDuration = now - lastActiveTime
        if (inactiveDuration in (30 * 60 * 1000L)..(45 * 60 * 1000L)) {
            val last30mSent = prefs.getLong("last_30m_inactivity_notif_time", 0L)
            if (now - last30mSent > 2 * 60 * 60 * 1000L) { // at least 2 hours apart
                prefs.edit().putLong("last_30m_inactivity_notif_time", now).apply()
                NotificationHelper.sendNotification(
                    context = context,
                    title = "⚡ Study Target Reminder!",
                    message = "You took a break 30 mins ago. You have studied $studiedMin mins today with $remainingMin mins remaining! Start a 15-min focus session!",
                    channelId = NotificationHelper.CHANNEL_REMINDERS
                )
                return
            }
        }

        // 2. 6:00 AM Morning Motivation:
        if (currentHour == 6 && morningSentDate != todayDateStr) {
            prefs.edit().putString("morning_6am_notif_date", todayDateStr).apply()
            NotificationHelper.sendNotification(
                context = context,
                title = "🔥 Good Morning! Let's crush today's study target!",
                message = "Today's study target is $targetMin minutes. Consistency is the key to success—start now!",
                channelId = NotificationHelper.CHANNEL_REMINDERS
            )
            return
        }

        // 3. 10:00 PM Night Satisfaction & Next Day Readiness:
        if (currentHour == 22 && nightSentDate != todayDateStr) {
            prefs.edit().putString("night_10pm_notif_date", todayDateStr).apply()
            val nightMsg = if (studiedMin >= targetMin) {
                "🏆 Great job! You completed today's target ($studiedMin/$targetMin min)! Rest well and aim even higher tomorrow."
            } else {
                "🌙 You studied $studiedMin min today. Every minute brings you closer to your goal. Let's give our best tomorrow!"
            }
            NotificationHelper.sendNotification(
                context = context,
                title = "🌙 Daily Study Review",
                message = nightMsg,
                channelId = NotificationHelper.CHANNEL_REMINDERS
            )
            return
        }

        // 4. Daytime periodic 1-2 hours reminder based on remaining study time:
        if (currentHour in 9..21 && (now - lastNotifTime) >= 90 * 60 * 1000L) {
            if (remainingMin > 0) {
                prefs.edit().putLong("last_study_notif_sent_time", now).apply()
                val periodicMsg = listOf(
                    "⏱️ You have studied $studiedMin min today, $remainingMin min remaining! Start a focus session now.",
                    "🎯 Daily target: $targetMin min ($studiedMin min completed). Let's attempt a quick mock test!",
                    "📚 Every hour counts! $remainingMin min of study left to reach today's goal."
                ).random()
                NotificationHelper.sendNotification(
                    context = context,
                    title = "🎯 Study Progress: $studiedMin/$targetMin Min",
                    message = periodicMsg,
                    channelId = NotificationHelper.CHANNEL_REMINDERS
                )
            }
        }
    }

    fun addHomeBannerToFirestore(
        title: String,
        subtitle: String,
        imageUrl: String,
        actionUrl: String,
        badgeText: String = "FEATURED"
    ) {
        try {
            val db = this.db
            val docId = "banner_${System.currentTimeMillis()}"
            val data = hashMapOf(
                "title" to title,
                "subtitle" to subtitle,
                "imageUrl" to imageUrl,
                "photoUrl" to imageUrl,
                "link" to actionUrl,
                "actionUrl" to actionUrl,
                "badgeText" to badgeText,
                "active" to true,
                "createdAt" to com.google.firebase.Timestamp.now()
            )
            db.collection("home_banners").document(docId).set(data)
        } catch (e: Throwable) {
            android.util.Log.e("AppRepository", "Error adding banner to Firestore", e)
        }
    }

    fun persistTestAttempts(list: List<TestAttemptRecord>) {
        try {
            val array = JSONArray()
            for (att in list) {
                if (att.testId.isBlank() || att.totalQuestions <= 0) continue
                val obj = JSONObject()
                obj.put("attemptId", att.attemptId)
                obj.put("testId", att.testId)
                obj.put("testTitle", att.testTitle)
                obj.put("subject", att.subject)
                obj.put("topic", att.topic)
                obj.put("attemptNumber", att.attemptNumber)
                obj.put("timestamp", att.timestamp)
                obj.put("dateFormatted", att.dateFormatted)
                obj.put("score", att.score)
                obj.put("finalScore", att.score)
                obj.put("totalQuestions", att.totalQuestions)
                obj.put("correctCount", att.correctCount)
                obj.put("incorrectCount", att.incorrectCount)
                obj.put("wrongCount", att.incorrectCount)
                obj.put("unattemptedCount", att.unattemptedCount)
                obj.put("accuracyPercentage", att.accuracyPercentage)
                obj.put("accuracy", att.accuracyPercentage)
                obj.put("percentage", att.percentage)
                obj.put("positiveScore", att.positiveScore)
                obj.put("negativePenalty", att.negativePenalty)
                obj.put("timeSpentSeconds", att.timeSpentSeconds)
                obj.put("timeTakenSeconds", att.timeSpentSeconds)
                obj.put("language", att.language)
                obj.put("maxMarks", att.maxMarks)
                obj.put("totalMarks", att.maxMarks)
                obj.put("marksPerCorrect", att.marksPerCorrect)
                obj.put("positiveMarks", att.marksPerCorrect)
                obj.put("negativeMarks", att.negativeMarks)
                obj.put("isSuspectedCheat", att.isSuspectedCheat)
                obj.put("explicitlySubmittedEmpty", true)
                val ansObj = JSONObject()
                att.userAnswers.forEach { (k, v) -> ansObj.put(k, v) }
                obj.put("userAnswers", ansObj)
                array.put(obj)
            }
            prefs.edit().putString("saved_test_attempts_json", array.toString()).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun saveTestAttempt(record: TestAttemptRecord) {
        if (record.testId.isBlank() || record.totalQuestions <= 0) return

        // Anti-cheat validation check for mock test submissions
        val totalQuestionsCount = record.totalQuestions
        val elapsedSeconds = record.timeSpentSeconds
        val percentageScore = record.percentage
        val minRealisticSeconds = (totalQuestionsCount * 2).coerceAtLeast(15)
        val isSuspectedCheat = if (elapsedSeconds < minRealisticSeconds && percentageScore > 85.0) {
            true
        } else {
            record.isSuspectedCheat
        }

        val previousForThisTest = _testAttempts.value.filter {
            it.testId == record.testId && it.attemptId != record.attemptId
        }
        val computedAttemptNumber = (previousForThisTest.maxOfOrNull { it.attemptNumber } ?: previousForThisTest.size) + 1
        val enrichedRecord = record.copy(
            attemptNumber = computedAttemptNumber,
            isSuspectedCheat = isSuspectedCheat
        )

        val updated = (listOf(enrichedRecord) + _testAttempts.value.filter { it.attemptId != enrichedRecord.attemptId })
            .sortedByDescending { it.timestamp }
        _testAttempts.value = updated
        persistTestAttempts(updated)

        // Free diamonds for taking tests disabled as requested; test score/streak/leaderboard still update.
        val exactEarnedDiamonds = 0.0
        val earnedPoints = 0
        val attemptedQuestionsCount = (enrichedRecord.correctCount + enrichedRecord.incorrectCount).coerceIn(0, enrichedRecord.totalQuestions)
        val unattemptedQuestionsCount = (enrichedRecord.totalQuestions - attemptedQuestionsCount).coerceAtLeast(0)

        val nowMs = System.currentTimeMillis()
        lastLocalDiamondMutationMs = nowMs
        lastLocalAppearanceMutationMs = nowMs
        val activeUidForAttempt = getEffectiveUserId()
        val activeEmailForAttempt = resolveCurrentEmailKey()
        val baseExact = maxOf(_userDiamondsExact.value, _userDiamonds.value.toDouble(), readScopedDiamondsExact(activeUidForAttempt, activeEmailForAttempt))
        val newExactDiamonds = (baseExact + exactEarnedDiamonds).coerceAtLeast(0.0)
        saveScopedDiamondsState(
            exact = newExactDiamonds,
            updatedAtMs = nowMs,
            uid = activeUidForAttempt,
            email = activeEmailForAttempt,
            spentToZero = false
        )
        // Completing a test on a new day also claims/maintains the daily streak under Duolingo/Snapchat rules
        claimDailyStreak()
        com.example.widget.WidgetHelper.updateAllWidgets(context)

        // Offline-Resilient Firestore Sync:
        // Queue attempt in local encrypted storage first, and push to Firestore 'user_attempts' and 'leaderboard'
        // immediately if online or automatically as soon as network connectivity is restored.
        try {
            val uid = getEffectiveUserId()
            val answersStringMap = HashMap<String, Int>()
            val answersJsonObj = org.json.JSONObject()
            enrichedRecord.userAnswers.forEach { (k, v) ->
                answersStringMap[k] = v
                answersJsonObj.put(k, v)
            }

            val attemptMap = hashMapOf<String, Any>(
                "attemptId" to enrichedRecord.attemptId,
                "userId" to uid,
                "testId" to enrichedRecord.testId,
                "testTitle" to enrichedRecord.testTitle,
                "subject" to enrichedRecord.subject,
                "topic" to enrichedRecord.topic,
                "attemptNumber" to enrichedRecord.attemptNumber,
                "timestamp" to enrichedRecord.timestamp,
                "dateFormatted" to enrichedRecord.dateFormatted,
                "score" to enrichedRecord.score,
                "finalScore" to enrichedRecord.score,
                "totalMarks" to enrichedRecord.maxMarks,
                "maxMarks" to enrichedRecord.maxMarks,
                "percentage" to enrichedRecord.percentage,
                "accuracy" to enrichedRecord.accuracyPercentage,
                "accuracyPercentage" to enrichedRecord.accuracyPercentage,
                "totalQuestions" to enrichedRecord.totalQuestions,
                "attemptedCount" to attemptedQuestionsCount,
                "correctCount" to enrichedRecord.correctCount,
                "wrongCount" to enrichedRecord.incorrectCount,
                "incorrectCount" to enrichedRecord.incorrectCount,
                "unattemptedCount" to unattemptedQuestionsCount,
                "pointsEarned" to earnedPoints,
                "points" to earnedPoints,
                "positiveScore" to enrichedRecord.positiveScore,
                "negativePenalty" to enrichedRecord.negativePenalty,
                "timeTakenSeconds" to enrichedRecord.timeSpentSeconds,
                "timeSpentSeconds" to enrichedRecord.timeSpentSeconds,
                "language" to enrichedRecord.language,
                "marksPerCorrect" to enrichedRecord.marksPerCorrect,
                "positiveMarks" to enrichedRecord.marksPerCorrect,
                "negativeMarks" to enrichedRecord.negativeMarks,
                "isSuspectedCheat" to isSuspectedCheat,
                "userAnswers" to answersStringMap
            )

            if (!isSuspectedCheat) {
                val offlineQueueJson = org.json.JSONObject().apply {
                    put("attemptId", enrichedRecord.attemptId)
                    put("userId", uid)
                    put("testId", enrichedRecord.testId)
                    put("testTitle", enrichedRecord.testTitle)
                    put("subject", enrichedRecord.subject)
                    put("topic", enrichedRecord.topic)
                    put("attemptNumber", enrichedRecord.attemptNumber)
                    put("timestamp", enrichedRecord.timestamp)
                    put("dateFormatted", enrichedRecord.dateFormatted)
                    put("score", enrichedRecord.score)
                    put("finalScore", enrichedRecord.score)
                    put("totalMarks", enrichedRecord.maxMarks)
                    put("maxMarks", enrichedRecord.maxMarks)
                    put("percentage", enrichedRecord.percentage)
                    put("accuracy", enrichedRecord.accuracyPercentage)
                    put("accuracyPercentage", enrichedRecord.accuracyPercentage)
                    put("totalQuestions", enrichedRecord.totalQuestions)
                    put("attemptedCount", attemptedQuestionsCount)
                    put("correctCount", enrichedRecord.correctCount)
                    put("wrongCount", enrichedRecord.incorrectCount)
                    put("incorrectCount", enrichedRecord.incorrectCount)
                    put("unattemptedCount", unattemptedQuestionsCount)
                    put("pointsEarned", earnedPoints)
                    put("points", earnedPoints)
                    put("positiveScore", enrichedRecord.positiveScore)
                    put("negativePenalty", enrichedRecord.negativePenalty)
                    put("timeTakenSeconds", enrichedRecord.timeSpentSeconds)
                    put("timeSpentSeconds", enrichedRecord.timeSpentSeconds)
                    put("language", enrichedRecord.language)
                    put("marksPerCorrect", enrichedRecord.marksPerCorrect)
                    put("positiveMarks", enrichedRecord.marksPerCorrect)
                    put("negativeMarks", enrichedRecord.negativeMarks)
                    put("isSuspectedCheat", isSuspectedCheat)
                    put("userAnswers", answersJsonObj)
                }
                LocalEncryptedCacheManager.enqueuePendingOfflineAttempt(offlineQueueJson)

                if (isDeviceOnline()) {
                    pushAttemptMapToFirestore(enrichedRecord.attemptId, uid, attemptMap, isSuspectedCheat)
                }
            }

            if (isDeviceOnline()) {
                syncUserDataToFirestore()
            }
        } catch (e: Exception) {
            android.util.Log.w("AppRepository", "Queued test attempt for offline sync: ${e.message}")
        }

        // Note: Active foreground study time is already tracked second-by-second by startForegroundStudyUsageTicker()
        // while the user attempts the test, so we do NOT double-add studyMinsFromTest here.
        checkAndAwardDailyTargetDiamonds()

        NotificationHelper.sendNotification(
            context,
            "🎉 Test Progress Saved! (+$earnedPoints Pts)",
            "You scored ${enrichedRecord.scoreFormatted}/${enrichedRecord.maxMarksFormatted} Marks (${enrichedRecord.percentageFormatted}%) in ${enrichedRecord.testTitle}!"
        )
    }

    private fun isDeviceOnline(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    private fun pushAttemptMapToFirestore(
        attemptId: String,
        uid: String,
        attemptMap: Map<String, Any>,
        isSuspectedCheat: Boolean
    ) {
        if (isSuspectedCheat || attemptId.isBlank()) {
            LocalEncryptedCacheManager.removePendingOfflineAttempt(attemptId)
            return
        }
        val effectiveUid = uid.ifBlank { getEffectiveUserId() }
        db.collection("users").document(effectiveUid)
            .collection("test_attempts").document(attemptId)
            .set(attemptMap, SetOptions.merge())

        val userAttemptsTask = db.collection("user_attempts").document(attemptId)
            .set(attemptMap, SetOptions.merge())

        val leaderboardTask = db.collection("leaderboard").document(attemptId)
            .set(attemptMap, SetOptions.merge())

        com.google.android.gms.tasks.Tasks.whenAllComplete(userAttemptsTask, leaderboardTask)
            .addOnSuccessListener { tasks ->
                if (tasks.all { it.isSuccessful }) {
                    LocalEncryptedCacheManager.removePendingOfflineAttempt(attemptId)
                }
            }
    }

    fun flushPendingOfflineTestAttempts() {
        repoScope.launch(Dispatchers.IO) {
            try {
                if (!isDeviceOnline()) return@launch
                val pendingList = LocalEncryptedCacheManager.getPendingOfflineAttempts()
                if (pendingList.isEmpty()) return@launch
                val currentUid = getEffectiveUserId()
                for (json in pendingList) {
                    val attemptId = json.optString("attemptId").trim()
                    if (attemptId.isBlank()) continue
                    val isCheat = json.optBoolean("isSuspectedCheat", false)
                    if (isCheat) {
                        LocalEncryptedCacheManager.removePendingOfflineAttempt(attemptId)
                        continue
                    }
                    val uid = json.optString("userId").trim().ifBlank { currentUid }
                    val answersMap = HashMap<String, Int>()
                    val ansObj = json.optJSONObject("userAnswers")
                    if (ansObj != null) {
                        val keys = ansObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            answersMap[k] = ansObj.optInt(k, 0)
                        }
                    }
                    val attemptMap = hashMapOf<String, Any>(
                        "attemptId" to attemptId,
                        "userId" to uid,
                        "testId" to json.optString("testId"),
                        "testTitle" to json.optString("testTitle"),
                        "subject" to json.optString("subject"),
                        "topic" to json.optString("topic"),
                        "attemptNumber" to json.optInt("attemptNumber", 1),
                        "timestamp" to json.optLong("timestamp", System.currentTimeMillis()),
                        "dateFormatted" to json.optString("dateFormatted"),
                        "score" to json.optDouble("score", 0.0),
                        "finalScore" to json.optDouble("finalScore", 0.0),
                        "totalMarks" to json.optDouble("totalMarks", 100.0),
                        "maxMarks" to json.optDouble("maxMarks", 100.0),
                        "percentage" to json.optDouble("percentage", 0.0),
                        "accuracy" to json.optInt("accuracy", 0),
                        "accuracyPercentage" to json.optInt("accuracyPercentage", 0),
                        "totalQuestions" to json.optInt("totalQuestions", 0),
                        "attemptedCount" to json.optInt("attemptedCount", 0),
                        "correctCount" to json.optInt("correctCount", 0),
                        "wrongCount" to json.optInt("wrongCount", 0),
                        "incorrectCount" to json.optInt("incorrectCount", 0),
                        "unattemptedCount" to json.optInt("unattemptedCount", 0),
                        "pointsEarned" to json.optInt("pointsEarned", 0),
                        "points" to json.optInt("points", 0),
                        "positiveScore" to json.optDouble("positiveScore", 0.0),
                        "negativePenalty" to json.optDouble("negativePenalty", 0.0),
                        "timeTakenSeconds" to json.optInt("timeTakenSeconds", 0),
                        "timeSpentSeconds" to json.optInt("timeSpentSeconds", 0),
                        "language" to json.optString("language", "English"),
                        "marksPerCorrect" to json.optDouble("marksPerCorrect", 1.0),
                        "positiveMarks" to json.optDouble("positiveMarks", 1.0),
                        "negativeMarks" to json.optDouble("negativeMarks", 0.0),
                        "isSuspectedCheat" to false,
                        "userAnswers" to answersMap
                    )
                    pushAttemptMapToFirestore(attemptId, uid, attemptMap, false)
                }
                syncUserDataToFirestore()
            } catch (e: Exception) {
                android.util.Log.w("AppRepository", "Error flushing offline test attempts: ${e.message}")
            }
        }
    }

    private var isOfflineSyncNetworkObserverRegistered = false

    private fun registerOfflineAttemptSyncNetworkObserver() {
        if (isOfflineSyncNetworkObserverRegistered) return
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return
            cm.registerDefaultNetworkCallback(object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    super.onAvailable(network)
                    flushPendingOfflineTestAttempts()
                }
            })
            isOfflineSyncNetworkObserverRegistered = true
        } catch (e: Exception) {
            android.util.Log.w("AppRepository", "Could not register network callback: ${e.message}")
        }
    }

    fun fetchTestAttemptsFromFirestore() {
        try {
            val uid = getEffectiveUserId()
            db.collection("users").document(uid)
                .collection("test_attempts")
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) return@addSnapshotListener
                    val remoteList = mutableListOf<TestAttemptRecord>()
                    for (doc in snapshot.documents) {
                        val testIdVal = (doc.getString("testId") ?: "").trim()
                        val totalQs = doc.getSafeLong("totalQuestions")?.toInt() ?: 0
                        if (testIdVal.isBlank() || totalQs <= 0) continue

                        val rawAnswers = doc.get("userAnswers") as? Map<*, *>
                        val answersMap = mutableMapOf<String, Int>()
                        rawAnswers?.forEach { (k, v) ->
                            val keyStr = k?.toString()?.trim().orEmpty()
                            val intVal = when (v) {
                                is Number -> v.toInt()
                                is String -> v.trim().toIntOrNull()
                                else -> null
                            }
                            if (keyStr.isNotEmpty() && intVal != null) {
                                answersMap[keyStr] = intVal
                            }
                        }

                        val scoreVal = doc.getSafeDouble("finalScore") ?: doc.getSafeDouble("score") ?: 0.0
                        val correctVal = doc.getSafeLong("correctCount")?.toInt() ?: 0
                        val wrongVal = (doc.getSafeLong("wrongCount") ?: doc.getSafeLong("incorrectCount"))?.toInt() ?: 0
                        val unattemptedVal = doc.getSafeLong("unattemptedCount")?.toInt()
                            ?: (totalQs - correctVal - wrongVal).coerceAtLeast(0)

                        // Skip legacy corrupted 0-score unattempted records that lack any answers
                        if (correctVal == 0 && wrongVal == 0 && answersMap.isEmpty() && scoreVal <= 0.0) {
                            continue
                        }

                        val marksPerQ = (doc.getSafeDouble("positiveMarks") ?: doc.getSafeDouble("marksPerCorrect") ?: 1.0).coerceAtLeast(0.1)
                        val negMarks = (doc.getSafeDouble("negativeMarks") ?: 0.0).coerceAtLeast(0.0)
                        val maxMarksVal = (doc.getSafeDouble("totalMarks") ?: doc.getSafeDouble("maxMarks") ?: (totalQs * marksPerQ)).coerceAtLeast(1.0)
                        val pctVal = doc.getSafeDouble("percentage")
                            ?: if (maxMarksVal > 0.0) ((scoreVal / maxMarksVal) * 100.0).coerceIn(0.0, 100.0) else 0.0
                        val posScoreVal = doc.getSafeDouble("positiveScore") ?: (correctVal * marksPerQ)
                        val negPenaltyVal = doc.getSafeDouble("negativePenalty") ?: (wrongVal * negMarks)
                        val timeSpentVal = (doc.getSafeLong("timeTakenSeconds") ?: doc.getSafeLong("timeSpentSeconds"))?.toInt() ?: 0
                        val minRealisticSeconds = (totalQs * 2).coerceAtLeast(15)
                        val isSuspectedCheatVal = doc.getBoolean("isSuspectedCheat")
                            ?: (timeSpentVal < minRealisticSeconds && pctVal > 85.0)

                        remoteList.add(
                            TestAttemptRecord(
                                attemptId = doc.getString("attemptId") ?: doc.id,
                                testId = testIdVal,
                                testTitle = doc.getString("testTitle") ?: "Test",
                                timestamp = doc.getSafeLong("timestamp") ?: System.currentTimeMillis(),
                                dateFormatted = doc.getString("dateFormatted") ?: "Recent",
                                score = scoreVal,
                                totalQuestions = totalQs,
                                correctCount = correctVal,
                                incorrectCount = wrongVal,
                                unattemptedCount = unattemptedVal,
                                accuracyPercentage = (doc.getSafeLong("accuracy") ?: doc.getSafeLong("accuracyPercentage"))?.toInt() ?: 0,
                                timeSpentSeconds = timeSpentVal,
                                language = doc.getString("language") ?: "English",
                                userAnswers = answersMap,
                                maxMarks = maxMarksVal,
                                marksPerCorrect = marksPerQ,
                                negativeMarks = negMarks,
                                subject = doc.getString("subject") ?: "",
                                topic = doc.getString("topic") ?: "",
                                attemptNumber = (doc.getSafeLong("attemptNumber")?.toInt() ?: 1).coerceAtLeast(1),
                                percentage = pctVal,
                                positiveScore = posScoreVal,
                                negativePenalty = negPenaltyVal,
                                isSuspectedCheat = isSuspectedCheatVal
                            )
                        )
                    }
                    if (remoteList.isNotEmpty()) {
                        val merged = (_testAttempts.value + remoteList)
                            .distinctBy { it.attemptId }
                            .sortedByDescending { it.timestamp }
                        _testAttempts.value = merged
                        persistTestAttempts(merged)
                    }
                }
        } catch (e: Exception) {
            android.util.Log.w("AppRepository", "fetchTestAttemptsFromFirestore: ${e.message}")
        }
    }

    fun getLatestAttempt(testId: String): TestAttemptRecord? {
        val cleanId = testId.replace("#reattempt", "").replace("#view_result", "").removePrefix("firestore_").trim()
        if (cleanId.isBlank()) return null
        return _testAttempts.value.firstOrNull {
            it.testId.isNotBlank() &&
                it.totalQuestions > 0 &&
                (it.testId == cleanId || it.testId == testId)
        }
    }

    fun getAttemptsForTest(testId: String): List<TestAttemptRecord> {
        val cleanId = testId.replace("#reattempt", "").replace("#view_result", "").removePrefix("firestore_").trim()
        if (cleanId.isBlank()) return emptyList()
        return _testAttempts.value
            .filter {
                it.testId.isNotBlank() &&
                    it.totalQuestions > 0 &&
                    (it.testId == cleanId || it.testId == testId)
            }
            .sortedBy { it.timestamp }
    }

    fun setUserName(name: String): Boolean {
        val validation = com.example.util.NameSafetyValidator.validate(name)
        if (!validation.isValid) {
            return false
        }
        val clean = name.trim()
        _userName.value = clean
        prefs.edit().putString("user_name", clean).apply()
        com.example.widget.WidgetHelper.updateAllWidgets(context)
        syncUserDataToFirestore()
        return true
    }

    fun setUserGoal(goal: String) {
        val cleanGoal = if (goal.length > 15) goal.take(15) else goal
        _userGoal.value = cleanGoal
        prefs.edit().putString("user_goal", cleanGoal).apply()
        com.example.widget.WidgetHelper.updateAllWidgets(context)
        syncUserDataToFirestore()
    }

    fun isUsernameTakenByAnotherUser(rawHandle: String): Boolean {
        val clean = rawHandle.removePrefix("@").trim().replace("\\s+".toRegex(), "_").lowercase()
        if (clean.isBlank()) return false
        val currentUid = getEffectiveUserId()
        val myCurrentHandle = _userHandle.value.removePrefix("@").trim().lowercase()
        if (clean == myCurrentHandle) return false

        val takenInDocs = cachedFirestoreUserDocs.any { doc ->
            doc.id != currentUid &&
                doc.getString("handle")?.removePrefix("@")?.trim()?.lowercase() == clean
        }
        val takenInDirect = _directChatUsers.value.any { u ->
            u.id != currentUid &&
                u.username.removePrefix("@").trim().lowercase() == clean
        }
        return takenInDocs || takenInDirect
    }

    fun setUserHandle(handle: String): Boolean {
        val clean = handle.removePrefix("@").trim().replace("\\s+".toRegex(), "_").lowercase()
        val validation = com.example.util.NameSafetyValidator.validate(clean)
        if (!validation.isValid) {
            return false
        }
        if (isUsernameTakenByAnotherUser(clean)) {
            return false
        }
        val formatted = "@$clean"
        _userHandle.value = formatted
        prefs.edit().putString("user_handle", formatted).apply()
        syncUserDataToFirestore()
        return true
    }

    fun verifyAndSaveUniqueUserHandle(rawHandle: String, onResult: (Boolean, String?) -> Unit) {
        val clean = rawHandle.removePrefix("@").trim().replace("\\s+".toRegex(), "_").lowercase()
        val existingClean = _userHandle.value.removePrefix("@").trim().lowercase()
        if (clean == existingClean && clean.isNotBlank()) {
            onResult(true, null)
            return
        }
        val validation = com.example.util.NameSafetyValidator.validate(clean)
        if (!validation.isValid) {
            onResult(false, validation.errorMessage ?: "Invalid username")
            return
        }
        if (isUsernameTakenByAnotherUser(clean)) {
            onResult(false, "Username (@$clean) is already taken by another student! Please choose a different username.")
            return
        }
        val currentUid = getEffectiveUserId()
        val formatted = "@$clean"
        try {
            val usersLowerTask = db.collection("users").whereEqualTo("handleLower", clean).limit(5).get()
            val usersExactTask = db.collection("users").whereEqualTo("handle", formatted).limit(5).get()
            val studentsLowerTask = db.collection("students").whereEqualTo("handleLower", clean).limit(5).get()
            val studentsExactTask = db.collection("students").whereEqualTo("handle", formatted).limit(5).get()

            com.google.android.gms.tasks.Tasks.whenAllComplete(
                usersLowerTask, usersExactTask, studentsLowerTask, studentsExactTask
            ).addOnSuccessListener {
                val allDocs = listOf(usersLowerTask, usersExactTask, studentsLowerTask, studentsExactTask)
                    .flatMap { t -> if (t.isSuccessful) t.result?.documents ?: emptyList() else emptyList() }
                val conflict = allDocs.any { doc ->
                    doc.id != currentUid &&
                        doc.getString("handle")?.removePrefix("@")?.trim()?.lowercase() == clean
                }
                if (conflict) {
                    onResult(false, "Username (@$clean) is already taken by another student! Please choose a different username.")
                } else {
                    _userHandle.value = formatted
                    prefs.edit().putString("user_handle", formatted).apply()
                    syncUserDataToFirestore()
                    onResult(true, null)
                }
            }.addOnFailureListener {
                onResult(false, "Unable to verify username right now. Please check your internet connection.")
            }
        } catch (_: Exception) {
            onResult(false, "Unable to verify username right now. Please check your internet connection.")
        }
    }

    fun updateUserProfile(name: String, handle: String): Boolean {
        val nameOk = setUserName(name)
        val handleOk = setUserHandle(handle)
        return nameOk && handleOk
    }

    fun setUserMedium(medium: String) {
        _userMedium.value = medium
        prefs.edit().putString("user_medium", medium).apply()
    }

    fun claimDailyStreak(): Boolean {
        val uid = getEffectiveUserId()
        if (activeStreakUid != uid) {
            reloadScopedStreakForUid(uid)
        }
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val todayStr = format.format(Date())
        val currentSet = _streakDates.value.toMutableSet()
        val lastClaim = getScopedLastClaimDate(uid)
            ?: currentSet.filter { it < todayStr }.maxOrNull()
        val isNewDay = !currentSet.contains(todayStr) || lastClaim != todayStr
        if (isNewDay) {
            val currentStreak = _userStreak.value.coerceAtLeast(1)
            val preservedHighest = maxOf(_highestStreak.value, currentStreak).coerceAtLeast(1)
            val newStreak = when {
                lastClaim == null -> 1
                lastClaim == todayStr -> currentStreak
                isStreakContinuousBetween(lastClaim, todayStr, consumeProtectorsIfNeeded = true) -> (currentStreak + 1).coerceAtLeast(1)
                else -> 1
            }

            currentSet.add(todayStr)
            _streakDates.value = currentSet
            val computedFromDates = computeActiveStreakFromDates(currentSet, _restDates.value)
            val computedStreak = if (lastClaim != null && lastClaim != todayStr && newStreak == 1) {
                1
            } else {
                maxOf(newStreak, computedFromDates)
            }
            _userStreak.value = computedStreak
            val newHighest = maxOf(preservedHighest, computedStreak)
            _highestStreak.value = newHighest
            saveScopedStreakState(
                uid = uid,
                streak = computedStreak,
                highest = newHighest,
                dates = currentSet,
                restDates = _restDates.value,
                lastClaimDate = todayStr,
                protectors = _streakProtectorCount.value
            )

            com.example.widget.WidgetHelper.updateAllWidgets(context)
            syncUserDataToFirestore()
            syncDailyRecordToFirestore(todayStr)
            return true
        }
        return false
    }

    fun setUserStreak(streak: Int) {
        val uid = getEffectiveUserId()
        val validStreak = streak.coerceAtLeast(1)
        _userStreak.value = validStreak
        val newHighest = maxOf(_highestStreak.value, validStreak)
        _highestStreak.value = newHighest
        saveScopedStreakState(
            uid = uid,
            streak = validStreak,
            highest = newHighest
        )
        ensureHistoricalStreakDatesForHighest()
        com.example.widget.WidgetHelper.updateAllWidgets(context)
        syncUserDataToFirestore()
    }

    fun setHighestStreak(streak: Int) {
        val uid = getEffectiveUserId()
        val validStreak = streak.coerceAtLeast(1)
        _highestStreak.value = maxOf(_highestStreak.value, validStreak)
        saveScopedStreakState(
            uid = uid,
            highest = _highestStreak.value
        )
        ensureHistoricalStreakDatesForHighest()
        syncUserDataToFirestore()
    }

    fun useStreakFreeze(): Boolean {
        if (_streakFreezesUsed.value < 2) {
            _streakFreezesUsed.update { it + 1 }
            prefs.edit().putInt("streak_freezes_used", _streakFreezesUsed.value).apply()
            return true
        }
        return false
    }

    fun sendPublicChatMessage(text: String, replyTo: ChatMessage? = null) {
        if (text.isBlank()) return
        val userMsg = ChatMessage(
            id = System.currentTimeMillis().toString(),
            sender = _userName.value,
            text = text.trim(),
            isFromUser = true,
            timestamp = "Just now",
            replyToSender = replyTo?.sender,
            replyToText = replyTo?.text?.take(50),
            reactions = emptyMap()
        )
        _chatMessages.update { it + userMsg }

        // Dynamic simulated peer/AI response to keep community live
        val reply = generateAiReply(text)
        val aiMsg = ChatMessage(
            id = (System.currentTimeMillis() + 1).toString(),
            sender = "Study AI Mentor",
            text = reply,
            isFromUser = false,
            timestamp = "Just now",
            replyToSender = _userName.value,
            replyToText = text.take(50),
            reactions = mapOf("🔥" to 1, "💡" to 1)
        )
        _chatMessages.update { it + aiMsg }
    }

    fun toggleMessageReaction(messageId: String, emoji: String) {
        _chatMessages.update { list ->
            list.map { msg ->
                if (msg.id == messageId) {
                    val map = msg.reactions.toMutableMap()
                    val count = map[emoji] ?: 0
                    if (count > 0) {
                        map[emoji] = count + 1
                    } else {
                        map[emoji] = 1
                    }
                    msg.copy(reactions = map)
                } else msg
            }
        }
    }

    // Dynamic metrics from attempted tests
    val averageTestScore: Double
        get() {
            val list = _testAttempts.value
            if (list.isEmpty()) return 76.5
            return list.map { it.score }.average()
        }

    val totalAttemptedCount: Int
        get() = _testAttempts.value.size

    val estimatedRank: Int
        get() {
            val avg = averageTestScore
            return when {
                avg >= 90.0 -> 14
                avg >= 80.0 -> 48
                avg >= 70.0 -> 108
                avg >= 60.0 -> 245
                else -> 412
            }
        }

    fun setSelectedLanguage(language: String) {
        val canonical = com.example.util.LanguageUtils.normalizeLanguage(language)
        _selectedLanguage.value = canonical
        prefs.edit().putString("global_selected_language", canonical).apply()
        testEngine.setLanguage(canonical)
    }

    fun verifyPasskey(entered: String): Boolean {
        val valid = entered == _passkey.value || (hasPasskey() && entered == prefs.getString("passkey", ""))
        if (valid) {
            _isPasskeyVerified.value = true
            prefs.edit().putBoolean("passkey_verified", true).apply()
        }
        return valid
    }

    fun setReminderTime(hour: Int, minute: Int, active: Boolean = true) {
        _reminderHour.value = hour
        _reminderMinute.value = minute
        _reminderActive.value = active
        prefs.edit()
            .putInt("reminder_hour", hour)
            .putInt("reminder_minute", minute)
            .putBoolean("reminder_active", active)
            .apply()

        if (active) {
            NotificationHelper.sendNotification(
                context,
                "⏰ Study Reminder Configured!",
                "Your study mentor will remind you daily at %02d:%02d to Ace Your Exam!".format(hour, minute)
            )
        }
    }

    fun toggleReminder(active: Boolean) {
        _reminderActive.value = active
        prefs.edit().putBoolean("reminder_active", active).apply()
        if (active) {
            NotificationHelper.sendNotification(
                context,
                "Study Reminders Active",
                "Your daily study reminders are now set. We will alert you at scheduled study hours."
            )
        }
    }

    fun toggleMotivation() {
        _brainHeartMotivation.value = !_brainHeartMotivation.value
    }

    fun logFocusSession(minutes: Int, subject: String) {
        if (minutes <= 0) return
        logFocusSessionSeconds(minutes * 60, subject)
    }

    fun logFocusSessionSeconds(seconds: Int, subject: String) {
        if (seconds <= 0) return
        val todayStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        val currentSecMap = _subjectSecondsMap.value.toMutableMap()
        val newTotalSecs = (currentSecMap[subject] ?: 0) + seconds
        currentSecMap[subject] = newTotalSecs
        _subjectSecondsMap.value = currentSecMap

        try {
            val secObj = org.json.JSONObject()
            currentSecMap.forEach { (k, v) -> secObj.put(k, v) }
            prefs.edit()
                .putString("subject_seconds_date", todayStr)
                .putString("subject_seconds_json", secObj.toString())
                .apply()
        } catch (_: Exception) {}

        val currentMinMap = _subjectMinutesMap.value.toMutableMap()
        currentMinMap[subject] = newTotalSecs / 60
        _subjectMinutesMap.value = currentMinMap

        try {
            val minObj = org.json.JSONObject()
            currentMinMap.forEach { (k, v) -> minObj.put(k, v) }
            prefs.edit().putString("subject_minutes_json", minObj.toString()).apply()
        } catch (_: Exception) {}

        val addedWholeMinutes = seconds / 60
        if (addedWholeMinutes > 0) {
            when (subject.lowercase().trim()) {
                "math" -> {
                    _mathMinutes.update { it + addedWholeMinutes }
                    prefs.edit().putInt("math_minutes", _mathMinutes.value).apply()
                }
                "history" -> {
                    _historyMinutes.update { it + addedWholeMinutes }
                    prefs.edit().putInt("history_minutes", _historyMinutes.value).apply()
                }
                else -> {
                    _englishMinutes.update { it + addedWholeMinutes }
                    prefs.edit().putInt("english_minutes", _englishMinutes.value).apply()
                }
            }
        }
        syncUserDataToFirestore()
        syncDailyRecordToFirestore(todayStr)
    }

    // Persistent Focus Timer State (Defaults to 0:00, persists across app closes until manually stopped)
    private val _savedFocusSecondsLeft = MutableStateFlow(prefs.getInt("saved_focus_seconds_left", 0))
    val savedFocusSecondsLeft: StateFlow<Int> = _savedFocusSecondsLeft.asStateFlow()

    private val _savedFocusSelectedMinutes = MutableStateFlow(prefs.getInt("saved_focus_selected_minutes", 0))
    val savedFocusSelectedMinutes: StateFlow<Int> = _savedFocusSelectedMinutes.asStateFlow()

    private val _savedFocusSubject = MutableStateFlow(prefs.getString("saved_focus_subject", "Math") ?: "Math")
    val savedFocusSubject: StateFlow<String> = _savedFocusSubject.asStateFlow()

    private val _savedFocusHasStarted = MutableStateFlow(prefs.getBoolean("saved_focus_has_started", false))
    val savedFocusHasStarted: StateFlow<Boolean> = _savedFocusHasStarted.asStateFlow()

    private val _savedFocusIsRunning = MutableStateFlow(prefs.getBoolean("saved_focus_is_running", false))
    val savedFocusIsRunning: StateFlow<Boolean> = _savedFocusIsRunning.asStateFlow()

    private val _focusEndTimestampMs = MutableStateFlow(prefs.getLong("focus_end_timestamp_ms", 0L))
    val focusEndTimestampMs: StateFlow<Long> = _focusEndTimestampMs.asStateFlow()

    fun saveFocusTimerState(secondsLeft: Int, selectedMinutes: Int, subject: String, hasStarted: Boolean, isRunning: Boolean = false) {
        _savedFocusSecondsLeft.value = secondsLeft
        _savedFocusSelectedMinutes.value = selectedMinutes
        _savedFocusSubject.value = subject
        _savedFocusHasStarted.value = hasStarted
        _savedFocusIsRunning.value = isRunning
        prefs.edit()
            .putInt("saved_focus_seconds_left", secondsLeft)
            .putInt("saved_focus_selected_minutes", selectedMinutes)
            .putString("saved_focus_subject", subject)
            .putBoolean("saved_focus_has_started", hasStarted)
            .putBoolean("saved_focus_is_running", isRunning)
            .apply()
    }

    fun startFocusTimerPersistent(seconds: Int, selectedMinutes: Int, subject: String) {
        val now = System.currentTimeMillis()
        val targetEnd = now + (seconds * 1000L)
        _savedFocusSecondsLeft.value = seconds
        _savedFocusSelectedMinutes.value = selectedMinutes
        _savedFocusSubject.value = subject
        _savedFocusHasStarted.value = true
        _savedFocusIsRunning.value = true
        _focusEndTimestampMs.value = targetEnd

        prefs.edit()
            .putInt("saved_focus_seconds_left", seconds)
            .putInt("saved_focus_selected_minutes", selectedMinutes)
            .putString("saved_focus_subject", subject)
            .putBoolean("saved_focus_has_started", true)
            .putBoolean("saved_focus_is_running", true)
            .putLong("focus_end_timestamp_ms", targetEnd)
            .apply()
    }

    fun pauseFocusTimerPersistent(secondsLeft: Int) {
        _savedFocusSecondsLeft.value = secondsLeft
        _savedFocusIsRunning.value = false
        _focusEndTimestampMs.value = 0L
        prefs.edit()
            .putInt("saved_focus_seconds_left", secondsLeft)
            .putBoolean("saved_focus_is_running", false)
            .putLong("focus_end_timestamp_ms", 0L)
            .apply()
        NotificationHelper.cancelFocusNotification(context)
    }

    fun resetFocusTimerState(defaultMinutes: Int = 0) {
        val totalSecs = defaultMinutes * 60
        _savedFocusSecondsLeft.value = totalSecs
        _savedFocusSelectedMinutes.value = defaultMinutes
        _savedFocusHasStarted.value = false
        _savedFocusIsRunning.value = false
        _focusEndTimestampMs.value = 0L
        prefs.edit()
            .putInt("saved_focus_seconds_left", totalSecs)
            .putInt("saved_focus_selected_minutes", defaultMinutes)
            .putBoolean("saved_focus_has_started", false)
            .putBoolean("saved_focus_is_running", false)
            .putLong("focus_end_timestamp_ms", 0L)
            .apply()
        NotificationHelper.cancelFocusNotification(context)
    }

    fun logTestActivityMinutes(minutes: Int) {
        if (minutes <= 0) return
        logFocusSession(minutes, "Test")
    }

    fun addCustomAmbientTrack(title: String, url: String, type: String = "custom") {
        if (url.isBlank()) return
        val cleanTitle = title.ifBlank { "Custom Focus Audio" }
        try {
            val trackId = "track_${System.currentTimeMillis()}"
            val data = mapOf(
                "id" to trackId,
                "title" to cleanTitle,
                "name" to cleanTitle,
                "url" to url,
                "audioUrl" to url,
                "link" to url,
                "type" to type,
                "createdAt" to com.google.firebase.Timestamp.now()
            )
            db.collection("ambient_music").document(trackId).set(data)
        } catch (_: Exception) {}
    }

    fun addFriend(friendId: String) {
        _discoverFriends.update { list ->
            list.map { if (it.id == friendId) it.copy(isAdded = true) else it }
        }
    }

    fun sendUserChatMessage(text: String, channelKey: String = "all", replyTo: ChatMessage? = null) {
        if (text.isBlank()) return
        val senderName = _userName.value.ifBlank { "You" }
        val userMsg = ChatMessage(
            id = System.currentTimeMillis().toString(),
            sender = senderName,
            text = text,
            isFromUser = true,
            timestamp = "Just now",
            replyToSender = replyTo?.sender,
            replyToText = replyTo?.text,
            channelKey = channelKey
        )
        _chatMessages.update { it + userMsg }

        // Write to Firestore public community channels
        try {
            val currentUid = FirebaseAuth.getInstance().currentUser?.uid ?: "local_user"
            val msgDoc = mapOf(
                "id" to userMsg.id,
                "senderId" to currentUid,
                "senderName" to senderName,
                "text" to text,
                "channelKey" to channelKey,
                "timestamp" to Timestamp.now(),
                "replySender" to replyTo?.sender,
                "replyText" to replyTo?.text
            )
            db.collection("community_chats").document(userMsg.id).set(msgDoc)
        } catch (_: Exception) {}
    }

    fun sendSupportMessage(text: String, replyTo: ChatMessage? = null) {
        if (text.isBlank()) return
        val senderName = _userName.value.ifBlank { "You" }
        val userMsg = ChatMessage(
            id = "supp_u_" + System.currentTimeMillis(),
            sender = senderName,
            text = text,
            isFromUser = true,
            timestamp = "Just now",
            replyToSender = replyTo?.sender,
            replyToText = replyTo?.text,
            isSupport = true
        )
        _supportMessages.update { it + userMsg }

        // Generate intelligent support response for helpdesk inquiries
        val reply = generateSupportReply(text)
        val suppMsg = ChatMessage(
            id = "supp_a_" + (System.currentTimeMillis() + 1),
            sender = "Ace Support Desk",
            text = reply,
            isFromUser = false,
            timestamp = "Just now",
            replyToSender = senderName,
            replyToText = text.take(60),
            isSupport = true
        )
        _supportMessages.update { it + suppMsg }
    }

    fun sendDirectMessage(userId: String, text: String, replySender: String? = null, replyText: String? = null) {
        if (text.isBlank()) return
        if (isUserBlocked(userId)) return
        val targetUser = _directChatUsers.value.find { it.id == userId } ?: return
        if (targetUser.requestStatus == ChatRequestStatus.BLOCKED) return

        val senderName = _userName.value.ifBlank { "You" }
        val userMsg = ChatMessage(
            id = "dm_u_" + System.currentTimeMillis(),
            sender = "You",
            text = text,
            isFromUser = true,
            timestamp = "Just now",
            replyToSender = replySender,
            replyToText = replyText
        )

        _directMessages.update { map ->
            val list = map[userId] ?: emptyList()
            map + (userId to (list + userMsg))
        }

        // Update last message in directChatUsers
        val previewText = stripAttachmentPayloadPreview(text)
        _directChatUsers.update { list ->
            list.map {
                if (it.id == userId) it.copy(lastMessage = previewText, lastMessageTime = "Just now") else it
            }
        }

        // Save real message in Firestore for authenticated chat
        try {
            val currentUid = getEffectiveUserId()
            val nowMs = System.currentTimeMillis()
            val chatId = if (currentUid < userId) "${currentUid}_${userId}" else "${userId}_${currentUid}"
            val msgDoc = mapOf(
                "id" to userMsg.id,
                "senderId" to currentUid,
                "senderName" to senderName,
                "recipientId" to userId,
                "text" to text,
                "timestamp" to Timestamp.now(),
                "timestampMs" to nowMs,
                "replySender" to replySender,
                "replyText" to replyText
            )
            db.collection("direct_chats").document(chatId)
                .collection("messages").document(userMsg.id).set(msgDoc)
        } catch (_: Exception) {}
    }

    // Chat Notification Permission & Chat Settings State
    private val _chatNotificationsEnabled = MutableStateFlow(prefs.getBoolean("chat_notifications_enabled", true))
    val chatNotificationsEnabled: StateFlow<Boolean> = _chatNotificationsEnabled.asStateFlow()

    private val _chatQuickChipsEnabled = MutableStateFlow(prefs.getBoolean("chat_quick_chips_enabled", true))
    val chatQuickChipsEnabled: StateFlow<Boolean> = _chatQuickChipsEnabled.asStateFlow()

    private val _chatEnterToSend = MutableStateFlow(prefs.getBoolean("chat_enter_to_send", false))
    val chatEnterToSend: StateFlow<Boolean> = _chatEnterToSend.asStateFlow()

    private val _chatShowOnlineStatus = MutableStateFlow(prefs.getBoolean("chat_show_online_status", true))
    val chatShowOnlineStatus: StateFlow<Boolean> = _chatShowOnlineStatus.asStateFlow()

    private val _chatSoundVibrationEnabled = MutableStateFlow(prefs.getBoolean("chat_sound_vibration_enabled", true))
    val chatSoundVibrationEnabled: StateFlow<Boolean> = _chatSoundVibrationEnabled.asStateFlow()

    private val defaultQuickChips = listOf(
        "Daily Target done? 🎯",
        "Share mock score 📊",
        "Doubt in Maths? 📐",
        "Polity Quiz ready? 📚",
        "Let's focus 25m ⏱️"
    )

    private fun loadSavedQuickChips(): List<String> {
        val raw = prefs.getString("chat_custom_quick_chips_v1", null) ?: return defaultQuickChips
        return try {
            val arr = org.json.JSONArray(raw)
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotBlank()) list.add(item)
            }
            if (list.isEmpty()) defaultQuickChips else list
        } catch (_: Exception) {
            defaultQuickChips
        }
    }

    private fun persistQuickChips(chips: List<String>) {
        val arr = org.json.JSONArray()
        chips.forEach { if (it.isNotBlank()) arr.put(it.trim()) }
        prefs.edit().putString("chat_custom_quick_chips_v1", arr.toString()).apply()
    }

    private val _chatCustomQuickChips = MutableStateFlow(loadSavedQuickChips())
    val chatCustomQuickChips: StateFlow<List<String>> = _chatCustomQuickChips.asStateFlow()

    fun addCustomQuickChip(chip: String) {
        val clean = chip.trim()
        if (clean.isBlank()) return
        val updated = (_chatCustomQuickChips.value + clean).distinct()
        _chatCustomQuickChips.value = updated
        persistQuickChips(updated)
    }

    fun updateCustomQuickChip(index: Int, newText: String) {
        val clean = newText.trim()
        if (clean.isBlank()) return
        val current = _chatCustomQuickChips.value.toMutableList()
        if (index in current.indices) {
            current[index] = clean
            _chatCustomQuickChips.value = current
            persistQuickChips(current)
        }
    }

    fun removeCustomQuickChip(index: Int) {
        val current = _chatCustomQuickChips.value.toMutableList()
        if (index in current.indices) {
            current.removeAt(index)
            _chatCustomQuickChips.value = current
            persistQuickChips(current)
        }
    }

    fun resetCustomQuickChips() {
        _chatCustomQuickChips.value = defaultQuickChips
        prefs.edit().remove("chat_custom_quick_chips_v1").apply()
    }

    fun stripAttachmentPayloadPreview(rawText: String): String {
        val line1 = rawText
            .substringBefore("\n[[SCORECARD_DATA:")
            .substringBefore("\n[[PHOTO_DATA:")
            .substringBefore("\n[[PDF_DATA:")
            .substringBefore("\n[[PDF_URI:")
            .substringBefore("\n[[VOICE_DATA:")
            .substringBefore("\n[[VOICE_URI:")
            .trim()
        return when {
            line1.startsWith("📷 [Photo Shared]") -> "📷 Photo Shared"
            line1.startsWith("📄 [PDF Note Shared:") -> line1.lineSequence().firstOrNull() ?: "📄 PDF Note Shared"
            line1.startsWith("🎙️ Voice Note") -> line1.lineSequence().firstOrNull() ?: "🎙️ Voice Note"
            line1.startsWith("📊 [Test Score Card:") -> line1.lineSequence().firstOrNull() ?: "📊 Test Score Card"
            else -> line1
        }
    }

    private val notifiedChatMessageIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val activeChatListeners = java.util.concurrent.ConcurrentHashMap<String, com.google.firebase.firestore.ListenerRegistration>()

    fun setChatNotificationsEnabled(enabled: Boolean) {
        _chatNotificationsEnabled.value = enabled
        prefs.edit().putBoolean("chat_notifications_enabled", enabled).apply()
    }

    fun setChatQuickChipsEnabled(enabled: Boolean) {
        _chatQuickChipsEnabled.value = enabled
        prefs.edit().putBoolean("chat_quick_chips_enabled", enabled).apply()
    }

    fun setChatEnterToSend(enabled: Boolean) {
        _chatEnterToSend.value = enabled
        prefs.edit().putBoolean("chat_enter_to_send", enabled).apply()
    }

    fun setChatShowOnlineStatus(enabled: Boolean) {
        _chatShowOnlineStatus.value = enabled
        prefs.edit().putBoolean("chat_show_online_status", enabled).apply()
        syncUserDataToFirestore()
    }

    fun setChatSoundVibrationEnabled(enabled: Boolean) {
        _chatSoundVibrationEnabled.value = enabled
        prefs.edit().putBoolean("chat_sound_vibration_enabled", enabled).apply()
    }

    fun startListeningToAllAcceptedChatsForNotifications() {
        if (!com.example.ui.screens.IS_CHAT_SYSTEM_ENABLED) return
        repoScope.launch(Dispatchers.Default) {
            directChatUsers.collect { users ->
                users.filter { it.requestStatus == ChatRequestStatus.ACCEPTED && !isUserBlocked(it.id) }.forEach { acceptedUser ->
                    startListeningToChatMessages(acceptedUser.id)
                }
            }
        }
    }

    fun startListeningToChatMessages(otherUserId: String) {
        val currentUid = getEffectiveUserId()
        if (otherUserId.isBlank() || otherUserId == currentUid || isUserBlocked(otherUserId)) return
        val chatId = if (currentUid < otherUserId) "${currentUid}_${otherUserId}" else "${otherUserId}_${currentUid}"
        if (activeChatListeners.containsKey(chatId)) return
        try {
            var isFirstSnapshot = true
            val reg = db.collection("direct_chats").document(chatId)
                .collection("messages")
                .addSnapshotListener { snap, err ->
                    if (err == null && snap != null) {
                        val liveCurrentUid = getEffectiveUserId()
                        if (isUserBlocked(otherUserId)) return@addSnapshotListener
                        val clearedTs = prefs.getLong("chat_cleared_ts_${liveCurrentUid}_${otherUserId}", 0L)
                        val deletedMsgIds = prefs.getStringSet("chat_deleted_msg_ids_${liveCurrentUid}_${otherUserId}", emptySet()) ?: emptySet()

                        val msgs = snap.documents.mapNotNull { doc ->
                            if (doc.id in deletedMsgIds) return@mapNotNull null
                            val senderId = doc.getString("senderId") ?: ""
                            if (isUserBlocked(senderId)) return@mapNotNull null
                            val senderName = doc.getString("senderName") ?: "User"
                            val text = doc.getString("text") ?: ""
                            val isFromUser = (senderId == liveCurrentUid)
                            val docTimeMs = doc.getSafeTimestamp("timestamp").takeIf { it > 0L } ?: doc.getSafeTimestamp("timestampMs")
                            val ts = if (docTimeMs > 0L) Date(docTimeMs) else null
                            if (clearedTs > 0L && (docTimeMs == 0L || docTimeMs <= clearedTs)) {
                                return@mapNotNull null
                            }
                            val formattedTime = if (ts != null) {
                                java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(ts)
                            } else "Just now"

                            if (isFirstSnapshot) {
                                notifiedChatMessageIds.add(doc.id)
                            } else if (!isFromUser && text.isNotBlank() && notifiedChatMessageIds.add(doc.id)) {
                                // Do NOT send any chat message notification while user is taking a test or running focus timer
                                if (_chatNotificationsEnabled.value && !isUserInDoNotDisturbTestMode()) {
                                    NotificationHelper.sendNotification(
                                        context = context,
                                        title = "💬 $senderName sent you a message",
                                        message = stripAttachmentPayloadPreview(text)
                                    )
                                }
                            }

                            ChatMessage(
                                id = doc.id,
                                sender = if (isFromUser) "You" else senderName,
                                text = text,
                                isFromUser = isFromUser,
                                timestamp = formattedTime,
                                replyToSender = doc.getString("replySender"),
                                replyToText = doc.getString("replyText"),
                                isEdited = doc.getBoolean("isEdited") ?: false
                            )
                        }
                        isFirstSnapshot = false
                        // While taking a test, hold off live chat distractions until test is done
                        if (!isUserInDoNotDisturbTestMode()) {
                            _directMessages.update { map ->
                                map + (otherUserId to msgs)
                            }
                            if (msgs.isNotEmpty()) {
                                val lastMsg = msgs.last()
                                val previewText = stripAttachmentPayloadPreview(lastMsg.text)
                                _directChatUsers.update { list ->
                                    list.map { user ->
                                        if (user.id == otherUserId) {
                                            user.copy(
                                                lastMessage = previewText,
                                                lastMessageTime = lastMsg.timestamp
                                            )
                                        } else user
                                    }
                                }
                            }
                        }
                    }
                }
            activeChatListeners[chatId] = reg
        } catch (_: Exception) {}
    }

    fun sendDirectMessage(userId: String, text: String, replyTo: ChatMessage?) {
        sendDirectMessage(userId, text, replyTo?.sender, replyTo?.text)
    }

    fun addReactionToDirectMessage(userId: String, messageId: String, emoji: String) {
        _directMessages.update { map ->
            val list = map[userId] ?: return@update map
            map + (userId to list.map { if (it.id == messageId) it.copy(userReaction = emoji) else it })
        }
    }

    fun deleteDirectMessage(userId: String, messageId: String) {
        deleteDirectMessages(userId, listOf(messageId))
    }

    fun deleteDirectMessages(userId: String, messageIds: Collection<String>) {
        if (messageIds.isEmpty()) return
        val idsToRemove = messageIds.toSet()
        val currentUid = getEffectiveUserId()
        val deletedSet = (prefs.getStringSet("chat_deleted_msg_ids_${currentUid}_${userId}", emptySet()) ?: emptySet()).toMutableSet()
        deletedSet.addAll(idsToRemove)
        prefs.edit().putStringSet("chat_deleted_msg_ids_${currentUid}_${userId}", deletedSet).apply()

        var remainingLastText = ""
        var remainingLastTime = ""
        _directMessages.update { map ->
            val list = map[userId] ?: return@update map
            val updatedList = list.filterNot { it.id in idsToRemove }
            remainingLastText = updatedList.lastOrNull()?.text?.let { stripAttachmentPayloadPreview(it) } ?: ""
            remainingLastTime = updatedList.lastOrNull()?.timestamp ?: ""
            map + (userId to updatedList)
        }
        _directChatUsers.update { list ->
            list.map {
                if (it.id == userId) {
                    it.copy(
                        lastMessage = remainingLastText,
                        lastMessageTime = remainingLastTime
                    )
                } else it
            }
        }
        try {
            val chatId = if (currentUid < userId) "${currentUid}_${userId}" else "${userId}_${currentUid}"
            val messagesRef = db.collection("direct_chats").document(chatId).collection("messages")
            idsToRemove.forEach { msgId ->
                messagesRef.document(msgId).delete()
            }
        } catch (_: Exception) {}
    }

    fun editDirectMessage(userId: String, messageId: String, newText: String) {
        if (newText.isBlank()) return
        _directMessages.update { map ->
            val list = map[userId] ?: return@update map
            map + (userId to list.map {
                if (it.id == messageId) it.copy(text = newText, isEdited = true) else it
            })
        }
        try {
            val currentUid = FirebaseAuth.getInstance().currentUser?.uid ?: "local_user"
            val chatId = if (currentUid < userId) "${currentUid}_${userId}" else "${userId}_${currentUid}"
            db.collection("direct_chats").document(chatId)
                .collection("messages").document(messageId)
                .update(mapOf("text" to newText, "isEdited" to true))
        } catch (_: Exception) {}
    }

    fun togglePinDirectMessage(userId: String, text: String?) {
        _directChatUsers.update { list ->
            list.map {
                if (it.id == userId) it.copy(pinnedMessage = if (it.pinnedMessage == text) null else text) else it
            }
        }
    }

    fun toggleMuteUser(userId: String) {
        _directChatUsers.update { list ->
            list.map {
                if (it.id == userId) it.copy(isMuted = !it.isMuted) else it
            }
        }
    }

    fun getGroupMembers(groupId: String): List<GroupMember> {
        return listOf(
            GroupMember("Aman Deep (You)", "@amandeep_ias", "Admin", true, "online", 0xFF16A34A),
            GroupMember("Sonia Jha", "@sonia_ssc", "Moderator", true, "online", 0xFF0F4739),
            GroupMember("Vikram Rathore", "@vikram_defence", "Member", true, "online", 0xFF9333EA),
            GroupMember("Amina Khan", "@amina_upsc", "Member", false, "2h ago", 0xFFE11D48),
            GroupMember("Harpreet Singh", "@harpreet_punjab", "Member", true, "online", 0xFFD97706),
            GroupMember("Omar Farooq", "@omar_banking", "Member", false, "yesterday", 0xFF0D9488)
        )
    }

    fun sendGroupMessage(groupId: String, text: String, replySender: String? = null, replyText: String? = null) {
        if (text.isBlank()) return
        val userMsg = ChatMessage(
            id = "gm_u_" + System.currentTimeMillis(),
            sender = "You",
            text = text,
            isFromUser = true,
            timestamp = "Just now",
            replyToSender = replySender,
            replyToText = replyText
        )
        _groupMessages.update { map ->
            val list = map[groupId] ?: emptyList()
            map + (groupId to (list + userMsg))
        }
        _telegramGroups.update { list ->
            list.map {
                if (it.id == groupId) it.copy(lastMessage = text, lastMessageSender = "You", lastMessageTime = "Just now") else it
            }
        }
    }

    fun addReactionToGroupMessage(groupId: String, messageId: String, emoji: String) {
        _groupMessages.update { map ->
            val list = map[groupId] ?: return@update map
            map + (groupId to list.map { if (it.id == messageId) it.copy(userReaction = emoji) else it })
        }
    }

    fun deleteGroupMessage(groupId: String, messageId: String) {
        _groupMessages.update { map ->
            val list = map[groupId] ?: return@update map
            map + (groupId to list.filterNot { it.id == messageId })
        }
    }

    fun togglePinGroupNotice(groupId: String, text: String?) {
        _telegramGroups.update { list ->
            list.map {
                if (it.id == groupId) it.copy(pinnedNotice = if (it.pinnedNotice == text) null else text) else it
            }
        }
    }

    fun toggleMuteGroup(groupId: String) {
        _telegramGroups.update { list ->
            list.map {
                if (it.id == groupId) it.copy(isMuted = !it.isMuted) else it
            }
        }
    }

    fun acceptMessageRequest(userId: String) {
        val currentUid = getEffectiveUserId()
        if (userId.isBlank() || userId == currentUid) return
        persistChatRequestStatus(userId, ChatRequestStatus.ACCEPTED)
        _directChatUsers.update { list ->
            list.map {
                if (it.id == userId) it.copy(
                    requestStatus = ChatRequestStatus.ACCEPTED,
                    unreadCount = 0,
                    lastMessage = "Request accepted! You can now chat."
                ) else it
            }
        }
        startListeningToChatMessages(userId)
        try {
            val reqId1 = "${userId}_${currentUid}"
            val nowMs = System.currentTimeMillis()
            db.collection("friend_requests").document(reqId1).set(
                hashMapOf(
                    "fromUid" to userId,
                    "toUid" to currentUid,
                    "status" to "ACCEPTED",
                    "acceptedByUid" to currentUid,
                    "acceptedByName" to _userName.value,
                    "acceptedAt" to nowMs,
                    "timestamp" to nowMs
                ),
                SetOptions.merge()
            )
        } catch (e: Exception) {
            android.util.Log.w("AppRepository", "acceptMessageRequest Firestore error: ${e.message}")
        }
    }

    fun acceptChatRequest(userId: String) = acceptMessageRequest(userId)
    fun rejectChatRequest(userId: String) = declineMessageRequest(userId)
    fun sendChatRequest(userId: String, note: String) = sendMessageRequest(userId, note)

    fun declineMessageRequest(userId: String) {
        val currentUid = getEffectiveUserId()
        persistChatRequestStatus(userId, ChatRequestStatus.NONE)
        _directChatUsers.update { list ->
            list.map {
                if (it.id == userId) it.copy(
                    requestStatus = ChatRequestStatus.NONE,
                    lastMessage = "Active learner on AceYourExam",
                    requestMessage = null
                ) else it
            }
        }
        _directMessages.update { map ->
            map - userId
        }
        try {
            val reqId1 = "${userId}_${currentUid}"
            val reqId2 = "${currentUid}_${userId}"
            db.collection("friend_requests").document(reqId1).delete()
            db.collection("friend_requests").document(reqId2).delete()
        } catch (e: Exception) {
            android.util.Log.w("AppRepository", "declineMessageRequest Firestore error: ${e.message}")
        }
    }

    fun cancelMessageRequest(userId: String) {
        persistChatRequestStatus(userId, ChatRequestStatus.NONE)
        _directChatUsers.update { list ->
            list.map {
                if (it.id == userId) it.copy(
                    requestStatus = ChatRequestStatus.NONE,
                    lastMessage = "Active learner on AceYourExam",
                    requestMessage = null
                ) else it
            }
        }
    }

    fun isUserBlocked(userId: String): Boolean {
        if (userId.isBlank()) return false
        val currentUid = getEffectiveUserId()
        val myBlockedSet = prefs.getStringSet("chat_blocked_v2_$currentUid", emptySet()) ?: emptySet()
        return userId in myBlockedSet
    }

    fun isFriendDeleted(userId: String): Boolean {
        if (userId.isBlank()) return false
        val currentUid = getEffectiveUserId()
        val myDeletedSet = prefs.getStringSet("chat_deleted_friends_v2_$currentUid", emptySet()) ?: emptySet()
        return userId in myDeletedSet
    }

    fun blockUser(userId: String) {
        val currentUid = getEffectiveUserId()
        if (userId.isBlank() || userId == currentUid) return
        _directChatUsers.value.find { it.id == userId }?.let { saveKnownUserMetadata(it, currentUid) }

        val currentSet = (prefs.getStringSet("chat_blocked_v2_$currentUid", emptySet()) ?: emptySet()).toMutableSet()
        currentSet.add(userId)
        prefs.edit().putStringSet("chat_blocked_v2_$currentUid", currentSet).apply()

        val chatId = if (currentUid < userId) "${currentUid}_${userId}" else "${userId}_${currentUid}"
        activeChatListeners.remove(chatId)?.remove()

        _directMessages.update { map -> map - userId }
        _directChatUsers.update { list ->
            list.filterNot { it.id == userId }
        }
        refreshBlockedAndDeletedLists(currentUid)
    }

    fun unblockUser(userId: String) {
        val currentUid = getEffectiveUserId()
        val currentSet = (prefs.getStringSet("chat_blocked_v2_$currentUid", emptySet()) ?: emptySet()).toMutableSet()
        currentSet.remove(userId)
        prefs.edit().putStringSet("chat_blocked_v2_$currentUid", currentSet).apply()
        refreshBlockedAndDeletedLists(currentUid)
        rebuildDirectChatUsersFromSnapshots()
    }

    fun deleteFriend(userId: String) {
        val currentUid = getEffectiveUserId()
        if (userId.isBlank() || userId == currentUid) return
        _directChatUsers.value.find { it.id == userId }?.let { saveKnownUserMetadata(it, currentUid) }

        val currentDeleted = (prefs.getStringSet("chat_deleted_friends_v2_$currentUid", emptySet()) ?: emptySet()).toMutableSet()
        currentDeleted.add(userId)
        prefs.edit().putStringSet("chat_deleted_friends_v2_$currentUid", currentDeleted).apply()

        val chatId = if (currentUid < userId) "${currentUid}_${userId}" else "${userId}_${currentUid}"
        activeChatListeners.remove(chatId)?.remove()

        _directChatUsers.update { list ->
            list.filterNot { it.id == userId }
        }
        refreshBlockedAndDeletedLists(currentUid)
    }

    fun restoreDeletedFriend(userId: String) {
        val currentUid = getEffectiveUserId()
        val currentDeleted = (prefs.getStringSet("chat_deleted_friends_v2_$currentUid", emptySet()) ?: emptySet()).toMutableSet()
        currentDeleted.remove(userId)
        prefs.edit().putStringSet("chat_deleted_friends_v2_$currentUid", currentDeleted).apply()
        persistChatRequestStatus(userId, ChatRequestStatus.ACCEPTED)
        refreshBlockedAndDeletedLists(currentUid)
        rebuildDirectChatUsersFromSnapshots()
        startListeningToChatMessages(userId)
    }

    fun clearChatHistory(userId: String) {
        val currentUid = getEffectiveUserId()
        val nowMs = System.currentTimeMillis()
        val existingMsgIds = _directMessages.value[userId]?.map { it.id }?.toSet() ?: emptySet()
        val deletedSet = (prefs.getStringSet("chat_deleted_msg_ids_${currentUid}_${userId}", emptySet()) ?: emptySet()).toMutableSet()
        deletedSet.addAll(existingMsgIds)

        prefs.edit()
            .putLong("chat_cleared_ts_${currentUid}_${userId}", nowMs)
            .putStringSet("chat_deleted_msg_ids_${currentUid}_${userId}", deletedSet)
            .apply()

        _directMessages.update { map ->
            map + (userId to emptyList())
        }
        _directChatUsers.update { list ->
            list.map {
                if (it.id == userId) it.copy(lastMessage = "Chat cleared", unreadCount = 0) else it
            }
        }

        // Permanently delete all message documents in Firestore for this chat
        try {
            val chatId = if (currentUid < userId) "${currentUid}_${userId}" else "${userId}_${currentUid}"
            val msgsCol = db.collection("direct_chats").document(chatId).collection("messages")
            existingMsgIds.forEach { msgId ->
                try { msgsCol.document(msgId).delete() } catch (_: Exception) {}
            }
            msgsCol.get().addOnSuccessListener { snap ->
                snap?.documents?.forEach { doc ->
                    try { doc.reference.delete() } catch (_: Exception) {}
                }
            }
        } catch (_: Exception) {}
    }

    fun startOrGetDirectChat(userId: String, name: String, username: String, targetExam: String): DirectChatUser {
        val existing = _directChatUsers.value.find { it.id == userId }
        if (existing != null) return existing

        persistChatRequestStatus(userId, ChatRequestStatus.ACCEPTED)
        val newChat = DirectChatUser(
            id = userId,
            name = name,
            username = username,
            targetExam = targetExam,
            avatarColor = 0xFF0F4739,
            lastMessage = "Started direct message",
            lastMessageTime = "Just now",
            requestStatus = ChatRequestStatus.ACCEPTED,
            isOnline = true
        )
        _directChatUsers.update { listOf(newChat) + it }
        return newChat
    }

    fun sendMessageRequest(userId: String, note: String = ""): DirectChatUser? {
        val currentUid = getEffectiveUserId()
        if (userId.isBlank() || userId == currentUid) return null
        val cleanNote = note.ifBlank { "Hey! I saw your profile on AceYourExam. Let's connect and prepare together!" }
        persistChatRequestStatus(userId, ChatRequestStatus.PENDING_OUTGOING)
        _directChatUsers.update { list ->
            list.map {
                if (it.id == userId) it.copy(
                    requestStatus = ChatRequestStatus.PENDING_OUTGOING,
                    lastMessage = "Request sent: $cleanNote",
                    lastMessageTime = "Just now",
                    requestMessage = cleanNote
                ) else it
            }
        }
        try {
            val reqId = "${currentUid}_${userId}"
            val reqData = hashMapOf<String, Any>(
                "fromUid" to currentUid,
                "toUid" to userId,
                "fromName" to _userName.value,
                "fromHandle" to _userHandle.value,
                "status" to "PENDING",
                "note" to cleanNote,
                "timestamp" to System.currentTimeMillis()
            )
            db.collection("friend_requests").document(reqId).set(reqData, SetOptions.merge())
        } catch (e: Exception) {
            android.util.Log.w("AppRepository", "sendChatRequest Firestore error: ${e.message}")
        }
        return _directChatUsers.value.find { it.id == userId }
    }

    fun sendMessageRequest(userId: String, name: String, username: String, targetExam: String, note: String): DirectChatUser {
        val currentUid = getEffectiveUserId()
        val cleanNote = note.ifBlank { "Hey! Saw your profile, let's connect and discuss mocks!" }
        val existing = _directChatUsers.value.find { it.id == userId }
        if (userId.isBlank() || userId == currentUid) {
            return existing ?: DirectChatUser(
                id = userId,
                name = name,
                username = username,
                targetExam = targetExam,
                avatarColor = 0xFF0F4739,
                lastMessage = "",
                lastMessageTime = "Just now",
                requestStatus = ChatRequestStatus.NONE,
                isOnline = true
            )
        }
        persistChatRequestStatus(userId, ChatRequestStatus.PENDING_OUTGOING)

        try {
            val reqId = "${currentUid}_${userId}"
            val reqData = hashMapOf<String, Any>(
                "fromUid" to currentUid,
                "toUid" to userId,
                "fromName" to _userName.value,
                "fromHandle" to _userHandle.value,
                "status" to "PENDING",
                "note" to cleanNote,
                "timestamp" to System.currentTimeMillis()
            )
            db.collection("friend_requests").document(reqId).set(reqData, SetOptions.merge())
        } catch (e: Exception) {
            android.util.Log.w("AppRepository", "sendChatRequest Firestore error: ${e.message}")
        }

        if (existing != null) {
            _directChatUsers.update { list ->
                list.map {
                    if (it.id == userId) it.copy(
                        requestStatus = ChatRequestStatus.PENDING_OUTGOING,
                        lastMessage = "Request sent: $cleanNote",
                        lastMessageTime = "Just now",
                        requestMessage = cleanNote
                    ) else it
                }
            }
            return existing.copy(requestStatus = ChatRequestStatus.PENDING_OUTGOING, requestMessage = cleanNote)
        }

        val newChat = DirectChatUser(
            id = userId,
            name = name,
            username = username,
            targetExam = targetExam,
            avatarColor = 0xFF0F4739,
            lastMessage = "Message request sent: $cleanNote",
            lastMessageTime = "Just now",
            requestStatus = ChatRequestStatus.PENDING_OUTGOING,
            isOnline = true,
            requestMessage = cleanNote
        )
        _directChatUsers.update { listOf(newChat) + it }
        return newChat
    }

    fun acceptOutgoingRequest(userId: String) {
        _directChatUsers.update { list ->
            list.map {
                if (it.id == userId) it.copy(
                    requestStatus = ChatRequestStatus.ACCEPTED,
                    lastMessage = "Request accepted! You can now chat."
                ) else it
            }
        }
    }

    private fun generateChannelReply(userPrompt: String, channelKey: String): String {
        val lower = userPrompt.lowercase()
        return when (channelKey) {
            "ssc" -> "For SSC CGL & CHSL: Tier-1 qualifying marks require balanced speed. Focus on Geometry & Cloze Tests. In 2024 shifts, Arithmetic weightage was 60% and Advanced Math was 40%!"
            "psssb" -> "PSSSB Update: Punjab GK (Punjab History, Culture, Heritage) carries direct 20 marks in Patwari & Senior Assistant. Also focus on Basic Computer & English Grammar!"
            "railway" -> "RRB NTPC & Group D Tip: General Science (Physics & Chemistry numericals) are deciding factors. Practice Unit conversions and NCERT formula sets!"
            "math" -> "Speed Math Hack: If sum of unit digits is 10 and tens digits are same (e.g., 43 x 47), answer is (4 x 5) followed by (3 x 7) = 2021! Takes just 2 seconds."
            "gk" -> "High Yield GK: Remember Article 21 (Right to Life & Personal Liberty cannot be suspended even during national emergency under Art 359)!"
            else -> generateAiReply(userPrompt)
        }
    }

    private fun generateSupportReply(userPrompt: String): String {
        val lower = userPrompt.lowercase()
        return when {
            "passkey" in lower || "password" in lower || "login" in lower ->
                "Ticket #TKT-48291 [Account Support]:\nYour account is secured with biometric/passkey. To reset or re-link, open 'You' tab -> 'Passkey Settings' -> 'Generate New Key'. If locked out, we can send a 6-digit OTP to your registered email."
            "test" in lower || "score" in lower || "rank" in lower || "submit" in lower ->
                "Ticket #TKT-48292 [Academic Support]:\nAll Mock test scores and percentiles are re-indexed every 60 seconds against the All-India server. Your latest attempt score is safely recorded in your profile history."
            "pdf" in lower || "download" in lower || "notes" in lower ->
                "Ticket #TKT-48293 [Content Desk]:\nAll formula sheets and PYQ PDFs are stored for offline use. Navigate to Tests -> 'Notes & Formula Sheets' folder and tap any document to read."
            "error" in lower || "wrong" in lower || "mistake" in lower ->
                "Ticket #TKT-48294 [Quality Assurance]:\nThank you for reporting! Our subject matter faculty reviews reported questions within 2 hours. If confirmed, bonus marks are credited automatically."
            else ->
                "Ticket #TKT-48295 [Support Agent Active]:\nThank you for reaching out to Ace Student Support. Our support executive has received your query: \"$userPrompt\". We are looking into this and will assist you right here!"
        }
    }


    fun addReactionToMessage(messageId: String, emoji: String) {
        _chatMessages.update { list ->
            list.map { msg ->
                if (msg.id == messageId) {
                    val currentCount = msg.reactions[emoji] ?: 0
                    val updatedReactions = msg.reactions.toMutableMap()
                    updatedReactions[emoji] = currentCount + 1
                    msg.copy(reactions = updatedReactions)
                } else msg
            }
        }
    }

    private fun generateAiReply(userPrompt: String): String {
        val lower = userPrompt.lowercase()
        return when {
            "math" in lower || "percentage" in lower || "calculation" in lower -> 
                "Speed Math Shortcut: To find X% of Y, calculate Y% of X! Example: 16% of 25 is difficult, but 25% of 16 is simply 16 / 4 = 4. Always look for fractional equivalents like 1/7 = 14.28%, 1/8 = 12.5%!"
            "mnemonic" in lower || "river" in lower || "polity" in lower || "article" in lower -> 
                "Polity Trick: Remember 'PARLIAMENT' emergency articles in intervals of 4: Article 352 (National Emergency), Article 356 (State/President's Rule), Article 360 (Financial Emergency). Direct marks guaranteed!"
            "strategy" in lower || "30-day" in lower || "score" in lower -> 
                "Ranker Strategy: 1) Solve 1 full mock daily in strict exam timings. 2) Spend 2 hours analyzing every incorrect question. 3) Maintain an 'Error Notebook' and revise it every Sunday."
            "idiom" in lower || "vocab" in lower || "english" in lower -> 
                "High Frequency Idioms: 1) 'Burn the candle at both ends' = Work exhaustively day & night. 2) 'Bite the bullet' = Face unavoidable difficulty with courage. 3) 'At an arm's length' = Keep distance."
            "motivation" in lower || "tired" in lower || "rank" in lower -> 
                "Remember why you started! Consistent ordinary efforts repeated every single day produce extraordinary results. Take a 5-minute break in the Focus timer, and let's get back to practice!"
            else -> 
                "Great question! I've noted your doubt. In competitive exams, speed and accuracy come from repeated practice. Check out the solved papers in the PYQ section to see how shifts frame this exact topic!"
        }
    }
}
