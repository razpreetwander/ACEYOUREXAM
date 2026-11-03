package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * Resolves a rich, deterministic icon type for any exam or folder based on its explicit iconType
 * and its display name (supporting both English and Hindi/Punjabi exam terms).
 */
fun resolveFolderIconType(iconType: String, folderName: String = ""): String {
    val cleanExplicit = iconType.trim().lowercase(java.util.Locale.ROOT)
    val cleanName = folderName.trim().lowercase(java.util.Locale.ROOT)
    val combined = "$cleanExplicit $cleanName".trim()

    return when {
        combined.contains("police") || combined.contains("constable") || combined.contains("daroga") ||
            combined.contains("home guard") || combined.contains("पुलिस") || combined.contains("सिपाही") ||
            combined.contains("दरोगा") || cleanExplicit == "local_police" || cleanExplicit == "security" -> "police"

        combined.contains("jail") || combined.contains("warder") || combined.contains("prison") ||
            combined.contains("जेल") || cleanExplicit == "bars" -> "bars"

        combined.contains("nda") || combined.contains("cds") || combined.contains("defence") ||
            combined.contains("defense") || combined.contains("army") || combined.contains("navy") ||
            combined.contains("airforce") || combined.contains("air force") || combined.contains("agniveer") ||
            combined.contains("afcat") || combined.contains("bsf") || combined.contains("crpf") ||
            combined.contains("cisf") || combined.contains("itbp") || combined.contains("ssb") ||
            combined.contains("सेना") || combined.contains("फौज") || combined.contains("अग्निवीर") ||
            cleanExplicit == "swords" || cleanExplicit == "military_tech" -> "swords"

        combined.contains("upsc") || combined.contains("civil service") || combined.contains("ias") ||
            combined.contains("ips") || combined.contains("ifs") || combined.contains("सिविल") ||
            cleanExplicit == "columns" || cleanExplicit == "account_balance" -> "columns"

        combined.contains("pcs") || combined.contains("psc") || combined.contains("ras") ||
            combined.contains("hcs") || combined.contains("kas") || combined.contains("state exam") ||
            combined.contains("राज्य") || cleanExplicit == "building" || cleanExplicit == "location_city" -> "building"

        combined.contains("psssb") || combined.contains("hssc") || combined.contains("upsssc") ||
            combined.contains("rssb") || combined.contains("rsmssb") || combined.contains("dsssb") ||
            combined.contains("bssc") || combined.contains("jssc") || combined.contains("ossc") ||
            combined.contains("patwari") || combined.contains("lekhpal") || combined.contains("vdo") ||
            combined.contains("gram sevak") || combined.contains("kanungo") || combined.contains("tehsildar") ||
            combined.contains("revenue") || combined.contains("पटवारी") || combined.contains("लेखपाल") ||
            combined.contains("ग्राम") || cleanExplicit == "certificate" || cleanExplicit == "verified" -> "certificate"

        combined.contains("ssc") || combined.contains("cgl") || combined.contains("chsl") ||
            combined.contains("mts") || combined.contains("cpo") || combined.contains("steno") ||
            combined.contains("gd") || combined.contains("staff selection") ||
            cleanExplicit == "shield" || cleanExplicit == "ssc" -> "shield"

        combined.contains("cet") || combined.contains("group c") || combined.contains("group d") ||
            combined.contains("group-c") || combined.contains("group-d") || combined.contains("common eligibility") ||
            combined.contains("ग्रुप") || cleanExplicit == "clipboard" || cleanExplicit == "assignment" -> "clipboard"

        combined.contains("bank") || combined.contains("ibps") || combined.contains("sbi") ||
            combined.contains("rbi") || combined.contains("nabard") || combined.contains("lic") ||
            combined.contains("insurance") || combined.contains("clerk") || combined.contains("excise") ||
            combined.contains("taxation") || combined.contains("finance") || combined.contains("account") ||
            combined.contains("econ") || combined.contains("बैंक") || combined.contains("क्लर्क") ||
            combined.contains("अर्थव्यवस्था") || cleanExplicit == "rupee" || cleanExplicit == "currency_rupee" ||
            cleanExplicit == "trending_up" || cleanExplicit == "savings" -> "rupee"

        combined.contains("railway") || combined.contains("rrb") || combined.contains("ntpc") ||
            combined.contains("alp") || combined.contains("rpf") || combined.contains("metro") ||
            combined.contains("रेलवे") || cleanExplicit == "railway" || cleanExplicit == "train" -> "railway"

        combined.contains("tet") || combined.contains("ctet") || combined.contains("pstet") ||
            combined.contains("htet") || combined.contains("reet") || combined.contains("uptet") ||
            combined.contains("mptet") || combined.contains("kvs") || combined.contains("nvs") ||
            combined.contains("emrs") || combined.contains("teacher") || combined.contains("teaching") ||
            combined.contains("master cadre") || combined.contains("lecturer") || combined.contains("ugc") ||
            combined.contains("शिक्षक") || combined.contains("अध्यापक") ||
            cleanExplicit == "teacher" || cleanExplicit == "menu_book" || cleanExplicit == "auto_stories" -> "book"

        combined.contains("court") || combined.contains("judiciary") || combined.contains("law") ||
            combined.contains("legal") || combined.contains("clat") || combined.contains("polity") ||
            combined.contains("constitution") || combined.contains("न्याय") || combined.contains("कोर्ट") ||
            combined.contains("संविधान") || cleanExplicit == "gavel" || cleanExplicit == "balance" -> "gavel"

        combined.contains("medical") || combined.contains("nursing") || combined.contains("anm") ||
            combined.contains("gnm") || combined.contains("mphw") || combined.contains("aiims") ||
            combined.contains("pharma") || combined.contains("health") || combined.contains("cho") ||
            combined.contains("नर्सिंग") || combined.contains("मेडिकल") || cleanExplicit == "medical" ||
            cleanExplicit == "local_hospital" || cleanExplicit == "health_and_safety" -> "medical"

        combined.contains("neet") || combined.contains("jee") || combined.contains("engineering") ||
            combined.contains("gate") || combined.contains("iti") || combined.contains("polytechnic") ||
            combined.contains("technical") || combined.contains("draftsman") || combined.contains("electrician") ||
            combined.contains("इंजीनियरिंग") || cleanExplicit == "rocket" || cleanExplicit == "engineering" -> "rocket"

        combined.contains("agri") || combined.contains("krishi") || combined.contains("forest") ||
            combined.contains("environment") || combined.contains("van") || combined.contains("fci") ||
            combined.contains("कृषि") || combined.contains("वन") || combined.contains("पर्यावरण") ||
            cleanExplicit == "leaf" || cleanExplicit == "eco" || cleanExplicit == "env" -> "leaf"

        combined.contains("computer") || combined.contains("cyber") || combined.contains("typing") ||
            combined.contains("data entry") || combined.contains("copa") || combined.contains("hartron") ||
            combined.contains("कंप्यूटर") || cleanExplicit == "computer" || cleanExplicit == "laptop" -> "computer"

        combined.contains("10th") || combined.contains("matric") || combined.contains("दसवीं") ||
            cleanExplicit == "school" || cleanExplicit == "10th_level" -> "school"

        combined.contains("+2") || combined.contains("12th") || combined.contains("inter") ||
            combined.contains("बारहवीं") || combined.contains("स्नातक") || combined.contains("graduat") ||
            cleanExplicit in setOf("plus_two", "plus_two_level", "workspace_premium", "history_edu") -> "+2"

        combined.contains("mock") || combined.contains("test series") || combined.contains("full test") ||
            combined.contains("मॉक") || cleanExplicit == "quiz" -> "mock_test"

        combined.contains("pyq") || combined.contains("previous") || combined.contains("old paper") ||
            combined.contains("solved") || combined.contains("पिछले") || cleanExplicit == "emoji_events" ||
            cleanExplicit == "trophy" -> "trophy"

        combined.contains("math") || combined.contains("quant") || combined.contains("arith") ||
            combined.contains("algebra") || combined.contains("geometry") || combined.contains("trigo") ||
            combined.contains("mensuration") || combined.contains("number system") || combined.contains("data interpretation") ||
            combined.contains("गणित") || cleanExplicit == "pi" || cleanExplicit == "calculate" -> "calculate"

        combined.contains("reason") || combined.contains("logic") || combined.contains("aptitude") ||
            combined.contains("mental") || combined.contains("puzzle") || combined.contains("syllogism") ||
            combined.contains("रीजनिंग") || combined.contains("तर्कशक्ति") ||
            cleanExplicit == "brain" || cleanExplicit == "psychology" -> "psychology"

        combined.contains("geo") || combined.contains("map") || combined.contains("atlas") ||
            combined.contains("world") || combined.contains("solar") || combined.contains("भूगोल") ||
            cleanExplicit == "globe" -> "globe"

        combined.contains("hist") || combined.contains("ancient") || combined.contains("medieval") ||
            combined.contains("modern india") || combined.contains("freedom") || combined.contains("culture") ||
            combined.contains("art") || combined.contains("इतिहास") || cleanExplicit == "helmet" -> "helmet"

        combined.contains("bio") || combined.contains("zoology") || combined.contains("botany") ||
            combined.contains("anatomy") || combined.contains("life science") || combined.contains("जीव") ||
            cleanExplicit == "dna" -> "dna"

        combined.contains("chem") || combined.contains("organic") || combined.contains("inorganic") ||
            combined.contains("periodic") || combined.contains("रसायन") || cleanExplicit == "flask" -> "flask"

        combined.contains("phys") || combined.contains("general science") || combined.contains("science") ||
            combined.contains("mechanics") || combined.contains("optics") || combined.contains("विज्ञान") ||
            combined.contains("भौतिक") || cleanExplicit == "atom" || cleanExplicit == "science" -> "atom"

        combined.contains("gk") || combined.contains("general knowledge") || combined.contains("general awareness") ||
            combined.contains("current") || combined.contains("affair") || combined.contains("static") ||
            combined.contains("punjab") || combined.contains("haryana") || combined.contains("rajasthan") ||
            combined.contains("bihar") || combined.contains("up ") || combined.contains("mp ") ||
            combined.contains("india") || combined.contains("सामान्य ज्ञान") ||
            combined.contains("करंट") || cleanExplicit == "landmark" -> "landmark"

        combined.contains("english") || combined.contains("vocab") || combined.contains("comprehension") ||
            combined.contains("literature") || combined.contains("अंग्रेजी") -> "book"

        combined.contains("hindi") || combined.contains("punjabi") || combined.contains("sanskrit") ||
            combined.contains("grammar") || combined.contains("language") || combined.contains("हिंदी") ||
            combined.contains("पंजाबी") || combined.contains("व्याकरण") -> "certificate"

        combined.contains("pedagogy") || combined.contains("child") || combined.contains("cdp") ||
            combined.contains("teaching aptitude") || combined.contains("बाल विकास") -> "school"

        combined.contains("practice") || combined.contains("short") || combined.contains("quiz") ||
            combined.contains(" प्रैक्टिस") -> "trophy"

        combined.contains("note") || combined.contains("pdf") || combined.contains("material") ||
            combined.contains("नोट्स") -> "book"

        else -> {
            if (cleanName.isNotBlank()) {
                val fallbackIcons = listOf(
                    "atom", "globe", "calculate", "psychology", "helmet",
                    "gavel", "rupee", "dna", "flask", "landmark",
                    "computer", "leaf", "book", "rocket", "shield", "certificate"
                )
                val idx = kotlin.math.abs(cleanName.hashCode()) % fallbackIcons.size
                fallbackIcons[idx]
            } else {
                "folder"
            }
        }
    }
}

/**
 * High quality custom vector icons designed to match Canva PDF layouts exactly
 */
@Composable
fun AceCategoryVectorIcon(
    iconType: String,
    modifier: Modifier = Modifier.size(36.dp),
    folderName: String = ""
) {
    val resolvedType = resolveFolderIconType(iconType, folderName)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        when (resolvedType) {
            "shield", "ssc" -> drawSscShield(w, h)
            "train", "railway", "car", "vehicle" -> drawExamEmblem(w, h)
            "swords", "defence" -> drawDefenceSwords(w, h)
            "columns", "upsc" -> drawUpscColumns(w, h)
            "building", "pcs" -> drawPcsBuilding(w, h)
            "certificate", "psssb" -> drawPsssbCertificate(w, h)
            "clipboard", "cet", "mock_test" -> drawCetClipboard(w, h)
            "police", "punjab_police" -> drawPoliceBadge(w, h)
            "bars", "jail_warder" -> drawJailWarder(w, h)
            "book", "teacher" -> drawTeacherBook(w, h)
            "rocket", "neet_jee" -> drawNeetJeeAtomRocket(w, h)
            "computer" -> drawComputerLaptop(w, h)
            "medical" -> drawMedicalBadge(w, h)
            "trophy", "pyq", "practice" -> drawTrophyMedal(w, h)
            "folder" -> drawExamFolderBadge(w, h)
            "calendar", "all_exams", "all_subjects" -> drawViewAllGrid(w, h)
            // Subjects
            "globe", "geo" -> drawGeographyGlobe(w, h)
            "helmet", "hist" -> drawHistoryHelmet(w, h)
            "gavel", "polity" -> drawPolityScales(w, h)
            "rupee", "econ" -> drawEconomyRupee(w, h)
            "pi", "math", "calculate" -> drawMathPi(w, h)
            "brain", "reasoning", "psychology" -> drawReasoningBrain(w, h)
            "dna", "bio" -> drawBiologyDna(w, h)
            "flask", "chem" -> drawChemistryFlask(w, h)
            "atom", "physics" -> drawPhysicsAtom(w, h)
            "leaf", "env" -> drawEnvironmentLeaf(w, h)
            "landmark", "gk" -> drawStaticGkLandmark(w, h)
            "school", "10th", "10th_level" -> drawSchoolCap(w, h)
            "+2", "12th", "plus_two", "plus_two_level", "workspace_premium", "history_edu" -> drawHigherSecondaryGraduation(w, h)
            else -> drawExamFolderBadge(w, h)
        }
    }
}

private fun DrawScope.drawSscShield(w: Float, h: Float) {
    // Elegant navy/gold crest
    val shieldPath = Path().apply {
        moveTo(w * 0.5f, h * 0.08f)
        lineTo(w * 0.88f, h * 0.22f)
        lineTo(w * 0.88f, h * 0.58f)
        cubicTo(w * 0.88f, h * 0.82f, w * 0.5f, h * 0.95f, w * 0.5f, h * 0.95f)
        cubicTo(w * 0.5f, h * 0.95f, w * 0.12f, h * 0.82f, w * 0.12f, h * 0.58f)
        lineTo(w * 0.12f, h * 0.22f)
        close()
    }
    drawPath(
        shieldPath,
        brush = Brush.verticalGradient(listOf(Color(0xFF1E3A8A), Color(0xFF2563EB)))
    )
    // Golden star in center
    val starPath = Path().apply {
        moveTo(w * 0.5f, h * 0.32f)
        lineTo(w * 0.55f, h * 0.44f)
        lineTo(w * 0.68f, h * 0.45f)
        lineTo(w * 0.58f, h * 0.53f)
        lineTo(w * 0.62f, h * 0.66f)
        lineTo(w * 0.5f, h * 0.58f)
        lineTo(w * 0.38f, h * 0.66f)
        lineTo(w * 0.42f, h * 0.53f)
        lineTo(w * 0.32f, h * 0.45f)
        lineTo(w * 0.45f, h * 0.44f)
        close()
    }
    drawPath(starPath, color = Color(0xFFFBBF24))
}

private fun DrawScope.drawExamEmblem(w: Float, h: Float) {
    // Elegant open exam book with gold bookmark ribbon (No vehicles/cars)
    val bookLeft = Path().apply {
        moveTo(w * 0.5f, h * 0.30f)
        cubicTo(w * 0.38f, h * 0.26f, w * 0.22f, h * 0.27f, w * 0.14f, h * 0.32f)
        lineTo(w * 0.14f, h * 0.74f)
        cubicTo(w * 0.22f, h * 0.69f, w * 0.38f, h * 0.68f, w * 0.5f, h * 0.72f)
        close()
    }
    drawPath(bookLeft, brush = Brush.linearGradient(listOf(Color(0xFF0284C7), Color(0xFF0369A1))))

    val bookRight = Path().apply {
        moveTo(w * 0.5f, h * 0.30f)
        cubicTo(w * 0.62f, h * 0.26f, w * 0.78f, h * 0.27f, w * 0.86f, h * 0.32f)
        lineTo(w * 0.86f, h * 0.74f)
        cubicTo(w * 0.78f, h * 0.69f, w * 0.62f, h * 0.68f, w * 0.5f, h * 0.72f)
        close()
    }
    drawPath(bookRight, brush = Brush.linearGradient(listOf(Color(0xFF0EA5E9), Color(0xFF0284C7))))

    // Golden bookmark ribbon in center
    val ribbon = Path().apply {
        moveTo(w * 0.46f, h * 0.24f)
        lineTo(w * 0.54f, h * 0.24f)
        lineTo(w * 0.54f, h * 0.55f)
        lineTo(w * 0.50f, h * 0.48f)
        lineTo(w * 0.46f, h * 0.55f)
        close()
    }
    drawPath(ribbon, color = Color(0xFFF59E0B))
}

private fun DrawScope.drawDefenceSwords(w: Float, h: Float) {
    // Crossed swords in deep gold & crimson
    drawLine(
        brush = Brush.linearGradient(listOf(Color(0xFFD97706), Color(0xFF92400E))),
        start = Offset(w * 0.18f, h * 0.82f),
        end = Offset(w * 0.82f, h * 0.18f),
        strokeWidth = w * 0.09f,
        cap = StrokeCap.Round
    )
    drawLine(
        brush = Brush.linearGradient(listOf(Color(0xFFD97706), Color(0xFF92400E))),
        start = Offset(w * 0.82f, h * 0.82f),
        end = Offset(w * 0.18f, h * 0.18f),
        strokeWidth = w * 0.09f,
        cap = StrokeCap.Round
    )
    // Hilt crossguards
    drawLine(Color(0xFFB45309), Offset(w * 0.22f, h * 0.68f), Offset(w * 0.36f, h * 0.82f), strokeWidth = w * 0.07f, cap = StrokeCap.Round)
    drawLine(Color(0xFFB45309), Offset(w * 0.78f, h * 0.68f), Offset(w * 0.64f, h * 0.82f), strokeWidth = w * 0.07f, cap = StrokeCap.Round)
    // Center emblem shield
    drawCircle(Color(0xFFDC2626), radius = w * 0.16f, center = Offset(w * 0.5f, h * 0.5f))
    drawCircle(Color(0xFFFDE68A), radius = w * 0.08f, center = Offset(w * 0.5f, h * 0.5f))
}

private fun DrawScope.drawUpscColumns(w: Float, h: Float) {
    // Classical Pillars / Ashoka Emblem motif in Royal Indigo
    val indigo = Color(0xFF4338CA)
    // Pediment triangle
    val roof = Path().apply {
        moveTo(w * 0.5f, h * 0.14f)
        lineTo(w * 0.86f, h * 0.32f)
        lineTo(w * 0.14f, h * 0.32f)
        close()
    }
    drawPath(roof, color = indigo)
    // Architrave beam
    drawRect(indigo, topLeft = Offset(w * 0.12f, h * 0.33f), size = Size(w * 0.76f, h * 0.07f))
    // 3 Columns
    val colW = w * 0.12f
    val colH = h * 0.36f
    drawRect(indigo, topLeft = Offset(w * 0.20f, h * 0.42f), size = Size(colW, colH))
    drawRect(indigo, topLeft = Offset(w * 0.44f, h * 0.42f), size = Size(colW, colH))
    drawRect(indigo, topLeft = Offset(w * 0.68f, h * 0.42f), size = Size(colW, colH))
    // Base steps
    drawRect(indigo, topLeft = Offset(w * 0.10f, h * 0.79f), size = Size(w * 0.80f, h * 0.08f))
    drawRect(Color(0xFF312E81), topLeft = Offset(w * 0.06f, h * 0.88f), size = Size(w * 0.88f, h * 0.07f))
}

private fun DrawScope.drawPcsBuilding(w: Float, h: Float) {
    // Capitol dome and building in rich emerald green
    val emerald = Color(0xFF059669)
    // Dome
    drawArc(
        color = emerald,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(w * 0.32f, h * 0.14f),
        size = Size(w * 0.36f, h * 0.36f)
    )
    // Spire
    drawLine(emerald, Offset(w * 0.5f, h * 0.08f), Offset(w * 0.5f, h * 0.16f), strokeWidth = w * 0.05f)
    // Main building
    drawRoundRect(
        color = Color(0xFF10B981),
        topLeft = Offset(w * 0.18f, h * 0.38f),
        size = Size(w * 0.64f, h * 0.48f),
        cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
    )
    // Windows
    drawRect(Color.White, topLeft = Offset(w * 0.26f, h * 0.46f), size = Size(w * 0.12f, h * 0.14f))
    drawRect(Color.White, topLeft = Offset(w * 0.44f, h * 0.46f), size = Size(w * 0.12f, h * 0.14f))
    drawRect(Color.White, topLeft = Offset(w * 0.62f, h * 0.46f), size = Size(w * 0.12f, h * 0.14f))
    // Door
    drawRoundRect(
        color = Color(0xFF047857),
        topLeft = Offset(w * 0.42f, h * 0.68f),
        size = Size(w * 0.16f, h * 0.18f),
        cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
    )
}

private fun DrawScope.drawPsssbCertificate(w: Float, h: Float) {
    // Gold scroll/certificate with ribbon
    val cert = Path().apply {
        moveTo(w * 0.20f, h * 0.16f)
        lineTo(w * 0.80f, h * 0.16f)
        lineTo(w * 0.80f, h * 0.76f)
        lineTo(w * 0.20f, h * 0.76f)
        close()
    }
    drawPath(cert, color = Color(0xFFFFFBEB))
    drawPath(cert, color = Color(0xFFD97706), style = Stroke(width = w * 0.06f))
    // Lines
    drawLine(Color(0xFFB45309), Offset(w * 0.32f, h * 0.32f), Offset(w * 0.68f, h * 0.32f), strokeWidth = w * 0.04f)
    drawLine(Color(0xFFB45309), Offset(w * 0.32f, h * 0.44f), Offset(w * 0.68f, h * 0.44f), strokeWidth = w * 0.04f)
    drawLine(Color(0xFFB45309), Offset(w * 0.32f, h * 0.56f), Offset(w * 0.56f, h * 0.56f), strokeWidth = w * 0.04f)
    // Red seal ribbon
    drawCircle(Color(0xFFDC2626), radius = w * 0.14f, center = Offset(w * 0.72f, h * 0.72f))
    drawCircle(Color(0xFFFEF08A), radius = w * 0.06f, center = Offset(w * 0.72f, h * 0.72f))
}

private fun DrawScope.drawCetClipboard(w: Float, h: Float) {
    // Cyan/Teal clipboard with checklist
    drawRoundRect(
        color = Color(0xFF0F4739),
        topLeft = Offset(w * 0.18f, h * 0.16f),
        size = Size(w * 0.64f, h * 0.72f),
        cornerRadius = CornerRadius(w * 0.10f, w * 0.10f)
    )
    // Clip at top
    drawRoundRect(
        color = Color(0xFF10392D),
        topLeft = Offset(w * 0.34f, h * 0.09f),
        size = Size(w * 0.32f, h * 0.14f),
        cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
    )
    // Paper
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(w * 0.25f, h * 0.26f),
        size = Size(w * 0.50f, h * 0.54f),
        cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
    )
    // Checkmarks
    val check1 = Path().apply {
        moveTo(w * 0.32f, h * 0.40f)
        lineTo(w * 0.37f, h * 0.45f)
        lineTo(w * 0.46f, h * 0.35f)
    }
    drawPath(check1, color = Color(0xFF16A34A), style = Stroke(width = w * 0.05f, cap = StrokeCap.Round))
    drawLine(Color(0xFF94A3B8), Offset(w * 0.52f, h * 0.41f), Offset(w * 0.68f, h * 0.41f), strokeWidth = w * 0.04f)

    val check2 = Path().apply {
        moveTo(w * 0.32f, h * 0.58f)
        lineTo(w * 0.37f, h * 0.63f)
        lineTo(w * 0.46f, h * 0.53f)
    }
    drawPath(check2, color = Color(0xFF16A34A), style = Stroke(width = w * 0.05f, cap = StrokeCap.Round))
    drawLine(Color(0xFF94A3B8), Offset(w * 0.52f, h * 0.59f), Offset(w * 0.68f, h * 0.59f), strokeWidth = w * 0.04f)
}

private fun DrawScope.drawPoliceBadge(w: Float, h: Float) {
    // 8-point gold police star badge
    val starColor = Color(0xFFF59E0B)
    drawCircle(Color(0xFF1E3A8A), radius = w * 0.40f, center = Offset(w * 0.5f, h * 0.5f))
    drawCircle(starColor, radius = w * 0.32f, center = Offset(w * 0.5f, h * 0.5f))
    drawCircle(Color(0xFF1E3A8A), radius = w * 0.24f, center = Offset(w * 0.5f, h * 0.5f))
    // Center star
    val p = Path().apply {
        moveTo(w * 0.5f, h * 0.34f)
        lineTo(w * 0.54f, h * 0.45f)
        lineTo(w * 0.65f, h * 0.46f)
        lineTo(w * 0.56f, h * 0.54f)
        lineTo(w * 0.60f, h * 0.65f)
        lineTo(w * 0.5f, h * 0.58f)
        lineTo(w * 0.40f, h * 0.65f)
        lineTo(w * 0.44f, h * 0.54f)
        lineTo(w * 0.35f, h * 0.46f)
        lineTo(w * 0.46f, h * 0.45f)
        close()
    }
    drawPath(p, color = Color.White)
}

private fun DrawScope.drawJailWarder(w: Float, h: Float) {
    // Iron shield with vertical bars
    drawRoundRect(
        color = Color(0xFF475569),
        topLeft = Offset(w * 0.16f, h * 0.16f),
        size = Size(w * 0.68f, h * 0.68f),
        cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
    )
    drawRoundRect(
        color = Color(0xFF0F172A),
        topLeft = Offset(w * 0.22f, h * 0.22f),
        size = Size(w * 0.56f, h * 0.56f),
        cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
    )
    // 3 Vertical iron bars
    drawLine(Color(0xFFE2E8F0), Offset(w * 0.36f, h * 0.24f), Offset(w * 0.36f, h * 0.76f), strokeWidth = w * 0.06f)
    drawLine(Color(0xFFE2E8F0), Offset(w * 0.50f, h * 0.24f), Offset(w * 0.50f, h * 0.76f), strokeWidth = w * 0.06f)
    drawLine(Color(0xFFE2E8F0), Offset(w * 0.64f, h * 0.24f), Offset(w * 0.64f, h * 0.76f), strokeWidth = w * 0.06f)
}

private fun DrawScope.drawTeacherBook(w: Float, h: Float) {
    // Open graduation book with tassel
    val orange = Color(0xFFEA580C)
    val bookLeft = Path().apply {
        moveTo(w * 0.50f, h * 0.78f)
        cubicTo(w * 0.38f, h * 0.70f, w * 0.24f, h * 0.72f, w * 0.12f, h * 0.78f)
        lineTo(w * 0.12f, h * 0.36f)
        cubicTo(w * 0.24f, h * 0.30f, w * 0.38f, h * 0.32f, w * 0.50f, h * 0.40f)
        close()
    }
    drawPath(bookLeft, color = orange)

    val bookRight = Path().apply {
        moveTo(w * 0.50f, h * 0.78f)
        cubicTo(w * 0.62f, h * 0.70f, w * 0.76f, h * 0.72f, w * 0.88f, h * 0.78f)
        lineTo(w * 0.88f, h * 0.36f)
        cubicTo(w * 0.76f, h * 0.30f, w * 0.62f, h * 0.32f, w * 0.50f, h * 0.40f)
        close()
    }
    drawPath(bookRight, color = Color(0xFFF97316))
    // Graduation cap at top
    val cap = Path().apply {
        moveTo(w * 0.50f, h * 0.12f)
        lineTo(w * 0.82f, h * 0.22f)
        lineTo(w * 0.50f, h * 0.32f)
        lineTo(w * 0.18f, h * 0.22f)
        close()
    }
    drawPath(cap, color = Color(0xFF1E293B))
}

private fun DrawScope.drawNeetJeeAtomRocket(w: Float, h: Float) {
    // Science Rocket launching upward with flames
    val rocketBody = Path().apply {
        moveTo(w * 0.50f, h * 0.10f)
        cubicTo(w * 0.68f, h * 0.28f, w * 0.68f, h * 0.56f, w * 0.64f, h * 0.68f)
        lineTo(w * 0.36f, h * 0.68f)
        cubicTo(w * 0.32f, h * 0.56f, w * 0.32f, h * 0.28f, w * 0.50f, h * 0.10f)
        close()
    }
    drawPath(rocketBody, brush = Brush.verticalGradient(listOf(Color(0xFF7C3AED), Color(0xFF6D28D9))))
    // Porthole window
    drawCircle(Color(0xFFBAE6FD), radius = w * 0.10f, center = Offset(w * 0.5f, h * 0.38f))
    // Fins
    val leftFin = Path().apply {
        moveTo(w * 0.36f, h * 0.54f)
        lineTo(w * 0.18f, h * 0.72f)
        lineTo(w * 0.36f, h * 0.68f)
        close()
    }
    drawPath(leftFin, color = Color(0xFFEC4899))
    val rightFin = Path().apply {
        moveTo(w * 0.64f, h * 0.54f)
        lineTo(w * 0.82f, h * 0.72f)
        lineTo(w * 0.64f, h * 0.68f)
        close()
    }
    drawPath(rightFin, color = Color(0xFFEC4899))
    // Thruster flame
    val flame = Path().apply {
        moveTo(w * 0.40f, h * 0.68f)
        lineTo(w * 0.50f, h * 0.92f)
        lineTo(w * 0.60f, h * 0.68f)
        close()
    }
    drawPath(flame, brush = Brush.verticalGradient(listOf(Color(0xFFFBBF24), Color(0xFFEF4444))))
}

private fun DrawScope.drawViewAllGrid(w: Float, h: Float) {
    // 2x2 grid tiles in sleek indigo/cyan
    val boxSize = w * 0.32f
    val radius = CornerRadius(w * 0.08f, w * 0.08f)
    drawRoundRect(Color(0xFF6366F1), topLeft = Offset(w * 0.14f, h * 0.14f), size = Size(boxSize, boxSize), cornerRadius = radius)
    drawRoundRect(Color(0xFF1E5144), topLeft = Offset(w * 0.54f, h * 0.14f), size = Size(boxSize, boxSize), cornerRadius = radius)
    drawRoundRect(Color(0xFF10B981), topLeft = Offset(w * 0.14f, h * 0.54f), size = Size(boxSize, boxSize), cornerRadius = radius)
    drawRoundRect(Color(0xFFF59E0B), topLeft = Offset(w * 0.54f, h * 0.54f), size = Size(boxSize, boxSize), cornerRadius = radius)
}

// Subject Specific Vector Icons
private fun DrawScope.drawGeographyGlobe(w: Float, h: Float) {
    // Blue globe with green continents
    drawCircle(Color(0xFF1E5144), radius = w * 0.40f, center = Offset(w * 0.5f, h * 0.5f))
    // Continent patches
    drawCircle(Color(0xFF22C55E), radius = w * 0.18f, center = Offset(w * 0.42f, h * 0.42f))
    drawCircle(Color(0xFF22C55E), radius = w * 0.14f, center = Offset(w * 0.64f, h * 0.60f))
    // Latitude line
    drawArc(Color.White, 0f, 180f, false, topLeft = Offset(w * 0.10f, h * 0.36f), size = Size(w * 0.80f, h * 0.28f), style = Stroke(w * 0.04f))
}

private fun DrawScope.drawHistoryHelmet(w: Float, h: Float) {
    // Centurion / Ancient Helmet in bronze gold
    val gold = Color(0xFFD97706)
    drawRoundRect(gold, topLeft = Offset(w * 0.20f, h * 0.28f), size = Size(w * 0.60f, h * 0.48f), cornerRadius = CornerRadius(w * 0.14f, w * 0.14f))
    // Crest plume
    val crest = Path().apply {
        moveTo(w * 0.50f, h * 0.10f)
        cubicTo(w * 0.70f, h * 0.10f, w * 0.74f, h * 0.28f, w * 0.70f, h * 0.28f)
        lineTo(w * 0.30f, h * 0.28f)
        cubicTo(w * 0.26f, h * 0.28f, w * 0.30f, h * 0.10f, w * 0.50f, h * 0.10f)
        close()
    }
    drawPath(crest, color = Color(0xFFDC2626))
    // Eye slit
    drawRect(Color(0xFF1E293B), topLeft = Offset(w * 0.28f, h * 0.46f), size = Size(w * 0.44f, h * 0.10f))
}

private fun DrawScope.drawPolityScales(w: Float, h: Float) {
    // Scales of Justice in royal purple & gold
    val purple = Color(0xFF6B21A8)
    // Central beam & stand
    drawLine(purple, Offset(w * 0.50f, h * 0.16f), Offset(w * 0.50f, h * 0.84f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
    drawLine(Color(0xFFEAB308), Offset(w * 0.18f, h * 0.26f), Offset(w * 0.82f, h * 0.26f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
    // Left scale pan
    drawArc(Color(0xFFEAB308), 0f, 180f, true, topLeft = Offset(w * 0.14f, h * 0.46f), size = Size(w * 0.28f, h * 0.20f))
    drawLine(Color(0xFF713F12), Offset(w * 0.22f, h * 0.26f), Offset(w * 0.18f, h * 0.46f), strokeWidth = w * 0.04f)
    drawLine(Color(0xFF713F12), Offset(w * 0.34f, h * 0.26f), Offset(w * 0.38f, h * 0.46f), strokeWidth = w * 0.04f)
    // Right scale pan
    drawArc(Color(0xFFEAB308), 0f, 180f, true, topLeft = Offset(w * 0.58f, h * 0.46f), size = Size(w * 0.28f, h * 0.20f))
    drawLine(Color(0xFF713F12), Offset(w * 0.66f, h * 0.26f), Offset(w * 0.62f, h * 0.46f), strokeWidth = w * 0.04f)
    drawLine(Color(0xFF713F12), Offset(w * 0.78f, h * 0.26f), Offset(w * 0.82f, h * 0.46f), strokeWidth = w * 0.04f)
    // Base
    drawRoundRect(purple, topLeft = Offset(w * 0.30f, h * 0.80f), size = Size(w * 0.40f, h * 0.10f), cornerRadius = CornerRadius(w * 0.05f, w * 0.05f))
}

private fun DrawScope.drawEconomyRupee(w: Float, h: Float) {
    // Rupee symbol ₹ with green growth arrow
    drawCircle(Color(0xFF16A34A), radius = w * 0.42f, center = Offset(w * 0.5f, h * 0.5f))
    // Rupee glyph in white
    drawLine(Color.White, Offset(w * 0.32f, h * 0.30f), Offset(w * 0.68f, h * 0.30f), strokeWidth = w * 0.07f, cap = StrokeCap.Round)
    drawLine(Color.White, Offset(w * 0.32f, h * 0.44f), Offset(w * 0.62f, h * 0.44f), strokeWidth = w * 0.07f, cap = StrokeCap.Round)
    drawArc(Color.White, -90f, 180f, false, topLeft = Offset(w * 0.32f, h * 0.30f), size = Size(w * 0.30f, h * 0.26f), style = Stroke(w * 0.07f, cap = StrokeCap.Round))
    drawLine(Color.White, Offset(w * 0.40f, h * 0.56f), Offset(w * 0.64f, h * 0.74f), strokeWidth = w * 0.07f, cap = StrokeCap.Round)
}

private fun DrawScope.drawMathPi(w: Float, h: Float) {
    // Bold Pi glyph in bright orange/amber
    drawCircle(Color(0xFFF97316), radius = w * 0.42f, center = Offset(w * 0.5f, h * 0.5f))
    // Pi top bar
    drawLine(Color.White, Offset(w * 0.26f, h * 0.34f), Offset(w * 0.74f, h * 0.34f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
    // Left leg
    drawLine(Color.White, Offset(w * 0.40f, h * 0.34f), Offset(w * 0.36f, h * 0.70f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
    // Right leg with hook
    val rightLeg = Path().apply {
        moveTo(w * 0.60f, h * 0.34f)
        lineTo(w * 0.60f, h * 0.66f)
        cubicTo(w * 0.60f, h * 0.72f, w * 0.68f, h * 0.72f, w * 0.72f, h * 0.68f)
    }
    drawPath(rightLeg, color = Color.White, style = Stroke(width = w * 0.08f, cap = StrokeCap.Round))
}

private fun DrawScope.drawReasoningBrain(w: Float, h: Float) {
    // Brain with lightbulb sparkles in magenta
    val pink = Color(0xFFDB2777)
    drawCircle(pink, radius = w * 0.40f, center = Offset(w * 0.5f, h * 0.5f))
    // Lightbulb silhouette
    val bulb = Path().apply {
        moveTo(w * 0.40f, h * 0.62f)
        cubicTo(w * 0.28f, h * 0.50f, w * 0.34f, h * 0.32f, w * 0.50f, h * 0.32f)
        cubicTo(w * 0.66f, h * 0.32f, w * 0.72f, h * 0.50f, w * 0.60f, h * 0.62f)
        close()
    }
    drawPath(bulb, color = Color(0xFFFEF08A))
    drawRect(Color(0xFFFEF08A), topLeft = Offset(w * 0.44f, h * 0.64f), size = Size(w * 0.12f, h * 0.08f))
}

private fun DrawScope.drawBiologyDna(w: Float, h: Float) {
    // DNA Helix in energetic Cyan & Mint
    drawCircle(Color(0xFF06B6D4), radius = w * 0.42f, center = Offset(w * 0.5f, h * 0.5f))
    // Rungs
    drawLine(Color.White, Offset(w * 0.32f, h * 0.32f), Offset(w * 0.68f, h * 0.32f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
    drawLine(Color.White, Offset(w * 0.38f, h * 0.50f), Offset(w * 0.62f, h * 0.50f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
    drawLine(Color.White, Offset(w * 0.32f, h * 0.68f), Offset(w * 0.68f, h * 0.68f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
    // Curving strand 1
    val s1 = Path().apply {
        moveTo(w * 0.32f, h * 0.24f)
        cubicTo(w * 0.70f, h * 0.42f, w * 0.30f, h * 0.58f, w * 0.68f, h * 0.76f)
    }
    drawPath(s1, color = Color(0xFFFEF08A), style = Stroke(width = w * 0.07f, cap = StrokeCap.Round))
}

private fun DrawScope.drawChemistryFlask(w: Float, h: Float) {
    // Erlenmeyer Flask in purple with bubbling blue liquid
    val purple = Color(0xFF8B5CF6)
    val flask = Path().apply {
        moveTo(w * 0.42f, h * 0.16f)
        lineTo(w * 0.58f, h * 0.16f)
        lineTo(w * 0.58f, h * 0.38f)
        lineTo(w * 0.82f, h * 0.78f)
        cubicTo(w * 0.86f, h * 0.84f, w * 0.80f, h * 0.88f, w * 0.74f, h * 0.88f)
        lineTo(w * 0.26f, h * 0.88f)
        cubicTo(w * 0.20f, h * 0.88f, w * 0.14f, h * 0.84f, w * 0.18f, h * 0.78f)
        lineTo(w * 0.42f, h * 0.38f)
        close()
    }
    drawPath(flask, color = Color(0xFFF3E8FF))
    drawPath(flask, color = purple, style = Stroke(width = w * 0.06f))
    // Liquid
    val liquid = Path().apply {
        moveTo(w * 0.32f, h * 0.62f)
        lineTo(w * 0.68f, h * 0.62f)
        lineTo(w * 0.76f, h * 0.82f)
        lineTo(w * 0.24f, h * 0.82f)
        close()
    }
    drawPath(liquid, color = Color(0xFF1E5144))
    // Bubbles
    drawCircle(Color.White, radius = w * 0.05f, center = Offset(w * 0.42f, h * 0.72f))
    drawCircle(Color.White, radius = w * 0.03f, center = Offset(w * 0.58f, h * 0.68f))
}

private fun DrawScope.drawPhysicsAtom(w: Float, h: Float) {
    // Atom Nucleus with orbiting electron rings
    drawCircle(Color(0xFF3B82F6), radius = w * 0.42f, center = Offset(w * 0.5f, h * 0.5f))
    // Nucleus
    drawCircle(Color(0xFFEF4444), radius = w * 0.10f, center = Offset(w * 0.5f, h * 0.5f))
    // Orbits
    drawArc(Color.White, 0f, 360f, false, topLeft = Offset(w * 0.18f, h * 0.34f), size = Size(w * 0.64f, h * 0.32f), style = Stroke(w * 0.05f))
    drawArc(Color.White, 0f, 360f, false, topLeft = Offset(w * 0.34f, h * 0.18f), size = Size(w * 0.32f, h * 0.64f), style = Stroke(w * 0.05f))
}

private fun DrawScope.drawEnvironmentLeaf(w: Float, h: Float) {
    // Lush green natural leaf
    val leaf = Path().apply {
        moveTo(w * 0.20f, h * 0.80f)
        cubicTo(w * 0.16f, h * 0.42f, w * 0.42f, h * 0.18f, w * 0.80f, h * 0.20f)
        cubicTo(w * 0.82f, h * 0.58f, w * 0.58f, h * 0.82f, w * 0.20f, h * 0.80f)
        close()
    }
    drawPath(leaf, brush = Brush.linearGradient(listOf(Color(0xFF10B981), Color(0xFF047857))))
    // Midrib
    drawLine(Color.White, Offset(w * 0.20f, h * 0.80f), Offset(w * 0.74f, h * 0.26f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
}

private fun DrawScope.drawStaticGkLandmark(w: Float, h: Float) {
    // Monument arch (India Gate / Arch of Triumph) in warm sandstone
    val sandstone = Color(0xFFB45309)
    drawRoundRect(Color(0xFFFDE68A), topLeft = Offset(w * 0.16f, h * 0.18f), size = Size(w * 0.68f, h * 0.68f), cornerRadius = CornerRadius(w * 0.08f, w * 0.08f))
    drawRoundRect(sandstone, topLeft = Offset(w * 0.12f, h * 0.14f), size = Size(w * 0.76f, h * 0.12f), cornerRadius = CornerRadius(w * 0.04f, w * 0.04f))
    // Arch cutout
    val arch = Path().apply {
        moveTo(w * 0.36f, h * 0.86f)
        lineTo(w * 0.36f, h * 0.50f)
        cubicTo(w * 0.36f, h * 0.38f, w * 0.64f, h * 0.38f, w * 0.64f, h * 0.50f)
        lineTo(w * 0.64f, h * 0.86f)
        close()
    }
    drawPath(arch, color = Color(0xFFF7FAF7))
}

private fun DrawScope.drawSchoolCap(w: Float, h: Float) {
    // Elegant emerald and gold 10th Matriculation Academic Cap & Star
    val greenDark = Color(0xFF0F4739)
    val capDiamond = Path().apply {
        moveTo(w * 0.50f, h * 0.20f)
        lineTo(w * 0.88f, h * 0.38f)
        lineTo(w * 0.50f, h * 0.56f)
        lineTo(w * 0.12f, h * 0.38f)
        close()
    }
    drawPath(capDiamond, brush = Brush.verticalGradient(listOf(Color(0xFF15803D), greenDark)))

    // Cap base
    val capBase = Path().apply {
        moveTo(w * 0.28f, h * 0.48f)
        lineTo(w * 0.28f, h * 0.68f)
        cubicTo(w * 0.28f, h * 0.82f, w * 0.72f, h * 0.82f, w * 0.72f, h * 0.68f)
        lineTo(w * 0.72f, h * 0.48f)
        close()
    }
    drawPath(capBase, color = greenDark)

    // Golden Tassel
    drawLine(Color(0xFFF59E0B), Offset(w * 0.50f, h * 0.38f), Offset(w * 0.82f, h * 0.55f), strokeWidth = w * 0.05f, cap = StrokeCap.Round)
    drawCircle(Color(0xFFD97706), radius = w * 0.05f, center = Offset(w * 0.82f, h * 0.58f))

    // Badge "10" indicator
    drawRoundRect(
        color = Color(0xFFFEF3C7),
        topLeft = Offset(w * 0.36f, h * 0.60f),
        size = Size(w * 0.28f, h * 0.22f),
        cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
    )
    drawCircle(Color(0xFFD97706), radius = w * 0.04f, center = Offset(w * 0.50f, h * 0.71f))
}

private fun DrawScope.drawHigherSecondaryGraduation(w: Float, h: Float) {
    // Royal Indigo and Gold +2 / Intermediate Honors Diploma Scroll & Laurel
    val indigoDark = Color(0xFF1E3A8A)
    // Certificate Scroll background
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFFEEF2FF), Color(0xFFE0E7FF))),
        topLeft = Offset(w * 0.18f, h * 0.16f),
        size = Size(w * 0.64f, h * 0.68f),
        cornerRadius = CornerRadius(w * 0.10f, w * 0.10f)
    )
    drawRoundRect(
        color = indigoDark,
        topLeft = Offset(w * 0.18f, h * 0.16f),
        size = Size(w * 0.64f, h * 0.68f),
        cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
        style = Stroke(w * 0.04f)
    )
    // Document text lines
    drawLine(indigoDark, Offset(w * 0.28f, h * 0.32f), Offset(w * 0.72f, h * 0.32f), strokeWidth = w * 0.04f, cap = StrokeCap.Round)
    drawLine(indigoDark, Offset(w * 0.28f, h * 0.44f), Offset(w * 0.64f, h * 0.44f), strokeWidth = w * 0.04f, cap = StrokeCap.Round)
    drawLine(indigoDark, Offset(w * 0.28f, h * 0.56f), Offset(w * 0.54f, h * 0.56f), strokeWidth = w * 0.04f, cap = StrokeCap.Round)

    // Red / Gold Ribbon seal at bottom-right
    drawCircle(Color(0xFFDC2626), radius = w * 0.14f, center = Offset(w * 0.66f, h * 0.68f))
    drawCircle(Color(0xFFFBBF24), radius = w * 0.07f, center = Offset(w * 0.66f, h * 0.68f))
}

private fun DrawScope.drawExamFolderBadge(w: Float, h: Float) {
    // Rich 3D Golden-Emerald Exam Folder with Document & Star Emblem
    val folderBack = Path().apply {
        moveTo(w * 0.12f, h * 0.22f)
        lineTo(w * 0.42f, h * 0.22f)
        lineTo(w * 0.50f, h * 0.30f)
        lineTo(w * 0.88f, h * 0.30f)
        lineTo(w * 0.88f, h * 0.82f)
        lineTo(w * 0.12f, h * 0.82f)
        close()
    }
    drawPath(folderBack, color = Color(0xFFD97706))

    // White exam paper peeking out
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(w * 0.22f, h * 0.25f),
        size = Size(w * 0.56f, h * 0.32f),
        cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
    )
    drawLine(Color(0xFF0F4739), Offset(w * 0.30f, h * 0.33f), Offset(w * 0.68f, h * 0.33f), strokeWidth = w * 0.04f, cap = StrokeCap.Round)

    // Front folder flap
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFFFBBF24), Color(0xFFF59E0B))),
        topLeft = Offset(w * 0.10f, h * 0.38f),
        size = Size(w * 0.80f, h * 0.46f),
        cornerRadius = CornerRadius(w * 0.10f, w * 0.10f)
    )

    // Emerald badge with star in center of folder
    drawCircle(Color(0xFF0F4739), radius = w * 0.15f, center = Offset(w * 0.50f, h * 0.61f))
    drawCircle(Color(0xFFFDE68A), radius = w * 0.07f, center = Offset(w * 0.50f, h * 0.61f))
}

private fun DrawScope.drawComputerLaptop(w: Float, h: Float) {
    // Sleek Laptop & Code Screen
    drawRoundRect(
        color = Color(0xFF1E293B),
        topLeft = Offset(w * 0.16f, h * 0.20f),
        size = Size(w * 0.68f, h * 0.48f),
        cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
    )
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFF0EA5E9), Color(0xFF0284C7))),
        topLeft = Offset(w * 0.21f, h * 0.25f),
        size = Size(w * 0.58f, h * 0.38f),
        cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
    )
    // Code brackets
    drawLine(Color.White, Offset(w * 0.38f, h * 0.36f), Offset(w * 0.31f, h * 0.44f), strokeWidth = w * 0.05f, cap = StrokeCap.Round)
    drawLine(Color.White, Offset(w * 0.31f, h * 0.44f), Offset(w * 0.38f, h * 0.52f), strokeWidth = w * 0.05f, cap = StrokeCap.Round)
    drawLine(Color.White, Offset(w * 0.62f, h * 0.36f), Offset(w * 0.69f, h * 0.44f), strokeWidth = w * 0.05f, cap = StrokeCap.Round)
    drawLine(Color.White, Offset(w * 0.69f, h * 0.44f), Offset(w * 0.62f, h * 0.52f), strokeWidth = w * 0.05f, cap = StrokeCap.Round)
    // Laptop base
    drawRoundRect(
        color = Color(0xFF475569),
        topLeft = Offset(w * 0.08f, h * 0.70f),
        size = Size(w * 0.84f, h * 0.10f),
        cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
    )
}

private fun DrawScope.drawMedicalBadge(w: Float, h: Float) {
    // Medical & Nursing Shield with Red Cross
    drawCircle(Color(0xFFEC4899), radius = w * 0.42f, center = Offset(w * 0.50f, h * 0.50f))
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(w * 0.42f, h * 0.24f),
        size = Size(w * 0.16f, h * 0.52f),
        cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
    )
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(w * 0.24f, h * 0.42f),
        size = Size(w * 0.52f, h * 0.16f),
        cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
    )
}

private fun DrawScope.drawTrophyMedal(w: Float, h: Float) {
    // Golden Champion Trophy / Medal
    val gold = Color(0xFFF59E0B)
    val darkGold = Color(0xFFB45309)
    // Cup body
    val cup = Path().apply {
        moveTo(w * 0.26f, h * 0.18f)
        lineTo(w * 0.74f, h * 0.18f)
        cubicTo(w * 0.74f, h * 0.52f, w * 0.58f, h * 0.60f, w * 0.50f, h * 0.60f)
        cubicTo(w * 0.42f, h * 0.60f, w * 0.26f, h * 0.52f, w * 0.26f, h * 0.18f)
        close()
    }
    drawPath(cup, brush = Brush.verticalGradient(listOf(Color(0xFFFBBF24), gold)))
    // Stem & Base
    drawRect(darkGold, topLeft = Offset(w * 0.44f, h * 0.58f), size = Size(w * 0.12f, h * 0.18f))
    drawRoundRect(
        color = Color(0xFF0F4739),
        topLeft = Offset(w * 0.28f, h * 0.74f),
        size = Size(w * 0.44f, h * 0.12f),
        cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
    )
    // Center star
    drawCircle(Color.White, radius = w * 0.08f, center = Offset(w * 0.50f, h * 0.36f))
}

