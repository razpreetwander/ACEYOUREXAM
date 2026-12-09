package com.example.data

/**
 * Supplies bundled offline-ready banners and exam notices in v1 Local-First mode
 * so the Home screen renders immediately with zero Firestore `ad_banners` or `notices` reads.
 */
object LocalStaticContentProvider {

    fun defaultBanners(): List<AdBanner> = listOf(
        AdBanner(
            id = "banner_offline_v1",
            title = "All-India & Punjab Exam Prep",
            subtitle = "SSC, PSSSB, Railway, Police, Banking, Class 6–12 & Skills.",
            badgeText = "EXAMS VAULT",
            bgGradientStart = 0xFF0F4739,
            bgGradientEnd = 0xFF0284C7
        ),
        AdBanner(
            id = "banner_notes_pdf",
            title = "Smart Study Notes & A4 PDF Export",
            subtitle = "Clean revision sheets for Subjects, School & College.",
            badgeText = "PDF NOTES",
            bgGradientStart = 0xFF312E81,
            bgGradientEnd = 0xFF0F172A
        ),
        AdBanner(
            id = "banner_daily_leaderboard",
            title = "Daily 11:59 PM Top-100 Leaderboard",
            subtitle = "Build daily study minutes & accuracy to climb the rankings.",
            badgeText = "LEADERBOARD",
            bgGradientStart = 0xFF7C2D12,
            bgGradientEnd = 0xFF0F172A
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
