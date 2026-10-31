package com.example.data

data class AccessControlState(
    val emailKey: String = "",
    val isDeleted: Boolean = false,
    val deletedMessage: String = "Your AceYourExam account has been permanently deleted by Admin. You cannot log in or create an account with this Gmail ID.",
    val isBanned: Boolean = false,
    val banReason: String = "Policy Violation",
    val isTempBlocked: Boolean = false,
    val suspensionUntilMillis: Long = 0L,
    val suspensionDurationLabel: String = "24 Hours",
    val isRestricted: Boolean = false,
    val canAttemptExams: Boolean = true,
    val restrictedReason: String? = null
) {
    fun isActivelyTempBlocked(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return isTempBlocked && suspensionUntilMillis > nowMillis
    }

    fun isBlockedFromApp(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return isDeleted || isBanned || isActivelyTempBlocked(nowMillis)
    }

    fun formatTitle(nowMillis: Long = System.currentTimeMillis()): String {
        return when {
            isDeleted -> "Account Permanently Deleted"
            isBanned -> "Permanently Banned by Admin"
            isActivelyTempBlocked(nowMillis) -> "Temporarily Blocked by Admin"
            else -> "Account Notice"
        }
    }

    fun formatBlockMessage(nowMillis: Long = System.currentTimeMillis()): String {
        val displayId = emailKey.ifBlank { "your account" }
        val cleanReason = banReason.ifBlank { "Policy Violation" }
        return when {
            isDeleted ->
                "Your AceYourExam account has been permanently deleted by Admin. You cannot log in or create an account with this Gmail ID."
            isBanned ->
                "Your ID ($displayId) has been PERMANENTLY BANNED by Admin. Reason: $cleanReason. You cannot use or log in with this ID."
            isActivelyTempBlocked(nowMillis) -> {
                val remainingMillis = (suspensionUntilMillis - nowMillis).coerceAtLeast(0L)
                val totalMinutes = (remainingMillis + 59_999L) / 60_000L
                val hours = totalMinutes / 60L
                val minutes = totalMinutes % 60L
                val formattedUnlockTime = java.text.SimpleDateFormat(
                    "dd MMM yyyy, hh:mm a",
                    java.util.Locale.ENGLISH
                ).format(java.util.Date(suspensionUntilMillis))
                val durationStr = suspensionDurationLabel.ifBlank { "${hours} Hours ${minutes} Mins" }
                "Your ID ($displayId) is TEMPORARILY BLOCKED by Admin for $durationStr.\n" +
                    "Time Remaining: ${hours}h ${minutes}m.\n" +
                    "Please try logging in again after: $formattedUnlockTime.\n" +
                    "Reason: $cleanReason"
            }
            else -> ""
        }
    }
}

data class ExamCategory(
    val id: String,
    val name: String,
    val subtitle: String,
    val iconType: String,
    val questionCount: Int,
    val timeMinutes: Int
)

data class SubjectCategory(
    val id: String,
    val name: String,
    val iconType: String,
    val topicCount: Int,
    val studiedMinutes: Int
)

data class FriendItem(
    val id: String,
    val name: String,
    val avatarType: String,
    val lastMessage: String,
    val timeAgo: String,
    val streakDays: Int,
    val isAi: Boolean = false,
    val isGroup: Boolean = false,
    val mutualFriends: Int = 2,
    val isAdded: Boolean = true
)

enum class MessageStatus {
    SENT,       // 1 Grey Tick
    DELIVERED,  // 2 Grey Ticks
    READ        // 2 Blue Ticks (WhatsApp Blue)
}

data class ChatMessage(
    val id: String,
    val sender: String,
    val text: String,
    val isFromUser: Boolean,
    val timestamp: String,
    val isSystemNotification: Boolean = false,
    val replyToSender: String? = null,
    val replyToText: String? = null,
    val reactions: Map<String, Int> = emptyMap(),
    val userReaction: String? = null,
    val channelKey: String = "all", // "all", "ssc", "psssb", "railway", "math", "gk", "support", or personal thread ID
    val isSupport: Boolean = false,
    val isPinned: Boolean = false,
    val isRead: Boolean = true,
    val status: MessageStatus = MessageStatus.READ,
    val senderColor: Long = 0xFF16A34A,
    val isEdited: Boolean = false,
    val audioDurationSec: Int = 0
)

data class TelegramGroup(
    val id: String,
    val name: String,
    val username: String = "@${id}_group",
    val description: String,
    val membersCount: Int,
    val onlineCount: Int,
    val avatarColor: Long = 0xFF0F4739,
    val lastMessage: String,
    val lastMessageSender: String,
    val lastMessageTime: String,
    val unreadCount: Int = 0,
    val isOfficialChannel: Boolean = false,
    val isMuted: Boolean = false,
    val pinnedNotice: String? = null,
    val category: String = "Exam"
)

data class GroupMember(
    val name: String,
    val username: String,
    val role: String = "Member", // "Owner", "Admin", "Member"
    val isOnline: Boolean = false,
    val statusText: String = "last seen recently",
    val avatarColor: Long = 0xFF0F4739
)

enum class ChatRequestStatus {
    NONE,
    ACCEPTED,
    PENDING_INCOMING,
    PENDING_OUTGOING,
    BLOCKED
}

data class DirectChatUser(
    val id: String,
    val name: String,
    val username: String,
    val targetExam: String,
    val bio: String = "Active student preparing on AceYourExam 📚",
    val avatarColor: Long = 0xFF2563EB,
    val lastMessage: String,
    val lastMessageTime: String,
    val unreadCount: Int = 0,
    val requestStatus: ChatRequestStatus = ChatRequestStatus.ACCEPTED,
    val isOnline: Boolean = true,
    val lastSeen: String = "last seen today at 3:26 PM",
    val requestMessage: String? = null,
    val isMuted: Boolean = false,
    val pinnedMessage: String? = null,
    val userDigit: Int = id.toIntOrNull() ?: 1,
    val joinYear: String = "2024",
    val streak: Int = 0,
    val coins: Int = 0,
    val chatWallpaper: String? = null,
    val chatColor: Long? = null,
    val userCharId: Int = 0,
    val userPoseIndex: Int = 0,
    val avatarBgColor: Long = 0xFF2563EB,
    val photoUrl: String = "",
    val bgThemeIndex: Int = 1,
    val avatarCropMode: String = "full",
    val phone: String = ""
) {
    val uidDisplay: String get() = "#$userDigit"
}


data class AdBanner(
    val id: String,
    val title: String = "",
    val subtitle: String = "",
    val imageUrl: String? = null,
    val actionUrl: String = "",
    val badgeText: String = "ANNOUNCEMENT",
    val bgGradientStart: Long = 0xFF0F4739,
    val bgGradientEnd: Long = 0xFF0F172A
) {
    val targetUrl: String get() = actionUrl
}

enum class MainExamSection {
    COMPETITIVE,
    SKILLS,
    COLLEGE,
    SCHOOL
}

data class SubjectNote(
    val id: String,
    val title: String,
    val pageCount: Int,
    val description: String,
    val pages: List<String>
)

data class SubjectCourse(
    val id: String,
    val title: String,
    val instructor: String,
    val duration: String,
    val lessonsCount: Int
)

data class SubjectPracticeTest(
    val id: String,
    val title: String,
    val questionsCount: Int,
    val marks: Int,
    val durationMins: Int
)

data class MockQuestion(
    val id: Int,
    val subject: String,
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

data class LeaderboardUser(
    val rank: Int,
    val name: String,
    val accuracy: Int,
    val studyTime: String,
    val avatarType: String = "avatar",
    val isUser: Boolean = false,
    val username: String = "@learner_${rank}",
    val targetExam: String = "UPSC CSE",
    val joinedDate: String = "Jan 2026",
    val averageScore: Double = 85.0,
    val totalTests: Int = 18,
    val goal: String = "AIR < 100",
    val streakDays: Int = 14,
    val points: Double = 94.2,
    val uid: String = "",
    val userDigit: Int = 1,
    val avatarBgColor: Long = 0xFF0284C7,
    val userCharId: Int = 0,
    val userPoseIndex: Int = 1,
    val bio: String = "",
    val photoUrl: String = "",
    val bgThemeIndex: Int = 1,
    val avatarCropMode: String = "full"
) {
    val pointsFormatted: String get() = points.toInt().toString()
}

data class NoticeItem(
    val id: String,
    val title: String,
    val date: String,
    val category: String,
    val description: String,
    val isUrgent: Boolean = false,
    val link: String? = null,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class VideoSessionItem(
    val id: String,
    val title: String,
    val videoUrl: String,
    val thumbnailUrl: String = "",
    val duration: String = "",
    val subject: String = "",
    val instructor: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class TestAttemptRecord(
    val attemptId: String,
    val testId: String,
    val testTitle: String,
    val timestamp: Long,
    val dateFormatted: String,
    val score: Double,
    val totalQuestions: Int,
    val correctCount: Int,
    val incorrectCount: Int,
    val unattemptedCount: Int,
    val accuracyPercentage: Int,
    val timeSpentSeconds: Int,
    val language: String,
    val userAnswers: Map<String, Int> = emptyMap(),
    val maxMarks: Double = totalQuestions.toDouble(),
    val marksPerCorrect: Double = 1.0,
    val negativeMarks: Double = 0.0,
    val hasNegativeMarking: Boolean = negativeMarks > 0.0,
    val subject: String = "",
    val topic: String = "",
    val attemptNumber: Int = 1,
    val percentage: Double = if (maxMarks > 0.0) ((score / maxMarks) * 100.0).coerceIn(0.0, 100.0) else 0.0,
    val positiveScore: Double = correctCount * marksPerCorrect,
    val negativePenalty: Double = if (hasNegativeMarking) incorrectCount * negativeMarks else 0.0
) {
    val pointsEarned: Int get() = (totalQuestions / 4).coerceAtLeast(1)
    val scoreInt: Int get() = score.toInt()
    val scoreFormatted: String get() = if (score % 1.0 == 0.0) score.toInt().toString() else String.format(java.util.Locale.US, "%.2f", score).trimEnd('0').trimEnd('.')
    val maxMarksFormatted: String get() = if (maxMarks % 1.0 == 0.0) maxMarks.toInt().toString() else String.format(java.util.Locale.US, "%.2f", maxMarks).trimEnd('0').trimEnd('.')
    val percentageFormatted: String get() = if (percentage % 1.0 == 0.0) percentage.toInt().toString() else String.format(java.util.Locale.US, "%.1f", percentage).trimEnd('0').trimEnd('.')
    val positiveScoreFormatted: String get() = if (positiveScore % 1.0 == 0.0) positiveScore.toInt().toString() else String.format(java.util.Locale.US, "%.2f", positiveScore).trimEnd('0').trimEnd('.')
    val negativePenaltyFormatted: String get() = if (negativePenalty % 1.0 == 0.0) negativePenalty.toInt().toString() else String.format(java.util.Locale.US, "%.2f", negativePenalty).trimEnd('0').trimEnd('.')
}

data class DailyStudyRecord(
    val dateLabel: String,
    val dayName: String,
    val minutesStudied: Int,
    val targetMinutes: Int
)

data class DayActivityLog(
    val date: String, // "yyyy-MM-dd"
    val minutesStudied: Int = 0,
    val testsAttempted: Int = 0,
    val isStreakClaimed: Boolean = false,
    val isRestDay: Boolean = false,
    val note: String = ""
)

data class FileSystemNode(
    val id: String,
    val category: String, // "Competitive", "School", "Skills", "University"
    val title: String, // Main Exam Group Title or Sub-Exam Title
    val subtitle: String = "", // e.g. "PSSSB", "Competitive"
    val examName: String, // e.g. "SSC"
    val level: Int, // 2 for Main Exam Group, 3 for Sub-Exam Folder
    val parentId: String, // Empty or "EXAM_COMPETITIVE_SSC"
    val subExamsList: List<String> = emptyList(),
    val selectedContentTypes: List<String> = emptyList(),
    val iconType: String = "shield",
    val iconName: String = "shield",
    val iconUrl: String = "",
    val iconBgColor: String = "",
    val badgeText: String = "",
    val badgeColor: String = "",
    val attachedTestIds: List<String> = emptyList(),
    val sortOrder: Int = 0,
    val folderPath: String = "",
    val firestorePath: String = "",
    val examId: String = "",
    val subExamId: String = "",
    val fullPath: String = folderPath,
    val parentPath: String = "",
    val parentName: String = "",
    val sectionType: String = "",
    val sectionTitle: String = "",
    val rootCategory: String = "Competitive",
    val depth: Int = level,
    val pathSegments: List<String> = emptyList(),
    val hasChildren: Boolean = false,
    val subfolderNames: List<String> = emptyList(),
    val status: String = "ACTIVE"
)
