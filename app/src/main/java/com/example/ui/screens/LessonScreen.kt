package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import com.example.ui.components.AppRouteTransitions
import com.example.ui.components.EntranceStyle
import com.example.ui.components.ScreenEnterMotion
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LessonScreen(
    repository: AppRepository,
    onExamClick: (ExamCategory) -> Unit,
    onSubjectClick: (SubjectCategory) -> Unit,
    onFeatureClick: (String) -> Unit
) {
    val selectedGoalCategory by repository.selectedGoalCategory.collectAsState()
    val examList by repository.examCategoriesFlow.collectAsState()
    val fileSystemNodes by repository.fileSystemNodes.collectAsState()
    val subjectList by repository.subjectCategoriesFlow.collectAsState()
    val isHomeCatalogReady by repository.isHomeCatalogReady.collectAsState()
    val unlockedFolderIds by repository.unlockedFolderIds.collectAsState()
    val purchasedTestIds by repository.purchasedTestIds.collectAsState()
    val isAllUnlocked by repository.unlockAllTests.collectAsState()
    val revokedFolderIds by repository.revokedFolderIds.collectAsState()
    val accessExpiryTimestamps by repository.accessExpiryTimestamps.collectAsState()
    val userDiamonds by repository.userDiamonds.collectAsState()
    val paymentConfig by repository.paymentConfig.collectAsState()
    val adBanners by repository.adBanners.collectAsState()
    val schoolList = repository.schoolClasses
    val homeContext = LocalContext.current

    var rootNodeToUnlock by remember { mutableStateOf<com.example.data.FileSystemNode?>(null) }
    var rootPendingActionAfterUnlock by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showHomeDiamondStore by remember { mutableStateOf(false) }
    var hasRequestedFallbackSync by remember { mutableStateOf(false) }

    LaunchedEffect(isHomeCatalogReady) {
        if (isHomeCatalogReady && examList.isEmpty() && subjectList.isEmpty() && !hasRequestedFallbackSync) {
            hasRequestedFallbackSync = true
            repository.forceServerSync()
        }
    }

    val isInitialLoading = !isHomeCatalogReady || (examList.isEmpty() && subjectList.isEmpty() && fileSystemNodes.isEmpty() && !hasRequestedFallbackSync)
    if (isInitialLoading) {
        YouTubeStyleHomeSkeleton()
        return
    }

    if (rootNodeToUnlock != null) {
        val node = rootNodeToUnlock!!
        val effectivePriceInr = node.effectiveBundlePrice
        val effectiveDiamondPrice = node.effectiveBundleDiamondPrice
        val folderIdsToGrant = remember(node) {
            listOf(node.id, node.title, node.fullPath).map { it.trim() }.filter { it.isNotBlank() }.distinct()
        }
        val folderPathsToGrant = remember(node) {
            listOf(node.fullPath, node.firestorePath).map { it.trim() }.filter { it.isNotBlank() }.distinct()
        }

        DualUnlockItemDialog(
            itemTitle = node.title,
            itemSubtitle = "Unlock full access to all mock tests, PYQs & practice sets inside '${node.title}'.",
            isFolder = true,
            priceInr = effectivePriceInr,
            diamondPrice = effectiveDiamondPrice,
            studentDiamonds = userDiamonds,
            paymentConfig = paymentConfig,
            paymentMode = node.resolvedPaymentMode,
            allowCash = node.isCashAllowed,
            allowDiamonds = node.isDiamondsAllowed,
            onDismiss = {
                rootNodeToUnlock = null
                rootPendingActionAfterUnlock = null
            },
            onUnlockWithDiamonds = { expMillis, diamondCost ->
                val unlocked = repository.unlockFolderWithDiamonds(
                    folderIdsToUnlock = folderIdsToGrant,
                    diamondPrice = diamondCost,
                    bundleFolderPaths = folderPathsToGrant,
                    bundleTestIds = node.bundleTestIds,
                    expiryMillis = expMillis
                )
                if (unlocked) {
                    val nextAction = rootPendingActionAfterUnlock
                    rootNodeToUnlock = null
                    rootPendingActionAfterUnlock = null
                    android.widget.Toast.makeText(
                        homeContext,
                        "${node.title} Full Batch unlocked!",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                    nextAction?.invoke()
                }
            },
            onOpenDiamondStore = {
                showHomeDiamondStore = true
            },
            onPlayBillingSuccess = { expMillis, _ ->
                folderIdsToGrant.forEach { id ->
                    repository.unlockFolderPurchase(
                        folderIdOrPath = id,
                        bundleFolderPath = node.fullPath,
                        bundleTestIds = node.bundleTestIds,
                        expiryMillis = expMillis
                    )
                }
                val nextAction = rootPendingActionAfterUnlock
                rootNodeToUnlock = null
                rootPendingActionAfterUnlock = null
                android.widget.Toast.makeText(
                    homeContext,
                    "Payment successful! ${node.title} Full Batch unlocked.",
                    android.widget.Toast.LENGTH_LONG
                ).show()
                nextAction?.invoke()
            },
            onBrowseFreeDemos = if (node.hasAnyDemoTests) {
                {
                    val nextAction = rootPendingActionAfterUnlock
                    rootNodeToUnlock = null
                    rootPendingActionAfterUnlock = null
                    nextAction?.invoke()
                }
            } else null
        )
    }

    if (showHomeDiamondStore) {
        BuyDiamondsStoreDialog(
            studentDiamonds = userDiamonds,
            paymentConfig = paymentConfig,
            onDismiss = { showHomeDiamondStore = false },
            onPackagePurchased = { pack ->
                repository.creditPurchasedDiamonds(pack.diamonds, pack.id, pack.priceInr)
                showHomeDiamondStore = false
                android.widget.Toast.makeText(
                    homeContext,
                    "Payment successful! +${pack.diamonds} Diamonds added.",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        )
    }

    val skillTracks = remember {
        listOf(
            SkillTrackItem("skill_language_skills", "Language Skills", "Communication", "Spoken English, Grammar & Fluency", "Notes + Quiz", Icons.Default.Translate, Color(0xFF2563EB), Color(0xFFEFF6FF), "language"),
            SkillTrackItem("skill_typing_skills", "Typing Skills", "Speed & Accuracy", "PSSSB / SSC Touch Typing Mastery", "Notes + Quiz", Icons.Default.Keyboard, Color(0xFF059669), Color(0xFFECFDF5), "computer"),
            SkillTrackItem("skill_ai_prompting", "AI Prompting", "AI Productivity", "ChatGPT, Gemini & Prompt Frameworks", "Notes + Quiz", Icons.Default.AutoAwesome, Color(0xFF0D9488), Color(0xFFF0FDFA), "brain"),
            SkillTrackItem("skill_digital_marketing", "Digital Marketing", "Growth & SEO", "SEO, Meta Ads & Sales Funnels", "Notes + Quiz", Icons.Default.Campaign, Color(0xFFD97706), Color(0xFFFFFBEB), "rocket"),
            SkillTrackItem("skill_music_production", "Music Production", "Audio Engineering", "DAW Workflow, Beats, Mixing & Mastering", "Notes + Quiz", Icons.Default.MusicNote, Color(0xFF7C3AED), Color(0xFFFAF5FF), "music"),
            SkillTrackItem("skill_lyrics_writing", "Lyrics Writing", "Songwriting Craft", "Rhyme Schemes, Meter & Hooks", "Notes + Quiz", Icons.Default.Edit, Color(0xFFDC2626), Color(0xFFFEF2F2), "feather")
        )
    }

    val universityPrograms = remember {
        listOf(
            UniversityProgramItem("college_bca", "BCA", "Computer Applications", "UG", "6 Semesters", Icons.Default.Computer, Color(0xFF0D9488), Color(0xFFF0FDFA), "Top 500 Qs"),
            UniversityProgramItem("college_b_sc", "B.Sc", "Medical & Non-Medical", "UG", "6 Semesters", Icons.Default.Biotech, Color(0xFF059669), Color(0xFFECFDF5), "Top 500 Qs"),
            UniversityProgramItem("college_b_a", "B.A.", "Humanities & Arts", "UG", "6 Semesters", Icons.Default.HistoryEdu, Color(0xFF7C3AED), Color(0xFFFAF5FF), "Top 500 Qs"),
            UniversityProgramItem("college_b_ed", "B.Ed", "Teaching & Pedagogy", "UG", "4 Semesters", Icons.Default.School, Color(0xFF2563EB), Color(0xFFEFF6FF), "Top 500 Qs"),
            UniversityProgramItem("college_b_com", "B.Com", "Commerce & Finance", "UG", "6 Semesters", Icons.Default.AccountBalance, Color(0xFFD97706), Color(0xFFFFFBEB), "Top 500 Qs"),
            UniversityProgramItem("college_bba", "BBA", "Management & Business", "UG", "6 Semesters", Icons.Default.BusinessCenter, Color(0xFFEA580C), Color(0xFFFFF7ED), "Top 500 Qs"),
            UniversityProgramItem("college_b_tech", "B.Tech", "Engineering Core", "UG", "8 Semesters", Icons.Default.Engineering, Color(0xFF1D4ED8), Color(0xFFEFF6FF), "Top 500 Qs"),
            UniversityProgramItem("college_mca", "MCA", "Master of Computer App", "PG", "4 Semesters", Icons.Default.Terminal, Color(0xFF0F766E), Color(0xFFF0FDFA), "Top 500 Qs"),
            UniversityProgramItem("college_mba", "MBA", "Master of Business Admin", "PG", "4 Semesters", Icons.Default.TrendingUp, Color(0xFFB45309), Color(0xFFFFFBEB), "Top 500 Qs")
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AceBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {

        // ================= 1. RESTORED TOP HERO ANNOUNCEMENT BANNER CAROUSEL =================
        if (adBanners.isNotEmpty()) {
            val pagerState = rememberPagerState(pageCount = { adBanners.size })

            LaunchedEffect(pagerState, adBanners.size) {
                while (true) {
                    delay(4500)
                    val count = adBanners.size
                    if (count > 1) {
                        val nextPage = (pagerState.currentPage + 1) % count
                        try {
                            pagerState.animateScrollToPage(nextPage)
                        } catch (_: Exception) {}
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxWidth()
                ) { page ->
                    val banner = adBanners.getOrNull(page) ?: return@HorizontalPager
                    CustomAdminBannerItem(
                        banner = banner,
                        onFeatureClick = onFeatureClick
                    )
                }

                if (adBanners.size > 1) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(adBanners.size) { index ->
                            val isSelected = pagerState.currentPage == index
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 2.5.dp)
                                    .height(4.5.dp)
                                    .width(if (isSelected) 16.dp else 5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (isSelected) AceGreenDark else Color(0xFFCBD5E1))
                            )
                        }
                    }
                }
            }
        }

        // ================= 2. 4-CATEGORY GOAL SELECTOR =================
        // Competitive Exams, School Education, Professional Skills, University & College
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFFF8FAFC),
            shadowElevation = 2.dp,
            border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0xFFE2E8F0))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 5.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GoalCategoryTab(
                    title = "Competitive",
                    icon = Icons.Default.AccountBalance,
                    isSelected = selectedGoalCategory == MainExamSection.COMPETITIVE,
                    onClick = { repository.setSelectedGoalCategory(MainExamSection.COMPETITIVE) },
                    modifier = Modifier.weight(1f)
                )
                GoalCategoryTab(
                    title = "School",
                    icon = Icons.Default.School,
                    isSelected = selectedGoalCategory == MainExamSection.SCHOOL,
                    onClick = { repository.setSelectedGoalCategory(MainExamSection.SCHOOL) },
                    modifier = Modifier.weight(1f)
                )
                GoalCategoryTab(
                    title = "Skills",
                    icon = Icons.Default.Code,
                    isSelected = selectedGoalCategory == MainExamSection.SKILLS,
                    onClick = { repository.setSelectedGoalCategory(MainExamSection.SKILLS) },
                    modifier = Modifier.weight(1f)
                )
                GoalCategoryTab(
                    title = "University",
                    icon = Icons.Default.WorkspacePremium,
                    isSelected = selectedGoalCategory == MainExamSection.COLLEGE,
                    onClick = { repository.setSelectedGoalCategory(MainExamSection.COLLEGE) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // ================= 3. ACTIVE SECTION CONTENT =================
        AnimatedContent(
            targetState = selectedGoalCategory,
            transitionSpec = {
                AppRouteTransitions.tabTransition(initialState.ordinal, targetState.ordinal)
            },
            label = "home_goal_category_transition"
        ) { activeCategory ->
            when (activeCategory) {
                // ------------------ CATEGORY 1: GOVERNMENT & COMPETITIVE EXAMS ------------------
                MainExamSection.COMPETITIVE -> {
                    Column(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = Color.White,
                    shadowElevation = 2.dp,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF1F5F9))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp, start = 4.dp, end = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Government & Competitive Exams",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = AceTextDark
                            )
                        }

                        // Clean 2-column Exam Cards strictly from Firebase
                        val itemsToRender = examList
                        if (itemsToRender.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No competitive exams available in Cloud yet",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                        } else {
                            val nodeLookup = remember(itemsToRender, fileSystemNodes) {
                                itemsToRender.associate { item ->
                                    val candidates = fileSystemNodes.filter {
                                        it.id == item.id || it.title.equals(item.name, ignoreCase = true)
                                    }
                                    item.id to (
                                        candidates.firstOrNull { it.depth <= 2 && it.sectionType.equals("GOVERNMENT_COMPETITIVE", ignoreCase = true) && (it.isLocked || it.effectiveBundlePrice > 0 || it.effectiveBundleDiamondPrice > 0) }
                                            ?: candidates.firstOrNull { it.depth <= 2 && it.sectionType.equals("GOVERNMENT_COMPETITIVE", ignoreCase = true) }
                                            ?: candidates.firstOrNull { it.isLocked || it.effectiveBundlePrice > 0 || it.effectiveBundleDiamondPrice > 0 }
                                            ?: candidates.firstOrNull()
                                        )
                                }
                            }
                            for (rowIndex in 0 until (itemsToRender.size + 1) / 2) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    for (colIndex in 0 until 2) {
                                        val itemIndex = rowIndex * 2 + colIndex
                                        if (itemIndex < itemsToRender.size) {
                                            val item = itemsToRender[itemIndex]
                                            Box(modifier = Modifier.weight(1f)) {
                                                val matchingNode = nodeLookup[item.id]
                                                val rawIcon = matchingNode?.iconType?.ifBlank { matchingNode.iconName }?.ifBlank { item.iconType } ?: item.iconType
                                                val customBadgeText = matchingNode?.badgeText?.trim()?.takeIf {
                                                    it.isNotBlank() &&
                                                        !it.contains("Demo", ignoreCase = true) &&
                                                        !it.contains("🔒") &&
                                                        !it.contains("₹") &&
                                                        !it.contains("💎")
                                                }
                                                val customBadgeColor = if (customBadgeText != null) matchingNode?.badgeColor?.ifBlank { null } else null
                                                ExamCard(
                                                    name = item.name,
                                                    iconType = resolveFolderIconType(rawIcon, item.name),
                                                    onClick = {
                                                        onExamClick(item)
                                                    },
                                                    badgeText = customBadgeText,
                                                    badgeColor = customBadgeColor,
                                                    iconBgColorHex = matchingNode?.iconBgColor?.ifBlank { null },
                                                    iconUrl = matchingNode?.iconUrl?.takeIf {
                                                        it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
                                                    }
                                                )
                                            }
                                        } else {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Subject Wise Study with Micro-Animated Living Icons
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = Color.White,
                    shadowElevation = 2.dp,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF1F5F9))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp, start = 4.dp, end = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Subject Wise Study Matrix",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = AceTextDark,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (subjectList.isNotEmpty()) {
                                Tactile3DButton(
                                    text = "All Subjects",
                                    onClick = { onFeatureClick("all_subjects") },
                                    height = 36.dp,
                                    fontSize = 11.sp,
                                    baseColor = Color(0xFF0F4739),
                                    shadowColor = Color(0xFF10392D),
                                    horizontalPadding = 10.dp,
                                    shapeRadius = 10.dp,
                                    modifier = Modifier.widthIn(min = 106.dp)
                                )
                            }
                        }

                        val realSubjectList = remember(subjectList) {
                            subjectList.filter { it.id != "all_subjects" && !it.name.contains("View All", ignoreCase = true) }
                        }

                        if (realSubjectList.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No subjects available in Cloud yet",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                        } else {
                            val subjectColors = remember {
                                listOf(
                                Pair(Color(0xFFFFF1F2), Color(0xFFFECDD3)), // Coral/Rose
                                Pair(Color(0xFFF0F9FF), Color(0xFFBAE6FD)), // Sky Blue
                                Pair(Color(0xFFFFFBEB), Color(0xFFFDE68A)), // Amber
                                Pair(Color(0xFFECFDF5), Color(0xFFA7F3D0)), // Emerald/Mint
                                Pair(Color(0xFFF5F3FF), Color(0xFFDDD6FE)), // Lavender
                                Pair(Color(0xFFEEF2FF), Color(0xFFC7D2FE)), // Indigo
                                Pair(Color(0xFFF0FDFA), Color(0xFF99F6E4)), // Teal
                                Pair(Color(0xFFFDF2F8), Color(0xFFFBCFE8)), // Pink
                                Pair(Color(0xFFFFF7ED), Color(0xFFFED7AA)), // Orange
                                Pair(Color(0xFFECFEFF), Color(0xFFA5F3FC)), // Cyan
                                Pair(Color(0xFFF8FAFC), Color(0xFFCBD5E1)), // Slate
                                Pair(Color(0xFFF7FEE7), Color(0xFFD9F99D))  // Lime
                                )
                            }

                            // 3-column Grid of Subjects strictly from Firebase
                            for (rowIndex in 0 until (realSubjectList.size + 2) / 3) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    for (colIndex in 0 until 3) {
                                        val itemIndex = rowIndex * 3 + colIndex
                                        if (itemIndex < realSubjectList.size) {
                                            val item = realSubjectList[itemIndex]
                                            val (cardBg, cardBorder) = subjectColors[itemIndex % subjectColors.size]
                                            Box(modifier = Modifier.weight(1f)) {
                                                Surface(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .bouncyClick(scaleDown = 0.94f) {
                                                            onSubjectClick(item)
                                                        }
                                                        .shadow(2.dp, RoundedCornerShape(20.dp)),
                                                    shape = RoundedCornerShape(20.dp),
                                                    color = Color.White,
                                                    border = androidx.compose.foundation.BorderStroke(1.2.dp, cardBorder.copy(alpha = 0.5f))
                                                ) {
                                                    Box(modifier = Modifier.fillMaxWidth()) {
                                                        Column(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .background(
                                                                    Brush.verticalGradient(
                                                                        listOf(cardBg, Color.White)
                                                                    )
                                                                )
                                                                .padding(horizontal = 6.dp, vertical = 14.dp),
                                                            horizontalAlignment = Alignment.CenterHorizontally
                                                        ) {
                                                            SubjectStaticPic(
                                                                iconType = item.iconType,
                                                                subjectName = item.name,
                                                                modifier = Modifier.size(44.dp)
                                                            )
                                                            Spacer(modifier = Modifier.height(8.dp))
                                                            Text(
                                                                text = item.name,
                                                                fontSize = 12.sp,
                                                                fontWeight = FontWeight.ExtraBold,
                                                                color = AceTextDark,
                                                                maxLines = 1,
                                                                softWrap = false,
                                                                overflow = TextOverflow.Ellipsis,
                                                                textAlign = TextAlign.Center
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                    }
            }

            // ------------------ CATEGORY 2: SCHOOL EDUCATION (CLASSES 6-12) ------------------
            MainExamSection.SCHOOL -> {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = Color.White,
                    shadowElevation = 2.dp,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF1F5F9))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp, start = 4.dp, end = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "School Education (Classes 6–12)",
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = AceTextDark,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFECFDF5)
                            ) {
                                Text(
                                    text = "NCERT & State Boards",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AceGreenDark,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        // 2-column Grid of School Cards (6th to 12th)
                        val itemsToRender = schoolList
                        for (rowIndex in 0 until (itemsToRender.size + 1) / 2) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                for (colIndex in 0 until 2) {
                                    val itemIndex = rowIndex * 2 + colIndex
                                    if (itemIndex < itemsToRender.size) {
                                        val item = itemsToRender[itemIndex]
                                        val parsedGrade = item.name.filter { it.isDigit() }.toIntOrNull() ?: (itemIndex + 6)
                                        Box(modifier = Modifier.weight(1f)) {
                                            SchoolClassCard(
                                                grade = parsedGrade,
                                                name = item.name,
                                                onClick = { onExamClick(item) }
                                            )
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ------------------ CATEGORY 3: PRACTICAL SKILLS & CREATOR/CAREER TRACKS ------------------
            MainExamSection.SKILLS -> {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = Color.White,
                    shadowElevation = 2.dp,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF1F5F9))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFECFDF5),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF10B981))
                        ) {
                            Text(
                                text = "NOTES & QUIZZES",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF065F46),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "Career & Creative Skills Hub",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = AceTextDark,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = "Language, Typing Speed, AI Prompting, Digital Marketing, Music & Lyrics with PDF guides.",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF64748B),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        val itemsToRender = skillTracks
                        for (rowIndex in 0 until (itemsToRender.size + 1) / 2) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                for (colIndex in 0 until 2) {
                                    val itemIndex = rowIndex * 2 + colIndex
                                    if (itemIndex < itemsToRender.size) {
                                        val item = itemsToRender[itemIndex]
                                        Box(modifier = Modifier.weight(1f)) {
                                            SkillTrackCard(
                                                item = item,
                                                onClick = {
                                                    onExamClick(
                                                        ExamCategory(
                                                            id = item.id,
                                                            name = item.title,
                                                            subtitle = item.subtitle,
                                                            iconType = item.iconType,
                                                            questionCount = 20,
                                                            timeMinutes = 15
                                                        )
                                                    )
                                                }
                                            )
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ------------------ CATEGORY 4: UNIVERSITY & COLLEGE DEGREES ------------------
            MainExamSection.COLLEGE -> {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = Color.White,
                    shadowElevation = 2.dp,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF1F5F9))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF3E8FF),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFA855F7))
                        ) {
                            Text(
                                text = "TOP 500 EXAM SETS",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF7E22CE),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "University & College Semesters",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = AceTextDark,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = "Semester-wise most repeated Top 500 Pass Questions & printable Unit Notes for BCA, B.Sc, B.A., B.Ed, B.Com, BBA & more!",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF64748B),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        val itemsToRender = universityPrograms
                        for (rowIndex in 0 until (itemsToRender.size + 1) / 2) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                for (colIndex in 0 until 2) {
                                    val itemIndex = rowIndex * 2 + colIndex
                                    if (itemIndex < itemsToRender.size) {
                                        val item = itemsToRender[itemIndex]
                                        Box(modifier = Modifier.weight(1f)) {
                                            UniversityDegreeCard(
                                                program = item,
                                                onClick = {
                                                    onExamClick(
                                                        ExamCategory(
                                                            id = item.id,
                                                            name = item.title,
                                                            subtitle = item.streamName,
                                                            iconType = "college",
                                                            questionCount = 500,
                                                            timeMinutes = 60
                                                        )
                                                    )
                                                }
                                            )
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // ================= 4. VIBRANT ORANGE DAILY STUDY TARGET CARD =================
        ScreenEnterMotion(style = EntranceStyle.RISE_UP) {
            DailyStudyTargetCard(
                repository = repository,
                onFeatureClick = onFeatureClick
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // ================= 5. FEATURES SECTION (4 Action Cards) =================
        Text(
            text = "Features",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = AceTextDark
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Top Row: Paid Tests & Courses (Red) | Notice Board (Vibrant Green)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            com.example.ui.components.StaggeredEntrance(
                index = 0,
                style = EntranceStyle.ZOOM_POP,
                modifier = Modifier.weight(1f)
            ) {
                FeatureActionCard(
                    title = "Paid Tests\n& Courses",
                    iconVector = Icons.Filled.MenuBook,
                    badgeText = "SERIES",
                    bgColor = Color(0xFFDC2626),
                    onClick = { onFeatureClick("courses") },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            com.example.ui.components.StaggeredEntrance(
                index = 1,
                style = EntranceStyle.ZOOM_POP,
                modifier = Modifier.weight(1f)
            ) {
                FeatureActionCard(
                    title = "Notice\nBoard",
                    iconVector = Icons.Filled.Campaign,
                    badgeText = "NEW",
                    bgColor = Color(0xFF0F4739),
                    onClick = { onFeatureClick("notice_board") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Bottom Row: Attempted Tests (Blue) | Video Sessions (Teal)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            com.example.ui.components.StaggeredEntrance(
                index = 2,
                style = EntranceStyle.ZOOM_POP,
                modifier = Modifier.weight(1f)
            ) {
                FeatureActionCard(
                    title = "Attempted\nTests",
                    iconVector = Icons.Filled.Quiz,
                    badgeText = "STATS",
                    bgColor = Color(0xFF2563EB),
                    onClick = { onFeatureClick("attempted_tests") },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            com.example.ui.components.StaggeredEntrance(
                index = 3,
                style = EntranceStyle.ZOOM_POP,
                modifier = Modifier.weight(1f)
            ) {
                FeatureActionCard(
                    title = "Video\nSessions",
                    iconVector = Icons.Filled.PlayCircle,
                    badgeText = "LIVE",
                    bgColor = Color(0xFF0D9488),
                    onClick = { onFeatureClick("videos") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        com.example.ui.components.StaggeredEntrance(
            index = 4,
            style = EntranceStyle.ZOOM_POP
        ) {
            FeatureActionCard(
                title = "Saved Questions Vault",
                iconVector = Icons.Filled.Bookmark,
                badgeText = "VAULT",
                bgColor = Color(0xFF7C3AED),
                onClick = { onFeatureClick("saved_questions") },
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(30.dp))

        // Footer: "With love, from AceYourExam."
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "With love,",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF94A3B8)
            )
            Text(
                text = "from AceYourExam.",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF64748B)
            )
        }

        Spacer(modifier = Modifier.height(30.dp))
    }
}

@Composable
fun GoalCategoryTab(
    title: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (isSelected) {
        // 3D Raised Active Green Slider Pill
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(bottom = 3.dp)
                .bouncyClick(scaleDown = 0.94f) { onClick() }
        ) {
            // Bottom 3D Bevel Extrusion Shadow
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(y = 3.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF047857))
            )
            // Raised Top Surface
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AceGreen,
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.8f)),
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 8.5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = title,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    } else {
        // Unselected Tab
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.Transparent,
            modifier = modifier
                .fillMaxWidth()
                .padding(bottom = 3.dp)
                .bouncyClick(scaleDown = 0.94f) { onClick() }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 8.5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = Color(0xFF64748B),
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = title,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF475569),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun FeatureActionCard(
    title: String,
    iconVector: ImageVector,
    badgeText: String,
    bgColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(115.dp)
            .bouncyClick(scaleDown = 0.94f, onClick = onClick)
            .shadow(3.dp, RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        color = bgColor
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    lineHeight = 19.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White.copy(alpha = 0.2f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = iconVector,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = badgeText, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
fun CustomAdminBannerItem(
    banner: AdBanner,
    onFeatureClick: (String) -> Unit
) {
    val clickTarget = banner.actionUrl.ifBlank { banner.targetUrl }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(2.5f)
            .shadow(4.dp, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        color = Color.White
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable {
                    if (clickTarget.isNotBlank()) {
                        onFeatureClick(clickTarget)
                    }
                }
        ) {
            val hasImage = !banner.imageUrl.isNullOrBlank()
            val shouldShowOverlay = banner.showTextOverlay && (banner.title.isNotBlank() || !hasImage)
            if (hasImage) {
                AsyncImage(
                    model = banner.imageUrl,
                    contentDescription = banner.title.ifBlank { "Announcement Banner" },
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                // If overlay title is enabled for custom photo banners, show soft gradient scrim
                if (banner.showTextOverlay && banner.title.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.7f)
                                    )
                                )
                            )
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(banner.bgGradientStart),
                                    Color(banner.bgGradientEnd)
                                )
                            )
                        )
                )
            }

            if (shouldShowOverlay) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(end = 45.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (banner.badgeText.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color.White.copy(alpha = 0.25f)
                                ) {
                                    Text(
                                        text = banner.badgeText,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        if (banner.title.isNotBlank()) {
                            Text(
                                text = banner.title,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (banner.subtitle.isNotBlank()) {
                            Text(
                                text = banner.subtitle,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Normal,
                                color = Color.White.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.3f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Open Banner",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ComingSoonCard(title: String) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFFF8FAFC),
        shadowElevation = 2.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.WorkspacePremium,
                contentDescription = null,
                tint = Color(0xFF0F4739),
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = AceTextDark
            )
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFFE8F5E9)
            ) {
                Text(
                    text = "PRACTICE HUB",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F4739),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Select a track or test pack from the main list to begin.",
                fontSize = 13.sp,
                color = Color(0xFF64748B),
                textAlign = TextAlign.Center
            )
        }
    }
}


data class SkillTrackItem(
    val id: String,
    val title: String,
    val category: String,
    val subtitle: String,
    val badge: String,
    val icon: ImageVector,
    val accentColor: Color,
    val bgColor: Color,
    val iconType: String
)

data class UniversityProgramItem(
    val id: String,
    val title: String,
    val streamName: String,
    val level: String,
    val duration: String,
    val icon: ImageVector,
    val accentColor: Color,
    val bgColor: Color,
    val board: String
)

@Composable
fun SubjectStaticPic(
    iconType: String,
    subjectName: String,
    modifier: Modifier = Modifier
) {
    val resolvedType = com.example.ui.components.resolveFolderIconType(iconType, subjectName)
    val (bgColor, borderColor) = when (resolvedType) {
        "atom", "physics", "science" -> Color(0xFFE0F2FE) to Color(0xFF7DD3FC)
        "dna", "bio" -> Color(0xFFDCFCE7) to Color(0xFF86EFAC)
        "flask", "chem" -> Color(0xFFF3E8FF) to Color(0xFFD8B4FE)
        "calculate", "pi", "math" -> Color(0xFFFEF3C7) to Color(0xFFFDE68A)
        "psychology", "brain", "reasoning" -> Color(0xFFFCE7F3) to Color(0xFFF9A8D4)
        "globe", "geo" -> Color(0xFFE0E7FF) to Color(0xFFA5B4FC)
        "helmet", "hist" -> Color(0xFFFFEDD5) to Color(0xFFFDBA74)
        "gavel", "polity" -> Color(0xFFFEE2E2) to Color(0xFFFCA5A5)
        "rupee", "econ" -> Color(0xFFECFCCB) to Color(0xFFBEF264)
        "computer" -> Color(0xFFCCFBF1) to Color(0xFF5EEAD4)
        "leaf", "env" -> Color(0xFFD1FAE5) to Color(0xFF6EE7B7)
        "landmark", "gk" -> Color(0xFFFEF9C3) to Color(0xFFFDE047)
        "book", "teacher" -> Color(0xFFEDE9FE) to Color(0xFFC4B5FD)
        "certificate", "psssb" -> Color(0xFFFFF1F2) to Color(0xFFFECDD3)
        "school", "10th" -> Color(0xFFE0F2FE) to Color(0xFF93C5FD)
        "rocket", "neet_jee" -> Color(0xFFFFEDD5) to Color(0xFFFED7AA)
        else -> Color(0xFFF0FDF4) to Color(0xFFBBF7D0)
    }
    val localLogoAsset = remember(subjectName) {
        com.example.ui.components.BrandLogoResolver.resolveLogoAssetUri(subjectName)
    }
    if (localLogoAsset != null) {
        Surface(
            shape = RoundedCornerShape(percent = 20),
            color = Color.Transparent,
            modifier = modifier
        ) {
            com.example.ui.components.BrandLogoImage(
                assetUri = localLogoAsset,
                contentDescription = subjectName,
                cornerPercent = 20
            )
        }
        return
    }
    Surface(
        shape = CircleShape,
        color = bgColor,
        border = androidx.compose.foundation.BorderStroke(1.2.dp, borderColor),
        modifier = modifier
    ) {
        Box(contentAlignment = Alignment.Center) {
            com.example.ui.components.AceCategoryVectorIcon(
                iconType = resolvedType,
                folderName = subjectName,
                modifier = Modifier.fillMaxSize(0.64f)
            )
        }
    }
}

@Composable
fun SchoolClassCard(
    grade: Int,
    name: String,
    onClick: () -> Unit
) {
    val gradeColor = when (grade % 4) {
        1 -> Color(0xFF2563EB)
        2 -> Color(0xFF059669)
        3 -> Color(0xFFD97706)
        else -> Color(0xFF7C3AED)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .bouncyClick(scaleDown = 0.95f) { onClick() }
    ) {
        // 3D Bottom Bevel Shadow
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset(y = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFFCBD5E1))
        )
        // 3D Raised Face
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFE2E8F0)),
            modifier = Modifier.fillMaxSize()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = gradeColor.copy(alpha = 0.14f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, gradeColor.copy(alpha = 0.35f)),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "$grade",
                            fontFamily = MinecraftFontFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = 18.sp,
                            color = gradeColor
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = name,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = AceTextDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun SkillTrackCard(
    item: SkillTrackItem,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFF8FAFC),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, item.accentColor.copy(alpha = 0.25f)),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = item.bgColor,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(item.icon, contentDescription = item.title, tint = item.accentColor, modifier = Modifier.size(20.dp))
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = item.bgColor
                ) {
                    Text(
                        text = "GUIDE & QUIZ",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = item.accentColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(item.title, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = AceTextDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.subtitle, fontSize = 11.sp, color = Color(0xFF64748B), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun UniversityDegreeCard(
    program: UniversityProgramItem,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFF8FAFC),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, program.accentColor.copy(alpha = 0.25f)),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = program.bgColor,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(program.icon, contentDescription = program.title, tint = program.accentColor, modifier = Modifier.size(20.dp))
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = program.bgColor
                ) {
                    Text(
                        text = "TOP SETS",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = program.accentColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(program.title, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = AceTextDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(program.streamName, fontSize = 11.sp, color = Color(0xFF64748B), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun YouTubeStyleHomeSkeleton() {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "yt_home_shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1200f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(
                durationMillis = 1150,
                easing = androidx.compose.animation.core.LinearEasing
            ),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart
        ),
        label = "yt_home_shimmer_x"
    )

    val shimmerBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFFE2E8F0),
            Color(0xFFF8FAFC),
            Color(0xFFE2E8F0)
        ),
        start = androidx.compose.ui.geometry.Offset(translateAnim - 400f, translateAnim - 400f),
        end = androidx.compose.ui.geometry.Offset(translateAnim, translateAnim)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AceBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Hero Banner Skeleton
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(shimmerBrush)
        )

        // 2. 4-Category Goal Selector Skeleton
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            repeat(4) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(shimmerBrush)
                )
            }
        }

        // 3. Government & Competitive Exams Section Skeleton (2x2 Grid)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            shadowElevation = 2.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(210.dp)
                        .height(20.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(shimmerBrush)
                )
                repeat(2) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        repeat(2) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color(0xFFF8FAFC))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(shimmerBrush)
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.85f)
                                        .height(15.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(shimmerBrush)
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.55f)
                                        .height(12.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(shimmerBrush)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Subject Wise Study Matrix Skeleton (3x2 Grid)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            shadowElevation = 2.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(190.dp)
                        .height(20.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(shimmerBrush)
                )
                repeat(2) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        repeat(3) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFFF8FAFC))
                                    .padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(shimmerBrush)
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.8f)
                                        .height(12.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(shimmerBrush)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Daily Study Target Skeleton
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(shimmerBrush)
        )
    }
}

/**
 * Isolated composable for the 1-second study timer card so ticking every second
 * only recomposes this card instead of the entire HomeScreen.
 */
@Composable
private fun DailyStudyTargetCard(
    repository: AppRepository,
    onFeatureClick: (String) -> Unit
) {
    val dailyStudyTargetMinutes by repository.dailyStudyTargetMinutes.collectAsState()
    val todayStudySeconds by repository.todayStudySeconds.collectAsState()
    val studyRewardDiamondsPerHour by repository.studyRewardDiamondsPerHour.collectAsState()
    val customTargetRewardMap by repository.customTargetRewardMap.collectAsState()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(3.dp, RoundedCornerShape(22.dp)),
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFFEA580C)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                        .clickable { onFeatureClick("set_target") }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Daily Study Target",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit Target",
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    val studiedMinsPart = todayStudySeconds / 60
                    val studiedSecsPart = todayStudySeconds % 60
                    val safeTargetMins = dailyStudyTargetMinutes.coerceAtLeast(1)
                    val completedCycles = studiedMinsPart / safeTargetMins
                    val currentCycleTargetMins = (completedCycles + 1) * safeTargetMins
                    Text(
                        text = "${studiedMinsPart}m %02ds / $currentCycleTargetMins Min".format(studiedSecsPart),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { onFeatureClick("set_target") },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.25f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Set Target",
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Button(
                        onClick = { onFeatureClick("focus") },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Study Now",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = Color(0xFFEA580C),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val singleCycleTargetSecs = (dailyStudyTargetMinutes * 60).coerceAtLeast(60)
            val completedCyclesCount = todayStudySeconds / singleCycleTargetSecs
            val secsInCurrentCycle = todayStudySeconds % singleCycleTargetSecs
            val progressFraction = (secsInCurrentCycle.toFloat() / singleCycleTargetSecs.toFloat()).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape),
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.3f)
            )

            Spacer(modifier = Modifier.height(6.dp))

            val progressPercent = (progressFraction * 100).toInt()
            val remainingSecsInCycle = (singleCycleTargetSecs - secsInCurrentCycle).coerceAtLeast(0)
            val remainingMinsInCycle = (remainingSecsInCycle + 59) / 60
            val targetDiamonds = remember(dailyStudyTargetMinutes, studyRewardDiamondsPerHour, customTargetRewardMap) {
                repository.calculateDailyTargetDiamondReward(dailyStudyTargetMinutes)
            }
            val totalEarnedToday = completedCyclesCount * targetDiamonds
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (completedCyclesCount > 0) {
                        "Round $completedCyclesCount Done (+$totalEarnedToday) • Next: $remainingMinsInCycle min left for +$targetDiamonds "
                    } else {
                        "$progressPercent% completed • $remainingMinsInCycle min left for +$targetDiamonds "
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.95f)
                )
                CyanDiamondIcon(modifier = Modifier.size(13.dp))
            }
        }
    }
}

