package com.example.ui.components

import java.util.Locale

/**
 * Resolves curated local SVG brand logos under `assets/vault_media/logos/` for competitive exams
 * and subject folders. Generic organizational folders (`Short Practice Sets`, `PYQ`, `Full Mock Tests`,
 * years, `Topic Wise Tests`, `Notes`, `Mixed Practice`, chapter folders) return `null` so they keep
 * their distinct folder vector icons instead of repeating the parent badge.
 */
object BrandLogoResolver {

    private const val LOGO_ASSET_PREFIX = "file:///android_asset/vault_media/logos/"

    private val NON_LOGO_ID_SUFFIXES = listOf(
        "_short_practice_sets",
        "_pyq",
        "_mock_tests",
        "_full_mock_tests",
        "_topic_wise_tests",
        "_study_notes",
        "_mixed_practice",
        "_practice_tests"
    )

    private val GENERIC_FOLDER_TITLES = setOf(
        "short practice",
        "short practice set",
        "short practice sets",
        "pyq",
        "previous year",
        "previous year questions",
        "mock test",
        "mock tests",
        "full mock",
        "full mock test",
        "full mock tests",
        "topic wise",
        "topic wise test",
        "topic wise tests",
        "notes",
        "study notes",
        "chapter wise notes",
        "chapter wise tests",
        "english medium notes",
        "hindi medium notes",
        "mixed practice",
        "practice test",
        "practice tests",
        "world gs"
    )

    private val YEAR_REGEX = Regex("^(19|20)\\d{2}$")
    private val CHAPTER_PREFIX_REGEX = Regex("^\\d{1,2}[.)\\s_-]+.*")
    private val LEAF_YEAR_ID_REGEX = Regex(".*_(19|20)\\d{2}$")

    private val ID_TO_LOGO: Map<String, String> = mapOf(
        // L2 Competitive Exam Categories
        "comp_ssc" to "exams/ssc_cgl.svg",
        "comp_psssb" to "exams/psssb_clerk.svg",
        "comp_police" to "exams/punjab_police_constable.svg",
        "comp_army_and_defence" to "exams/agniveer.svg",
        "comp_patwari" to "exams/patwari.svg",
        "comp_railway" to "exams/rrb_ntpc.svg",
        "comp_banking" to "exams/sbi_po.svg",
        "comp_teacher" to "exams/tet_ctet.svg",
        "comp_upsc_and_state_pcs" to "exams/upsc.svg",
        "comp_cet" to "exams/cet.svg",

        // L3 Competitive Sub-Exams
        "comp_ssc_ssc_cgl" to "exams/ssc_cgl.svg",
        "comp_ssc_ssc_chsl" to "exams/ssc_chsl.svg",
        "comp_ssc_ssc_gd" to "exams/ssc_gd.svg",
        "comp_ssc_ssc_cpo" to "exams/ssc_cpo.svg",
        "comp_ssc_ssc_mts" to "exams/ssc_mts.svg",
        "comp_psssb_psssb_patwari" to "exams/patwari.svg",
        "comp_psssb_psssb_clerk" to "exams/psssb_clerk.svg",
        "comp_psssb_excise_and_taxation_inspector" to "exams/psssb_excise_inspector.svg",
        "comp_psssb_psssb_group_d" to "exams/psssb_group_d.svg",
        "comp_police_punjab_police_constable" to "exams/punjab_police_constable.svg",
        "comp_police_punjab_police_si" to "exams/punjab_police_asi.svg",
        "comp_police_punjab_police_asi" to "exams/punjab_police_asi.svg",
        "comp_police_chandigarh_police" to "exams/chandigarh_police.svg",
        "comp_police_delhi_police" to "exams/delhi_police.svg",
        "comp_police_rpf_constable_and_si" to "exams/rpf_constable.svg",
        "comp_army_and_defence_agniveer_gd" to "exams/agniveer.svg",
        "comp_army_and_defence_agniveer_clerk_and_tech" to "exams/agniveer.svg",
        "comp_army_and_defence_nda" to "exams/nda.svg",
        "comp_army_and_defence_cds" to "exams/cds.svg",
        "comp_patwari_punjab_patwari" to "exams/patwari.svg",
        "comp_patwari_up_lekhpal" to "exams/patwari.svg",
        "comp_patwari_state_patwari" to "exams/patwari.svg",
        "comp_railway_rrb_ntpc" to "exams/rrb_ntpc.svg",
        "comp_railway_rrb_group_d" to "exams/railway_group_d.svg",
        "comp_railway_rrb_alp" to "exams/loco_pilot.svg",
        "comp_banking_ibps_po" to "exams/ibps_po.svg",
        "comp_banking_ibps_clerk" to "exams/ibps_clerk.svg",
        "comp_banking_sbi_po" to "exams/sbi_po.svg",
        "comp_banking_sbi_clerk" to "exams/sbi_clerk.svg",
        "comp_banking_ibps_rrb" to "exams/ibps_rrb.svg",
        "comp_banking_rbi_assistant" to "exams/rbi_assistant.svg",
        "comp_teacher_pstet" to "exams/pstet.svg",
        "comp_teacher_ctet" to "exams/tet_ctet.svg",
        "comp_upsc_and_state_pcs_upsc_cse_prelims" to "exams/upsc.svg",
        "comp_upsc_and_state_pcs_punjab_pcs" to "exams/ppsc.svg",
        "comp_cet_punjab_cet" to "exams/cet.svg",
        "comp_cet_haryana_cet" to "exams/cet.svg",

        // Standalone Subjects
        "subj_polity" to "subjects/polity.svg",
        "subj_history" to "subjects/history.svg",
        "subj_geography" to "subjects/geography.svg",
        "subj_economics" to "subjects/economics.svg",
        "subj_static_gk" to "subjects/static_gk.svg",
        "subj_punjab_gk" to "subjects/punjab_gk.svg",
        "subj_physics" to "subjects/physics.svg",
        "subj_chemistry" to "subjects/chemistry.svg",
        "subj_biology" to "subjects/biology.svg",
        "subj_maths" to "subjects/mathematics.svg",
        "subj_reasoning" to "subjects/reasoning.svg",
        "subj_english" to "subjects/english_grammar.svg",
        "subj_punjabi" to "subjects/punjabi_grammar.svg",
        "subj_hindi" to "subjects/hindi_grammar.svg",
        "subj_computer" to "subjects/computer.svg"
    )

    private val TITLE_TO_LOGO: Map<String, String> = mapOf(
        // L2 Exam Categories & Core Exam Brands
        "ssc" to "exams/ssc_cgl.svg",
        "psssb" to "exams/psssb_clerk.svg",
        "police" to "exams/punjab_police_constable.svg",
        "army and defence" to "exams/agniveer.svg",
        "army defence" to "exams/agniveer.svg",
        "patwari" to "exams/patwari.svg",
        "railway" to "exams/rrb_ntpc.svg",
        "banking" to "exams/sbi_po.svg",
        "teacher" to "exams/tet_ctet.svg",
        "upsc and state pcs" to "exams/upsc.svg",
        "upsc state pcs" to "exams/upsc.svg",
        "cet" to "exams/cet.svg",

        // Specific Competitive Exams (including future/extra SVGs)
        "ssc cgl" to "exams/ssc_cgl.svg",
        "ssc chsl" to "exams/ssc_chsl.svg",
        "ssc gd" to "exams/ssc_gd.svg",
        "ssc cpo" to "exams/ssc_cpo.svg",
        "ssc mts" to "exams/ssc_mts.svg",
        "psssb patwari" to "exams/patwari.svg",
        "psssb clerk" to "exams/psssb_clerk.svg",
        "excise and taxation inspector" to "exams/psssb_excise_inspector.svg",
        "excise taxation inspector" to "exams/psssb_excise_inspector.svg",
        "excise inspector" to "exams/psssb_excise_inspector.svg",
        "psssb excise inspector" to "exams/psssb_excise_inspector.svg",
        "psssb group d" to "exams/psssb_group_d.svg",
        "punjab police constable" to "exams/punjab_police_constable.svg",
        "punjab police" to "exams/punjab_police_constable.svg",
        "punjab police si" to "exams/punjab_police_asi.svg",
        "punjab police asi" to "exams/punjab_police_asi.svg",
        "chandigarh police" to "exams/chandigarh_police.svg",
        "delhi police" to "exams/delhi_police.svg",
        "haryana police" to "exams/haryana_police.svg",
        "rajasthan police" to "exams/rajasthan_police.svg",
        "up police" to "exams/up_police.svg",
        "rpf constable and si" to "exams/rpf_constable.svg",
        "rpf constable si" to "exams/rpf_constable.svg",
        "rpf constable" to "exams/rpf_constable.svg",
        "rpf" to "exams/rpf_constable.svg",
        "agniveer" to "exams/agniveer.svg",
        "agniveer gd" to "exams/agniveer.svg",
        "agniveer clerk and tech" to "exams/agniveer.svg",
        "agniveer clerk" to "exams/agniveer.svg",
        "nda" to "exams/nda.svg",
        "cds" to "exams/cds.svg",
        "punjab patwari" to "exams/patwari.svg",
        "state patwari" to "exams/patwari.svg",
        "up lekhpal" to "exams/patwari.svg",
        "lekhpal" to "exams/patwari.svg",
        "rrb ntpc" to "exams/rrb_ntpc.svg",
        "rrb group d" to "exams/railway_group_d.svg",
        "railway group d" to "exams/railway_group_d.svg",
        "rrb alp" to "exams/loco_pilot.svg",
        "loco pilot" to "exams/loco_pilot.svg",
        "assistant loco pilot" to "exams/loco_pilot.svg",
        "ibps po" to "exams/ibps_po.svg",
        "ibps clerk" to "exams/ibps_clerk.svg",
        "sbi po" to "exams/sbi_po.svg",
        "sbi clerk" to "exams/sbi_clerk.svg",
        "ibps rrb" to "exams/ibps_rrb.svg",
        "rbi assistant" to "exams/rbi_assistant.svg",
        "pstet" to "exams/pstet.svg",
        "ctet" to "exams/tet_ctet.svg",
        "tet" to "exams/tet_ctet.svg",
        "reet" to "exams/reet.svg",
        "upsc cse prelims" to "exams/upsc.svg",
        "upsc cse" to "exams/upsc.svg",
        "upsc" to "exams/upsc.svg",
        "punjab pcs" to "exams/ppsc.svg",
        "ppsc" to "exams/ppsc.svg",
        "uppsc" to "exams/uppsc.svg",
        "uppcs" to "exams/uppsc.svg",
        "hpsc" to "exams/hpsc.svg",
        "haryana pcs" to "exams/hpsc.svg",
        "rpsc" to "exams/rpsc.svg",
        "ras" to "exams/rpsc.svg",
        "punjab cet" to "exams/cet.svg",
        "haryana cet" to "exams/cet.svg",
        "jee" to "exams/jee.svg",
        "jee main" to "exams/jee.svg",
        "jee advanced" to "exams/jee.svg",
        "iit jee" to "exams/jee.svg",
        "neet" to "exams/neet.svg",
        "neet ug" to "exams/neet.svg",

        // Subjects (standalone + school subject folders)
        "polity" to "subjects/polity.svg",
        "indian polity" to "subjects/polity.svg",
        "history" to "subjects/history.svg",
        "indian history" to "subjects/history.svg",
        "geography" to "subjects/geography.svg",
        "indian geography" to "subjects/geography.svg",
        "economics" to "subjects/economics.svg",
        "economy" to "subjects/economics.svg",
        "indian economy" to "subjects/economics.svg",
        "static gk" to "subjects/static_gk.svg",
        "punjab gk" to "subjects/punjab_gk.svg",
        "physics" to "subjects/physics.svg",
        "chemistry" to "subjects/chemistry.svg",
        "biology" to "subjects/biology.svg",
        "maths" to "subjects/mathematics.svg",
        "math" to "subjects/mathematics.svg",
        "mathematics" to "subjects/mathematics.svg",
        "aptitude" to "subjects/mathematics.svg",
        "reasoning" to "subjects/reasoning.svg",
        "science" to "subjects/chemistry.svg",
        "general science" to "subjects/chemistry.svg",
        "general knowledge" to "subjects/static_gk.svg",
        "gk" to "subjects/static_gk.svg",
        "english" to "subjects/english_grammar.svg",
        "english grammar" to "subjects/english_grammar.svg",
        "english core" to "subjects/english_grammar.svg",
        "punjabi" to "subjects/punjabi_grammar.svg",
        "punjabi grammar" to "subjects/punjabi_grammar.svg",
        "hindi" to "subjects/hindi_grammar.svg",
        "hindi grammar" to "subjects/hindi_grammar.svg",
        "computer" to "subjects/computer.svg",
        "computer awareness" to "subjects/computer.svg",
        "python" to "subjects/computer.svg"
    )

    fun resolveLogoAssetUri(title: String, nodeId: String? = null): String? {
        val cleanId = nodeId?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (cleanId.isNotEmpty()) {
            if (
                NON_LOGO_ID_SUFFIXES.any { cleanId.endsWith(it) } ||
                cleanId.contains("_ch_") ||
                LEAF_YEAR_ID_REGEX.matches(cleanId)
            ) {
                return null
            }
            ID_TO_LOGO[cleanId]?.let { return LOGO_ASSET_PREFIX + it }
        }

        val normTitle = normalizeTitle(title)
        if (
            normTitle.isEmpty() ||
            normTitle in GENERIC_FOLDER_TITLES ||
            YEAR_REGEX.matches(normTitle) ||
            CHAPTER_PREFIX_REGEX.matches(title.trim()) ||
            normTitle.startsWith("semester ") ||
            normTitle.startsWith("class ")
        ) {
            return null
        }

        return TITLE_TO_LOGO[normTitle]?.let { LOGO_ASSET_PREFIX + it }
    }

    private fun normalizeTitle(raw: String): String {
        return raw
            .trim()
            .lowercase(Locale.ROOT)
            .replace("&", " and ")
            .replace("/", " ")
            .replace("-", " ")
            .replace(Regex("\\s+"), " ")
    }
}
