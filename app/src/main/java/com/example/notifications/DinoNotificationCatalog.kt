package com.example.notifications

import com.example.R

enum class DinoVoice(
    val displayName: String,
    val subtitleTag: String,
    val avatarResId: Int
) {
    RAZZ("Razz", "Razz • Study Buddy", R.drawable.dino_char1_pose1),
    HAMMU("Hammu", "Hammu • Streak Pal", R.drawable.dino_char2_main),
    LADKI("Ladki", "Ladki • Calm Mentor", R.drawable.dino_char3_main),
    CHAMP("Champ", "Champ • Topper Coach", R.drawable.dino_char4_main)
}

enum class NotifCategory {
    MORNING,
    MIDDAY,
    EVENING_GOAL,
    NIGHT_REVISION,
    STREAK_DANGER,
    PAUSED_TEST,
    AWAY_5H,
    AWAY_1D,
    AWAY_2D,
    AWAY_3D_PLUS,
    BATTERY_15,
    BATTERY_5,
    BATTERY_1,
    CHARGER_IDLE,
    BATTERY_FULL,
    DIAMONDS_UNLOCK,
    WEEKLY_SUMMARY
}

data class DinoNotifTemplate(
    val id: String,
    val category: NotifCategory,
    val voice: DinoVoice,
    val title: String,
    val bodyTemplate: String,
    val footerHint: String,
    val ctaLabel: String,
    val destinationRoute: String
)

/**
 * Full character-voiced Hinglish notification catalog sourced from curated Dino prompts.
 * SmartNotificationEngine selects 1 context-matched, non-repeating random prompt per window.
 */
object DinoNotificationCatalog {

    private fun n(
        id: String,
        cat: NotifCategory,
        voice: DinoVoice,
        title: String,
        body: String,
        footer: String,
        cta: String,
        route: String
    ) = DinoNotifTemplate(id, cat, voice, title, body, footer, cta, route)

    val allTemplates: List<DinoNotifTemplate> = listOf(
        // MORNING
        n("morn_razz_1", NotifCategory.MORNING, DinoVoice.RAZZ, "Razz kehta hai: Utho!",
            "Utho {name}! Sawaal thande ho rahe hain 🍳", "⚡ 10-Min Morning Short Set • {exam}", "START ➔", "hero_start_test"),
        n("morn_razz_2", NotifCategory.MORNING, DinoVoice.RAZZ, "Alarm band? Razz nahi!",
            "Alarm band kar diya? Main nahi hoon band hone wala ⏰", "⚡ Good morning • 10-Min Test", "START ➔", "hero_start_test"),
        n("morn_champ_1", NotifCategory.MORNING, DinoVoice.CHAMP, "Champ • Morning Focus",
            "Din ki shuruaat ek test se. Subah ka dimaag tez hota hai.", "🎯 {exam} Morning Drill", "TEST NOW ➔", "hero_start_test"),
        n("morn_hammu_1", NotifCategory.MORNING, DinoVoice.HAMMU, "Good Morning from Hammu 🌞",
            "Good morning {name}! Raat bhar aapko yaad kiya. Pehle hello, phir test?", "🔥 Keep your {din}d streak glowing", "OPEN ➔", "hero_start_test"),
        n("morn_ladki_1", NotifCategory.MORNING, DinoVoice.LADKI, "Chai & Quiz Time ☕",
            "Good morning {name}! Chai ke saath ek chhota test karein?", "📚 Fresh mind • Quick Revision", "START ➔", "hero_start_test"),
        n("morn_ladki_2", NotifCategory.MORNING, DinoVoice.LADKI, "Aaj ka Plan Ready?",
            "Fresh dimaag, fresh notes — {exam} ka aaj ka ek set solve karein?", "📒 Subject Notes & Practice", "STUDY ➔", "all_subjects"),

        // MIDDAY
        n("mid_razz_1", NotifCategory.MIDDAY, DinoVoice.RAZZ, "Razz wait kar raha hai 👀",
            "Khana ho gaya? Ab 5 sawaal bhi nigal lo 🍛", "⚡ Quick 10-Min Short Practice", "SOLVE ➔", "hero_start_test"),
        n("mid_razz_2", NotifCategory.MIDDAY, DinoVoice.RAZZ, "Lunch Break Quiz 🎲",
            "Razz tumhara wait kar raha hai. Ek short practice set try karo!", "🎯 Topic-Wise & Short Sets", "TRY NOW ➔", "all_subjects"),
        n("mid_ladki_1", NotifCategory.MIDDAY, DinoVoice.LADKI, "Quick Revision Break 💧",
            "Paani piya {name}? Lunch ke baad 5 sawaal quick revision.", "📘 Subject-Wise Quick Sets", "REVISE ➔", "all_subjects"),
        n("mid_champ_1", NotifCategory.MIDDAY, DinoVoice.CHAMP, "Champ • Speed Check",
            "Toppers shuru ho chuke hain {name}. Tum? Abhi ek short set lagao.", "⚡ Competitive Exam Practice", "OPEN ➔", "mock_tests"),

        // EVENING GOAL / FOCUS
        n("eve_razz_1", NotifCategory.EVENING_GOAL, DinoVoice.RAZZ, "Goal sharma raha hai 🙈",
            "Goal itna paas hai ki sharma raha hai! Thoda sa aur, phir khul ke reels 📱", "⏱ {baki} min baaki aaj ke target mein", "FINISH ➔", "hero_start_test"),
        n("eve_razz_2", NotifCategory.EVENING_GOAL, DinoVoice.RAZZ, "Reels Alert 📵",
            "Reel wala exam mein nahi aayega, bhai! Scroll roko, 5 sawaal karo.", "⚡ Focus Timer & Speed Tests", "FOCUS ➔", "focus"),
        n("eve_champ_1", NotifCategory.EVENING_GOAL, DinoVoice.CHAMP, "Mock Time • Champ",
            "Mock time. Bahane baad mein. {exam} mein har test ginta hai!", "📝 Mock Tests & PYQs", "MOCK NOW ➔", "mock_tests"),
        n("eve_hammu_1", NotifCategory.EVENING_GOAL, DinoVoice.HAMMU, "Hammu wait kar raha hai 🥺",
            "Aaj ka goal akela baitha hai… aur main bhi. Bas thoda sa bacha hai!", "📣 Main cheer kar raha hoon!", "COMPLETE ➔", "hero_start_test"),
        n("eve_ladki_1", NotifCategory.EVENING_GOAL, DinoVoice.LADKI, "Shabaash {name}!",
            "Aadha raasta ho gaya. {baki} min aur study, phir aaram.", "⏱ Open Focus / Practice", "GO ➔", "all_subjects"),

        // NIGHT REVISION
        n("night_razz_1", NotifCategory.NIGHT_REVISION, DinoVoice.RAZZ, "5 Sawaal ki Fees 😏",
            "Sapne mein sawaal aayein, usse pehle yahan solve karo 🌙", "🌙 Quick Bedtime Set", "SOLVE ➔", "hero_start_test"),
        n("night_champ_1", NotifCategory.NIGHT_REVISION, DinoVoice.CHAMP, "Aaj ka Hisaab 🎯",
            "Din khatam hone se pehle goal khatam. Aaj ka test diya ya nahi?", "⚡ Prime Time Revision", "CHECK ➔", "mock_tests"),
        n("night_hammu_1", NotifCategory.NIGHT_REVISION, DinoVoice.HAMMU, "Goodnight Test? ✨",
            "Sone se pehle mujhe ek chhota goodnight test? Phir meethe sapne 🥺", "✨ Earn Night Diamonds", "PLAY ➔", "hero_start_test"),
        n("night_ladki_1", NotifCategory.NIGHT_REVISION, DinoVoice.LADKI, "Bedtime Revision 📒",
            "Sone se pehle 10 min revision kar lein? Main saath hoon.", "📝 Quick Notes & Flash Review", "NOTES ➔", "all_subjects"),

        // STREAK IN DANGER
        n("streak_razz_1", NotifCategory.STREAK_DANGER, DinoVoice.RAZZ, "Streak ICU mein hai 🩺",
            "Streak ICU mein hai, doctor sahab aap hi ho! Raat 12 baje kaddu ban jayegi 🎃", "🔥 {din} din ki streak bachao!", "SAVE STREAK ➔", "hero_start_test"),
        n("streak_champ_1", NotifCategory.STREAK_DANGER, DinoVoice.CHAMP, "{din} Din ki Mehnat 🔥",
            "{din} din ki mehnat. Aaj mat todo. Ek chhota test. Streak safe. Simple.", "⚡ Takes under 10 minutes", "START TEST ➔", "hero_start_test"),
        n("streak_hammu_1", NotifCategory.STREAK_DANGER, DinoVoice.HAMMU, "Streak Bacha Lo Please 🥺",
            "Meri pyaari {din} din ki streak… humari dosti toot jayegi? Abhi 1 test do 🔥", "🔥 Keep your flame burning", "PROTECT ➔", "hero_start_test"),
        n("streak_ladki_1", NotifCategory.STREAK_DANGER, DinoVoice.LADKI, "Bas 10 Minute Hain? 🔥",
            "Streak bachane ke liye bas 10 minute hain kya {name}? Aaj ka ek test baaki hai!", "🔥 Protect {din}-Day Streak", "START NOW ➔", "hero_start_test"),

        // PAUSED / INCOMPLETE TEST
        n("paused_razz_1", NotifCategory.PAUSED_TEST, DinoVoice.RAZZ, "Picture Abhi Baaki Hai 🎬",
            "Sawaal {num} abhi bhi muh taak raha hai 👀 — Test beech mein chhod gaye?", "▶ Resume saved test directly", "RESUME ➔", "hero_resume_test"),
        n("paused_champ_1", NotifCategory.PAUSED_TEST, DinoVoice.CHAMP, "Adhoora Test Finish Karo",
            "Jo shuru kiya, use khatam karo! Sawaal {num} se abhi resume karo.", "⏱ Saved progress waiting", "RESUME ➔", "hero_resume_test"),
        n("paused_hammu_1", NotifCategory.PAUSED_TEST, DinoVoice.HAMMU, "Test Thand Mein Akela Hai 🥶",
            "Aadha test chhod gaye? Wapas aao {name}, maine aapka page pakad ke rakha hai!", "▶ Continue from Q.{num}", "RESUME ➔", "hero_resume_test"),
        n("paused_ladki_1", NotifCategory.PAUSED_TEST, DinoVoice.LADKI, "Test Saved Hai 👍",
            "Koi call aa gaya tha? Wahin se resume karein jahan Q.{num} par chhoda tha?", "▶ Tap to jump back in", "RESUME ➔", "hero_resume_test"),

        // AWAY / MISS KIYA
        n("away5h_razz", NotifCategory.AWAY_5H, DinoVoice.RAZZ, "Itni Lambi Chai? ☕",
            "5 ghante ho gaye! Main yahan bore ho raha hoon, 5 sawaal khelo na 🎲", "⚡ Quick 10-Min Practice", "PLAY ➔", "hero_start_test"),
        n("away5h_hammu", NotifCategory.AWAY_5H, DinoVoice.HAMMU, "Hammu Misses You 🥺",
            "5 ghante se aapko dekha nahi… main darwaze pe baitha hoon, aaoge na?", "💎 Earn diamonds with 1 set", "OPEN ➔", "hero_start_test"),
        n("away5h_ladki", NotifCategory.AWAY_5H, DinoVoice.LADKI, "Break Ho Gaya?",
            "Chhota break ho gaya {name}? Chalo ek chhota {subject} set karte hain.", "📚 Resume Study Flow", "START ➔", "all_subjects"),
        n("away1d_razz", NotifCategory.AWAY_1D, DinoVoice.RAZZ, "1 Din Gayab! 👽",
            "Alien utha le gaye the kya? Kal ka test pooch raha tha, 'mera kya kasoor?'", "🔥 Come back with 1 test", "RETURN ➔", "hero_start_test"),
        n("away1d_hammu", NotifCategory.AWAY_1D, DinoVoice.HAMMU, "Kal Intezaar Kiya 🥺",
            "Kal aap nahi aaye… aapke bina diamonds bhi feeke lag rahe hain.", "💎 Your Dino Squad misses you", "COME BACK ➔", "hero_start_test"),
        n("away1d_ladki", NotifCategory.AWAY_1D, DinoVoice.LADKI, "Hey {name}, Sab Theek?",
            "Kal busy the? Koi nahi, aaj saath mein ek chhota set karte hain 🌱", "✨ No pressure — 5 questions", "START ➔", "hero_start_test"),
        n("away2d_razz", NotifCategory.AWAY_2D, DinoVoice.RAZZ, "Books Unfollowed You 📚",
            "2 din ho gaye! Books ne tumhe unfollow kar diya, main deewar se baatein kar raha hoon 🧱", "⚡ Come back for {exam}", "OPEN ➔", "mock_tests"),
        n("away2d_champ", NotifCategory.AWAY_2D, DinoVoice.CHAMP, "Competition Nahi Ruka!",
            "2 din ka gap {name}. Competition ruka nahi hai, revision se shuru karo.", "🎯 {exam} Prep Tracker", "REVISE ➔", "all_subjects"),
        n("away3d_razz", NotifCategory.AWAY_3D_PLUS, DinoVoice.RAZZ, "Missing Poster Alert 🚨",
            "3 din se gayab! Ab toh FIR likhwani padegi… ya sirf mujhse naraazgi? 🙃", "🚀 Restart in 2 minutes", "I'M BACK ➔", "hero_start_test"),
        n("away3d_ladki", NotifCategory.AWAY_3D_PLUS, DinoVoice.LADKI, "Fresh Start Today 🌱",
            "{exam} ka sapna abhi bhi tumhara hai {name}. Bina guilt ke naya start karein?", "💚 Gentle 5-Question Comeback", "START ➔", "hero_start_test"),
        n("away3d_hammu", NotifCategory.AWAY_3D_PLUS, DinoVoice.HAMMU, "Ek Baar Aa Jao 🥹",
            "Kya main itna boring hoon? Ek baar aa jao {name}, gale lag jaunga 🤗", "🐾 Your study buddy awaits", "VISIT ➔", "mock_tests"),

        // BATTERY & CHARGING
        n("bat15_razz", NotifCategory.BATTERY_15, DinoVoice.RAZZ, "Battery 15%, Josh 100% 🔍",
            "15%! Charger dhoondo, tab tak sawaal main dhoondta hoon — josh 100% rakho 😎", "🔋 Low battery • Quick 5-Q revision", "QUIZ ➔", "all_subjects"),
        n("bat15_hammu", NotifCategory.BATTERY_15, DinoVoice.HAMMU, "Battery 15% Bachi Hai 🥺",
            "Mujhe andhere se darr lagta hai… charger laga do na, phir saath padhenge!", "🔌 Plug in & keep learning", "NOTES ➔", "all_subjects"),
        n("bat5_razz", NotifCategory.BATTERY_5, DinoVoice.RAZZ, "Phone ICU Mein Hai 🚑",
            "5%! Itni battery mein toh Razz bhi power saving pe hai 🐢 — Pehle charger lagao!", "🔌 Progress auto-saved", "OPEN ➔", "mock_tests"),
        n("bat5_ladki", NotifCategory.BATTERY_5, DinoVoice.LADKI, "Battery 5% Warning 🔌",
            "Charger laga lo {name}, warna test beech mein rukega. Pehle charge kar lo!", "🔋 Safe Prep Reminder", "GOT IT ➔", "mock_tests"),
        n("bat1_razz", NotifCategory.BATTERY_1, DinoVoice.RAZZ, "1%! Aakhri Shabd 💀",
            "1%! Alvida duniya, charger ko mera salaam 🫡 — Phone band ho toh kitaab uthana!", "📖 Offline prep never stops", "OPEN ➔", "mock_tests"),
        n("bat1_hammu", NotifCategory.BATTERY_1, DinoVoice.HAMMU, "Bas 1% Battery… 🥺",
            "Mujhe bhool mat jaana {name}! Charge karke wapas bulaoge na?", "🔌 See you after charging!", "OKAY ➔", "mock_tests"),
        n("charger_razz", NotifCategory.CHARGER_IDLE, DinoVoice.RAZZ, "Phone Charge Pe Hai 🔌",
            "Phone charge ho raha hai — dimaag kab charge karoge? 1 test kar lo!", "⚡ 10-Min Short Practice", "CHARGE UP ➔", "hero_start_test"),
        n("bat_full_razz", NotifCategory.BATTERY_FULL, DinoVoice.RAZZ, "Battery Full • Ab Padhai Full ⚡",
            "Phone 100%! Tumhari {exam} taiyari? Awkward… 👀 Chalo ek test lagao!", "🔋 100% Battery Ready", "START TEST ➔", "hero_start_test"),

        // DIAMONDS & WEEKLY SUMMARY
        n("dia_razz", NotifCategory.DIAMONDS_UNLOCK, DinoVoice.RAZZ, "Diamonds ka Achaar? 💎",
            "Diamonds jama karke achaar daaloge? Jeb bhari hai seth ji, naya character le lo 🛍️", "💎 {count} Diamonds balance ready", "SHOP ➔", "hero_choose_character"),
        n("dia_hammu", NotifCategory.DIAMONDS_UNLOCK, DinoVoice.HAMMU, "Diamonds Poore Ho Gaye! 💎",
            "Aapka khazana bada ho raha hai ✨ — Ab naya Dino ghar le chalo!", "🐾 Choose Character & Poses", "UNLOCK ➔", "hero_choose_character"),
        n("weekly_champ", NotifCategory.WEEKLY_SUMMARY, DinoVoice.CHAMP, "Sunday Weekly Mock Ready 🏆",
            "Weekly mock ready hai {name}! {tests} tests, {accuracy}% accuracy — agla target upar.", "📊 Full Mock & All-India Practice", "MOCK NOW ➔", "mock_tests")
    )
}
