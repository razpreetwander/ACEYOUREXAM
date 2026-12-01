package com.example.data

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Isolated per-account Streak state & continuity engine (Duolingo/Snapchat style).
 * Extracted from AppRepository so streak logic stays modular and protected from unrelated edits.
 */
class StreakRepository(
    private val prefs: SharedPreferences,
    private val uidProvider: () -> String
) {
    fun getStreakKey(base: String, uid: String = uidProvider()): String = "${uid.trim().ifBlank { "1" }}_$base"
    private fun streakCountKey(uid: String): String = "streak_count_${uid.trim().ifBlank { "1" }}"
    private fun streakHighestKey(uid: String): String = "streak_highest_${uid.trim().ifBlank { "1" }}"
    private fun streakDatesKey(uid: String): String = "streak_dates_${uid.trim().ifBlank { "1" }}"
    private fun streakRestDatesKey(uid: String): String = "streak_rest_dates_${uid.trim().ifBlank { "1" }}"
    private fun lastClaimKey(uid: String): String = "last_claim_${uid.trim().ifBlank { "1" }}"
    private fun streakProtectorKey(uid: String): String = "streak_protector_${uid.trim().ifBlank { "1" }}"

    @Volatile
    var activeStreakUid: String = uidProvider()
        private set

    fun readScopedStreakCount(uid: String = uidProvider()): Int {
        val cleanUid = uid.trim().ifBlank { "1" }
        return prefs.getInt(
            streakCountKey(cleanUid),
            prefs.getInt(getStreakKey("streak_count", cleanUid), 1)
        ).coerceAtLeast(1)
    }

    fun readScopedHighestStreak(uid: String = uidProvider()): Int {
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

    fun readScopedProtectorCount(uid: String = uidProvider()): Int {
        val cleanUid = uid.trim().ifBlank { "1" }
        return prefs.getInt(
            streakProtectorKey(cleanUid),
            prefs.getInt(getStreakKey("streak_protector", cleanUid), 1)
        ).coerceAtLeast(0)
    }

    fun readScopedStreakDates(uid: String = uidProvider()): Set<String> {
        val cleanUid = uid.trim().ifBlank { "1" }
        return prefs.getStringSet(streakDatesKey(cleanUid), null)?.toSet()
            ?: prefs.getStringSet(getStreakKey("streak_dates", cleanUid), null)?.toSet()
            ?: emptySet()
    }

    fun readScopedRestDates(uid: String = uidProvider()): Set<String> {
        val cleanUid = uid.trim().ifBlank { "1" }
        return prefs.getStringSet(streakRestDatesKey(cleanUid), null)?.toSet()
            ?: prefs.getStringSet(getStreakKey("streak_rest_dates", cleanUid), null)?.toSet()
            ?: emptySet()
    }

    fun getScopedLastClaimDate(uid: String = uidProvider()): String? {
        val cleanUid = uid.trim().ifBlank { "1" }
        return prefs.getString(lastClaimKey(cleanUid), null)?.takeIf { it.isNotBlank() }
            ?: prefs.getString(getStreakKey("last_claim", cleanUid), null)?.takeIf { it.isNotBlank() }
    }

    internal val _userStreak = MutableStateFlow(readScopedStreakCount())
    val userStreak: StateFlow<Int> = _userStreak.asStateFlow()

    internal val _highestStreak = MutableStateFlow(readScopedHighestStreak())
    val highestStreak: StateFlow<Int> = _highestStreak.asStateFlow()

    internal val _streakProtectorCount = MutableStateFlow(readScopedProtectorCount())
    val streakProtectorCount: StateFlow<Int> = _streakProtectorCount.asStateFlow()

    internal val _streakDates = MutableStateFlow(readScopedStreakDates())
    val streakDates: StateFlow<Set<String>> = _streakDates.asStateFlow()

    internal val _restDates = MutableStateFlow(readScopedRestDates())
    val restDates: StateFlow<Set<String>> = _restDates.asStateFlow()

    fun saveScopedStreakState(
        uid: String = uidProvider(),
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

    fun reloadScopedStreakForUid(uid: String) {
        val cleanUid = uid.trim().ifBlank { "1" }
        activeStreakUid = cleanUid
        _userStreak.value = readScopedStreakCount(cleanUid)
        _highestStreak.value = readScopedHighestStreak(cleanUid)
        _streakProtectorCount.value = readScopedProtectorCount(cleanUid)
        _streakDates.value = readScopedStreakDates(cleanUid)
        _restDates.value = readScopedRestDates(cleanUid)
    }

    fun isStreakContinuousBetween(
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

            if (unexcusedMissedDays == 0) return true

            val protectorsNeeded = unexcusedMissedDays
            val availableProtectors = _streakProtectorCount.value
            if (protectorsNeeded == 1 && availableProtectors > 0) {
                if (consumeProtectorsIfNeeded) {
                    val uid = uidProvider()
                    val remaining = (availableProtectors - 1).coerceAtLeast(0)
                    _streakProtectorCount.value = remaining
                    val updatedRest = _restDates.value.toMutableSet()
                    unexcusedDates.forEach { updatedRest.add(it) }
                    _restDates.value = updatedRest
                    saveScopedStreakState(uid = uid, restDates = updatedRest, protectors = remaining)
                }
                return true
            } else if (protectorsNeeded > 1 && availableProtectors >= protectorsNeeded) {
                if (consumeProtectorsIfNeeded) {
                    val uid = uidProvider()
                    val remaining = (availableProtectors - protectorsNeeded).coerceAtLeast(0)
                    _streakProtectorCount.value = remaining
                    val updatedRest = _restDates.value.toMutableSet()
                    unexcusedDates.take(protectorsNeeded).forEach { updatedRest.add(it) }
                    _restDates.value = updatedRest
                    saveScopedStreakState(uid = uid, restDates = updatedRest, protectors = remaining)
                }
                return true
            }

            false
        } catch (_: Exception) {
            false
        }
    }

    fun computeActiveStreakFromDates(datesSet: Set<String>): Int {
        if (datesSet.isEmpty()) return 1
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val sortedDates = datesSet.mapNotNull { dStr ->
                try { sdf.parse(dStr)?.let { dStr to it } } catch (_: Exception) { null }
            }.sortedBy { it.second.time }

            if (sortedDates.isEmpty()) return 1

            var activeStreak = 1
            for (i in 1 until sortedDates.size) {
                val prevStr = sortedDates[i - 1].first
                val currStr = sortedDates[i].first
                if (prevStr == currStr) continue
                if (isStreakContinuousBetween(prevStr, currStr, consumeProtectorsIfNeeded = false)) {
                    activeStreak++
                } else {
                    activeStreak = 1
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
}
