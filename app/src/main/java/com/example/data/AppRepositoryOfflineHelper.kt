package com.example.data

import android.content.Context
import com.example.data.supabase.SupabaseLeaderboardRepository

/**
 * Modular helper isolating v1 Local Vault hydration and Supabase Leaderboard delegation
 * so `AppRepository.kt` stays lightweight.
 */
object AppRepositoryOfflineHelper {

    data class HydratedVaultState(
        val nodes: List<FileSystemNode>,
        val examCategories: List<ExamCategory>,
        val allGovernmentExams: List<ExamCategory>,
        val subjectCategories: List<SubjectCategory>,
        val schoolClasses: List<ExamCategory>,
        val banners: List<AdBanner>,
        val notices: List<NoticeItem>,
        val pricingMap: Map<String, LocalEncryptedCacheManager.CachedPricing>
    )

    fun hydrateFromLocalVault(
        context: Context,
        deletedIds: Set<String>
    ): HydratedVaultState? {
        val bundle = LocalVaultCatalogLoader.loadSync(context) ?: return null
        val filteredNodes = if (deletedIds.isEmpty()) {
            bundle.nodes
        } else {
            bundle.nodes.filterNot { n ->
                val cleanId = n.id.trim().lowercase(java.util.Locale.ROOT)
                val cleanSlug = FolderStructureSyncService.cleanSlug(n.title)
                (!FolderStructureSyncService.isGenericLeafOrFormatSlug(cleanId) && cleanId in deletedIds) ||
                    (!FolderStructureSyncService.isGenericLeafOrFormatSlug(cleanSlug) && cleanSlug in deletedIds)
            }
        }
        return HydratedVaultState(
            nodes = filteredNodes,
            examCategories = bundle.examCategories,
            allGovernmentExams = bundle.examCategories,
            subjectCategories = bundle.subjectCategories,
            schoolClasses = bundle.schoolClasses,
            banners = LocalStaticContentProvider.defaultBanners(),
            notices = LocalStaticContentProvider.defaultNotices(),
            pricingMap = bundle.pricingMap
        )
    }

    suspend fun fetchSupabaseLeaderboard(
        period: String,
        currentUid: String,
        localSelfBuilder: () -> LeaderboardUser
    ): List<LeaderboardUser> {
        val windowKey = when (period.uppercase(java.util.Locale.ROOT)) {
            "WEEKLY" -> "weekly"
            "ALL_TIME" -> "all_time"
            else -> "daily"
        }
        return SupabaseLeaderboardRepository.fetchTopSnapshot(
            windowKey = windowKey,
            currentUid = currentUid,
            localSelfBuilder = localSelfBuilder
        )
    }
}
