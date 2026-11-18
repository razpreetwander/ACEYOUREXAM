package com.example.data

const val IMMUNE_SUPER_OWNER_EMAIL: String = "dhimanharman772@gmail.com"

fun isImmuneSuperOwner(email: String?): Boolean {
    if (email.isNullOrBlank()) return false
    val clean = email.trim().lowercase(java.util.Locale.ROOT)
    return clean == IMMUNE_SUPER_OWNER_EMAIL || clean.startsWith("dhimanharman772@")
}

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
        if (isImmuneSuperOwner(emailKey)) return false
        return isTempBlocked && suspensionUntilMillis > nowMillis
    }

    fun isBlockedFromApp(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (isImmuneSuperOwner(emailKey)) return false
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
    val negativePenalty: Double = if (hasNegativeMarking) incorrectCount * negativeMarks else 0.0,
    val isSuspectedCheat: Boolean = false
) {
    val pointsEarned: Int get() = (totalQuestions * 25) / 100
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
    val status: String = "ACTIVE",
    val isLocked: Boolean = false,
    val isPaid: Boolean = false,
    val price: Int = 0,
    val diamondPrice: Int = 0,
    val testCount: Int = 0,
    val isBatchBundle: Boolean = false,
    val hasDemoTests: Boolean = false,
    val allowFreeDemo: Boolean = false,
    val demoTestIds: List<String> = emptyList(),
    val bundleTestIds: List<String> = emptyList(),
    val bundlePrice: Int = price,
    val bundleDiamondPrice: Int = diamondPrice,
    val paymentMode: String = "",
    val allowCash: Boolean = true,
    val allowDiamonds: Boolean = true
) {
    val resolvedPaymentMode: String
        get() = resolvePaymentMode(
            rawPaymentMode = paymentMode,
            allowCash = allowCash,
            allowDiamonds = allowDiamonds,
            priceInr = if (bundlePrice > 0) bundlePrice else price,
            diamondPrice = if (bundleDiamondPrice > 0) bundleDiamondPrice else diamondPrice
        )

    val isCashAllowed: Boolean
        get() = resolvedPaymentMode != "DIAMOND_ONLY"

    val isDiamondsAllowed: Boolean
        get() = resolvedPaymentMode != "CASH_ONLY"

    val effectiveBundlePrice: Int
        get() = if (!isCashAllowed) 0 else if (bundlePrice > 0) bundlePrice else price

    val effectiveBundleDiamondPrice: Int
        get() = if (!isDiamondsAllowed) 0 else if (bundleDiamondPrice > 0) bundleDiamondPrice else diamondPrice

    val hasAnyDemoTests: Boolean
        get() = hasDemoTests || allowFreeDemo || demoTestIds.isNotEmpty()
}

fun resolvePaymentMode(
    rawPaymentMode: String?,
    allowCash: Boolean?,
    allowDiamonds: Boolean?,
    priceInr: Int,
    diamondPrice: Int
): String {
    val cleanMode = rawPaymentMode?.trim()?.uppercase(java.util.Locale.ROOT).orEmpty()
    return when {
        cleanMode == "CASH_ONLY" || cleanMode == "CASH" || cleanMode == "INR_ONLY" || cleanMode == "RUPEES_ONLY" || cleanMode == "UPI_ONLY" -> "CASH_ONLY"
        cleanMode == "DIAMOND_ONLY" || cleanMode == "DIAMONDS_ONLY" || cleanMode == "DIAMOND" || cleanMode == "GEMS_ONLY" -> "DIAMOND_ONLY"
        cleanMode == "BOTH" || cleanMode == "DUAL" || cleanMode == "ALL" -> "BOTH"
        allowCash == true && allowDiamonds == false -> "CASH_ONLY"
        allowDiamonds == true && allowCash == false -> "DIAMOND_ONLY"
        allowCash == true && allowDiamonds == true && priceInr > 0 && diamondPrice > 0 -> "BOTH"
        priceInr > 0 && diamondPrice <= 0 -> "CASH_ONLY"
        diamondPrice > 0 && priceInr <= 0 -> "DIAMOND_ONLY"
        priceInr > 0 && diamondPrice > 0 -> "BOTH"
        else -> "BOTH"
    }
}

data class DiamondPackage(
    val id: String,
    val diamonds: Int,
    val priceInr: Int,
    val label: String
)

enum class ValidityPlan(
    val id: String,
    val label: String,
    val durationMonths: Int,
    val badgeLabel: String,
    val shortLabel: String
) {
    ONE_MONTH("1_month", "1 Month", 1, "⚡ 1 Month", "1 Mo"),
    THREE_MONTHS("3_months", "3 Months", 3, "🔥 3 Months", "3 Mo"),
    SIX_MONTHS("6_months", "6 Months", 6, "⭐ 6 Months", "6 Mo"),
    TWELVE_MONTHS("12_months", "12 Months (1 Year)", 12, "👑 12 Months", "12 Mo"),
    LIFETIME("lifetime", "Lifetime Access", 0, "♾️ Lifetime", "Lifetime");

    fun calculateExpiryMillis(fromMillis: Long = System.currentTimeMillis()): Long {
        return if (durationMonths <= 0) 0L else fromMillis + durationMonths.toLong() * 30L * 24L * 60L * 60L * 1000L
    }

    fun calculatePrice(basePrice: Int): Int {
        if (basePrice <= 0) return 0
        return when (this) {
            ONE_MONTH -> (basePrice * 0.4).toInt().coerceAtLeast(1)
            THREE_MONTHS -> (basePrice * 0.65).toInt().coerceAtLeast(1)
            SIX_MONTHS -> (basePrice * 0.85).toInt().coerceAtLeast(1)
            TWELVE_MONTHS -> basePrice
            LIFETIME -> (basePrice * 1.3).toInt().coerceAtLeast(basePrice)
        }
    }

    fun calculateDiamondPrice(baseDiamondPrice: Int): Int {
        if (baseDiamondPrice <= 0) return 0
        return when (this) {
            ONE_MONTH -> (baseDiamondPrice * 0.4).toInt().coerceAtLeast(1)
            THREE_MONTHS -> (baseDiamondPrice * 0.65).toInt().coerceAtLeast(1)
            SIX_MONTHS -> (baseDiamondPrice * 0.85).toInt().coerceAtLeast(1)
            TWELVE_MONTHS -> baseDiamondPrice
            LIFETIME -> (baseDiamondPrice * 1.3).toInt().coerceAtLeast(baseDiamondPrice)
        }
    }
}

data class PaymentConfig(
    val adminUpiId: String = "",
    val merchantName: String = "AceYourExam",
    val baseDiamonds: Int = 100,
    val baseRupees: Int = 49,
    val diamondPackages: List<DiamondPackage> = defaultDiamondPackages()
) {
    companion object {
        fun defaultDiamondPackages(): List<DiamondPackage> = listOf(
            DiamondPackage(id = "pack_1", diamonds = 100, priceInr = 49, label = "Starter Pack"),
            DiamondPackage(id = "pack_2", diamonds = 250, priceInr = 99, label = "Popular Pack"),
            DiamondPackage(id = "pack_3", diamonds = 600, priceInr = 199, label = "Value Pack"),
            DiamondPackage(id = "pack_4", diamonds = 1500, priceInr = 499, label = "Mega Exam Pack")
        )
    }
}

fun formatDualPriceText(
    priceInr: Int,
    diamondPrice: Int,
    separator: String = " • ",
    paymentMode: String = ""
): String {
    val mode = resolvePaymentMode(paymentMode, null, null, priceInr, diamondPrice)
    val showCash = mode != "DIAMOND_ONLY" && priceInr > 0
    val showDiamonds = mode != "CASH_ONLY" && diamondPrice > 0
    return when {
        showCash && showDiamonds -> "₹$priceInr${separator}💎 $diamondPrice"
        showCash -> "₹$priceInr"
        showDiamonds -> "💎 $diamondPrice"
        else -> "Free"
    }
}

fun formatDualLockBadge(
    priceInr: Int,
    diamondPrice: Int,
    paymentMode: String = ""
): String {
    val mode = resolvePaymentMode(paymentMode, null, null, priceInr, diamondPrice)
    val showCash = mode != "DIAMOND_ONLY" && priceInr > 0
    val showDiamonds = mode != "CASH_ONLY" && diamondPrice > 0
    return when {
        showCash && showDiamonds -> "🔒 ₹$priceInr • 💎 $diamondPrice"
        showCash -> "🔒 ₹$priceInr"
        showDiamonds -> "🔒 💎 $diamondPrice"
        else -> "🟢 FREE DEMO"
    }
}

fun formatFolderLockOrDemoBadge(
    priceInr: Int,
    diamondPrice: Int,
    hasFreeDemo: Boolean,
    compact: Boolean = false,
    paymentMode: String = ""
): String {
    val pricePart = formatDualPriceText(priceInr, diamondPrice, paymentMode = paymentMode)
    return if (hasFreeDemo) {
        if (compact) {
            "🟢 Free Demo • 🔒 $pricePart"
        } else {
            "🟢 Free Demo Available • 🔒 Full Batch $pricePart"
        }
    } else {
        formatDualLockBadge(priceInr, diamondPrice, paymentMode = paymentMode)
    }
}

fun compareVersionStrings(v1Raw: String, v2Raw: String): Int {
    val clean1 = v1Raw.trim().lowercase().removePrefix("version").removePrefix("ver").removePrefix("v").trim()
    val clean2 = v2Raw.trim().lowercase().removePrefix("version").removePrefix("ver").removePrefix("v").trim()
    if (clean1 == clean2) return 0
    val parts1 = clean1.split(".", "-", "_").mapNotNull { it.trim().toIntOrNull() }
    val parts2 = clean2.split(".", "-", "_").mapNotNull { it.trim().toIntOrNull() }
    val maxLen = maxOf(parts1.size, parts2.size)
    for (i in 0 until maxLen) {
        val p1 = parts1.getOrElse(i) { 0 }
        val p2 = parts2.getOrElse(i) { 0 }
        if (p1 != p2) return p1.compareTo(p2)
    }
    return clean1.compareTo(clean2)
}

data class AppVersionControlState(
    val currentVersionCode: Int = 3,
    val currentVersionName: String = "0.0.1",
    val minRequiredVersionCode: Int = 1,
    val latestVersionCode: Int = 3,
    val latestVersionName: String = "0.0.1",
    val forceUpdate: Boolean = false,
    val blockedVersions: List<String> = emptyList(),
    val updateTitle: String = "New Update Available! 🚀",
    val updateMessage: String = "AceYourExam ka naya version launch ho chuka hai! Naye features, security updates aur latest test series ke liye abhi app update karein.",
    val whatsNew: List<String> = listOf(
        "✨ New Exam Tests & Real-Time Folder Sync",
        "💎 Improved Study Timer & Diamond Rewards",
        "🔒 Enhanced Paid Test Security & Faster Performance"
    ),
    val updateUrl: String = "https://github.com/Hammu605/aceyourexam-releases/releases/latest",
    val apkDirectUrl: String = "https://github.com/Hammu605/aceyourexam-releases/releases/download/latest/AceYourExam.apk"
) {
    val isCurrentVersionExplicitlyBlocked: Boolean
        get() = blockedVersions.any {
            val b = it.trim()
            b.equals(currentVersionName, ignoreCase = true) ||
                b.equals("v$currentVersionName", ignoreCase = true) ||
                b.equals(currentVersionCode.toString(), ignoreCase = true) ||
                b.equals("version $currentVersionCode", ignoreCase = true) ||
                b.equals("version $currentVersionName", ignoreCase = true)
        }

    val isUpToDate: Boolean
        get() {
            if (isCurrentVersionExplicitlyBlocked) return false
            val nameMatch = latestVersionName.isNotBlank() &&
                (latestVersionName.trim().equals(currentVersionName.trim(), ignoreCase = true) ||
                 compareVersionStrings(currentVersionName, latestVersionName) >= 0)
            val codeMatch = currentVersionCode >= latestVersionCode
            return nameMatch || codeMatch
        }

    val isOutdatedByCode: Boolean
        get() = !isUpToDate && currentVersionCode < latestVersionCode

    val isOutdatedByName: Boolean
        get() = !isUpToDate && latestVersionName.isNotBlank() &&
            compareVersionStrings(currentVersionName, latestVersionName) < 0

    val isMandatoryForceUpdateRequired: Boolean
        get() = !isUpToDate && (isCurrentVersionExplicitlyBlocked ||
            (currentVersionCode < minRequiredVersionCode) ||
            forceUpdate)

    val isAnyUpdateAvailable: Boolean
        get() = !isUpToDate && (isMandatoryForceUpdateRequired || isOutdatedByCode || isOutdatedByName)
}

