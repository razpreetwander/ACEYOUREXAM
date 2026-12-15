package com.example.data

/**
 * Supplies bundled offline-ready banners and exam notices in v1 Local-First mode
 * so the Home screen renders immediately with zero Firestore `ad_banners` or `notices` reads.
 */
object LocalStaticContentProvider {

    private const val HERO_BANNER_ASSET_PREFIX = "file:///android_asset/vault_media/banners/"

    fun defaultBanners(): List<AdBanner> = listOf(
        AdBanner(
            id = "banner_hero_z1_exam_study",
            title = "Exam Season • SSC, Banking & Police",
            subtitle = "Exams paas hain — Get Tests",
            imageUrl = "${HERO_BANNER_ASSET_PREFIX}1_exam_study.webp",
            actionUrl = "mock_tests",
            badgeText = "EXAM SEASON",
            bgGradientStart = 0xFFFB923C,
            bgGradientEnd = 0xFFFDBA74,
            showTextOverlay = false
        ),
        AdBanner(
            id = "banner_hero_c1_test_first",
            title = "Game Baad Mein, Test Pehle!",
            subtitle = "Roz ek test, roz thoda behtar.",
            imageUrl = "${HERO_BANNER_ASSET_PREFIX}chat_1_test_first.webp",
            actionUrl = "hero_start_test",
            badgeText = "DAILY TEST",
            bgGradientStart = 0xFF22C55E,
            bgGradientEnd = 0xFF15803D,
            showTextOverlay = false
        ),
        AdBanner(
            id = "banner_hero_z2_vr_diamonds",
            title = "Diamond Zone • Buy Diamonds",
            subtitle = "VR jaisa maza, diamonds lao!",
            imageUrl = "${HERO_BANNER_ASSET_PREFIX}2_vr_diamonds.webp",
            actionUrl = "buy_diamonds",
            badgeText = "DIAMOND ZONE",
            bgGradientStart = 0xFF6D28D9,
            bgGradientEnd = 0xFF4C1D95,
            showTextOverlay = false
        ),
        AdBanner(
            id = "banner_hero_c2_champ_unlock",
            title = "Dino Champ Unlock Karo • 400 Diamonds",
            subtitle = "400 diamonds mein Champ aur uske poses.",
            imageUrl = "${HERO_BANNER_ASSET_PREFIX}chat_2_champ_unlock.webp",
            actionUrl = "hero_unlock_champ",
            badgeText = "DINO CHAMP",
            bgGradientStart = 0xFF3B82F6,
            bgGradientEnd = 0xFF1D4ED8,
            showTextOverlay = false
        ),
        AdBanner(
            id = "banner_hero_z5_ladki_unlock",
            title = "Ladki Dino Aa Gayi • 300 Diamonds",
            subtitle = "300 Diamonds • 4 Poses • Unlock Now",
            imageUrl = "${HERO_BANNER_ASSET_PREFIX}5_ladki_unlock.webp",
            actionUrl = "hero_unlock_ladki",
            badgeText = "NEW CHARACTER",
            bgGradientStart = 0xFFEC4899,
            bgGradientEnd = 0xFFBE185D,
            showTextOverlay = false
        ),
        AdBanner(
            id = "banner_hero_c3_poses",
            title = "Ulta-Pulta Naye Poses!",
            subtitle = "Naye poses dekho aur apna favourite chuno.",
            imageUrl = "${HERO_BANNER_ASSET_PREFIX}chat_3_poses.webp",
            actionUrl = "hero_see_poses",
            badgeText = "SEE POSES",
            bgGradientStart = 0xFFEC4899,
            bgGradientEnd = 0xFFDB2777,
            showTextOverlay = false
        ),
        AdBanner(
            id = "banner_hero_z6_speed",
            title = "Ghadi Chalu, Speed Badhao!",
            subtitle = "Timed tests & Accuracy — Practice Now",
            imageUrl = "${HERO_BANNER_ASSET_PREFIX}6_speed.webp",
            actionUrl = "all_subjects",
            badgeText = "SPEED PRACTICE",
            bgGradientStart = 0xFF14B8A6,
            bgGradientEnd = 0xFF0F766E,
            showTextOverlay = false
        ),
        AdBanner(
            id = "banner_hero_c5_chai_break",
            title = "Chai-Break Ho Gaya? Ab Test!",
            subtitle = "Chhota sa break, phir wapas padhai.",
            imageUrl = "${HERO_BANNER_ASSET_PREFIX}chat_5_chai_break.webp",
            actionUrl = "hero_resume_test",
            badgeText = "RESUME TEST",
            bgGradientStart = 0xFF8B5CF6,
            bgGradientEnd = 0xFF6D28D9,
            showTextOverlay = false
        ),
        AdBanner(
            id = "banner_hero_z8_choose_dino",
            title = "Dino Squad • Apna Dino Chuno!",
            subtitle = "100 / 200 / 300 / 400 Diamonds",
            imageUrl = "${HERO_BANNER_ASSET_PREFIX}8_choose.webp",
            actionUrl = "hero_choose_character",
            badgeText = "DINO SQUAD",
            bgGradientStart = 0xFFF59E0B,
            bgGradientEnd = 0xFFD97706,
            showTextOverlay = false
        ),
        AdBanner(
            id = "banner_hero_c4_speed_practice",
            title = "Super Speed Practice!",
            subtitle = "Time ke saath test do, speed badhao.",
            imageUrl = "${HERO_BANNER_ASSET_PREFIX}chat_4_speed_practice.webp",
            actionUrl = "all_subjects",
            badgeText = "PRACTICE NOW",
            bgGradientStart = 0xFF14B8A6,
            bgGradientEnd = 0xFF0D9488,
            showTextOverlay = false
        ),
        AdBanner(
            id = "banner_hero_z4_champ_unlock",
            title = "New Character • Dino Champ 400 Diamonds",
            subtitle = "400 Diamonds • 4 Poses — Unlock Champ",
            imageUrl = "${HERO_BANNER_ASSET_PREFIX}4_champ_unlock.webp",
            actionUrl = "hero_unlock_champ",
            badgeText = "UNLOCK CHAMP",
            bgGradientStart = 0xFF3B82F6,
            bgGradientEnd = 0xFF1D4ED8,
            showTextOverlay = false
        ),
        AdBanner(
            id = "banner_hero_c6_choose_dino",
            title = "Apna Dino Chuno • Choose Character",
            subtitle = "Tests do, diamonds kamao, unlock karo.",
            imageUrl = "${HERO_BANNER_ASSET_PREFIX}chat_6_choose_dino.webp",
            actionUrl = "hero_choose_character",
            badgeText = "CHARACTERS",
            bgGradientStart = 0xFFF59E0B,
            bgGradientEnd = 0xFFD97706,
            showTextOverlay = false
        ),
        AdBanner(
            id = "banner_hero_z3_test_first",
            title = "Daily Practice • Game Baad Mein, Test Pehle!",
            subtitle = "Roz 1 test • Score dekho — Start Test",
            imageUrl = "${HERO_BANNER_ASSET_PREFIX}3_test_first.webp",
            actionUrl = "hero_start_test",
            badgeText = "DAILY PRACTICE",
            bgGradientStart = 0xFF22C55E,
            bgGradientEnd = 0xFF15803D,
            showTextOverlay = false
        ),
        AdBanner(
            id = "banner_hero_z7_break_resume",
            title = "Break Khatam • Chai-Break Ho Gaya? Ab Test!",
            subtitle = "Focus on • Phone side mein — Resume Test",
            imageUrl = "${HERO_BANNER_ASSET_PREFIX}7_break.webp",
            actionUrl = "hero_resume_test",
            badgeText = "BREAK KHATAM",
            bgGradientStart = 0xFF8B5CF6,
            bgGradientEnd = 0xFF6D28D9,
            showTextOverlay = false
        )
    )

    fun defaultNotices(): List<NoticeItem> = listOf(
        NoticeItem(
            id = "notice_rrb_ntpc_pack",
            title = "RRB NTPC CBT-1 Bilingual Short Practice Sets Added",
            date = "Live Now",
            category = "Railway",
            description = "10 verified Hindi + English CBT-1 practice sets (General Awareness, Maths & Reasoning) + Full Mock Demo 01 are ready under Railway -> RRB NTPC.",
            isUrgent = true
        ),
        NoticeItem(
            id = "notice_notes_pdf_engine",
            title = "Low-Storage Notes + Instant A4 PDF Export",
            date = "Feature Live",
            category = "Study Material",
            description = "Open any Study Notes inside Subjects, Class 6–12, Skills, or College and tap 'Export PDF' to save crisp printable sheets to your Downloads folder.",
            isUrgent = false
        ),
        NoticeItem(
            id = "notice_college_top500",
            title = "University Semester Top-500 Pass Sets Live",
            date = "New Release",
            category = "College",
            description = "Explore BCA, B.Sc, B.A., B.Ed, B.Com, BBA, B.Tech, MCA & MBA semester subjects with Top 500 repeated exam questions.",
            isUrgent = false
        )
    )
}
