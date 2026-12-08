package com.example.data.supabase

import com.example.data.ChatMessage
import com.example.data.DirectChatUser
import com.example.data.MessageStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Self-destructing Ephemeral Chat relay via Supabase Postgres RPCs:
 * - Receiver calls `pop_ephemeral_messages` while viewing chat -> messages are atomically deleted
 *   from Supabase the instant they land on the receiver's phone!
 * - High-usage or flood senders automatically receive a server-enforced cooldown timer
 *   (`cooldownSeconds`) so Supabase free-tier storage & bandwidth stay safely under 500 MB.
 * - Zero heavy Base64 images/audio uploaded to server (text & compact test scorecards only).
 */
object SupabaseChatRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _cooldownSeconds = MutableStateFlow(0)
    val cooldownSeconds: StateFlow<Int> = _cooldownSeconds.asStateFlow()

    private val _statusBanner = MutableStateFlow("")
    val statusBanner: StateFlow<String> = _statusBanner.asStateFlow()

    @Volatile
    private var pollingJob: Job? = null

    @Volatile
    private var cooldownTickerJob: Job? = null

    data class SendOutcome(
        val deliveredToRelay: Boolean,
        val cooldownSeconds: Int = 0,
        val infoMessage: String = ""
    )

    fun startCooldownTimer(seconds: Int, reason: String) {
        if (seconds <= 0) return
        _cooldownSeconds.value = seconds
        _statusBanner.value = reason
        cooldownTickerJob?.cancel()
        cooldownTickerJob = scope.launch {
            while (_cooldownSeconds.value > 0 && isActive) {
                delay(1000L)
                _cooldownSeconds.value = (_cooldownSeconds.value - 1).coerceAtLeast(0)
            }
            if (_cooldownSeconds.value == 0) {
                _statusBanner.value = ""
            }
        }
    }

    suspend fun upsertOwnProfile(
        uid: String,
        username: String,
        displayName: String,
        targetExam: String,
        userDigit: Int,
        avatarBgColor: Long,
        userCharId: Int,
        userPoseIndex: Int
    ) {
        if (!SupabaseClient.isConfigured || uid.isBlank()) return
        val payload = JSONObject().apply {
            put("uid", uid)
            put("username", username.ifBlank { "user_$userDigit" }.trimStart('@').lowercase(Locale.ROOT))
            put("display_name", displayName.ifBlank { "Aspirant" }.take(60))
            put("target_exam", targetExam.ifBlank { "Competitive" }.take(40))
            put("user_digit", userDigit)
            put("avatar_bg_color", avatarBgColor)
            put("user_char_id", userCharId)
            put("user_pose_index", userPoseIndex)
        }
        SupabaseClient.upsertRest("user_chat_profiles", payload, onConflict = "uid")
    }

    /** Targeted prefix search (max 20 rows, never downloads full directory). */
    suspend fun searchUsers(query: String, excludeUid: String): List<DirectChatUser> {
        if (!SupabaseClient.isConfigured) return emptyList()
        val clean = query.trim().trimStart('@').trimStart('#')
        if (clean.length < 2) return emptyList()
        val encoded = java.net.URLEncoder.encode(clean, "UTF-8")
        val path = "user_chat_profiles?or=(username.ilike.*$encoded*,display_name.ilike.*$encoded*)&limit=20"
        val res = SupabaseClient.getRest(path)
        if (!res.isSuccess) return emptyList()
        val arr = SupabaseClient.parseJsonArrayOrNull(res.body) ?: return emptyList()
        val out = ArrayList<DirectChatUser>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val uId = o.optString("uid", "")
            if (uId.isBlank() || uId == excludeUid) continue
            out.add(
                DirectChatUser(
                    id = uId,
                    name = o.optString("display_name", "Aspirant"),
                    username = "@" + o.optString("username", "user").trimStart('@'),
                    targetExam = o.optString("target_exam", "Competitive"),
                    avatarColor = o.optLong("avatar_bg_color", 0xFF2563EBL),
                    lastMessage = "Tap to start ephemeral chat",
                    lastMessageTime = "Online",
                    userDigit = o.optInt("user_digit", i + 1),
                    avatarBgColor = o.optLong("avatar_bg_color", 0xFF2563EBL),
                    userCharId = o.optInt("user_char_id", 0),
                    userPoseIndex = o.optInt("user_pose_index", 0)
                )
            )
        }
        return out
    }

    /** Sends message through Supabase RPC (enforces rate limit & free-tier cooldown protection). */
    suspend fun sendEphemeralMessage(
        senderUid: String,
        receiverUid: String,
        senderName: String,
        channelKey: String,
        body: String
    ): SendOutcome {
        if (_cooldownSeconds.value > 0) {
            return SendOutcome(
                deliveredToRelay = false,
                cooldownSeconds = _cooldownSeconds.value,
                infoMessage = "Rate-limit timer active (${_cooldownSeconds.value}s left)."
            )
        }
        if (!SupabaseClient.isConfigured) {
            return SendOutcome(
                deliveredToRelay = false,
                infoMessage = "Saved locally. Add SUPABASE_URL & SUPABASE_ANON_KEY in .env to enable live relay."
            )
        }
        val cleanBody = body.trim().take(1200)
        if (cleanBody.isEmpty()) return SendOutcome(false, infoMessage = "Empty message")

        val params = JSONObject().apply {
            put("p_sender_uid", senderUid)
            put("p_receiver_uid", receiverUid)
            put("p_sender_name", senderName.ifBlank { "Aspirant" }.take(60))
            put("p_channel_key", channelKey)
            put("p_body", cleanBody)
        }
        val res = SupabaseClient.callRpc("send_ephemeral_message", params)
        if (!res.isSuccess) {
            return SendOutcome(false, infoMessage = "Relay unavailable (${res.code})")
        }
        val obj = SupabaseClient.parseJsonObjectOrNull(res.body) ?: return SendOutcome(true)
        val ok = obj.optBoolean("ok", true)
        val cd = obj.optInt("cooldown_seconds", 0)
        val reason = obj.optString("reason", "")
        if (!ok && cd > 0) {
            startCooldownTimer(cd, reason.ifBlank { "Cooldown timer active (${cd}s)" })
        }
        return SendOutcome(ok, cd, reason)
    }

    /** Fetches unread messages and immediately deletes them from Supabase Postgres in one atomic RPC. */
    suspend fun popUnreadMessages(receiverUid: String): List<ChatMessage> {
        if (!SupabaseClient.isConfigured || receiverUid.isBlank()) return emptyList()
        val params = JSONObject().apply { put("p_receiver_uid", receiverUid) }
        val res = SupabaseClient.callRpc("pop_ephemeral_messages", params)
        if (!res.isSuccess) return emptyList()
        val arr = SupabaseClient.parseJsonArrayOrNull(res.body) ?: return emptyList()
        if (arr.length() == 0) return emptyList()
        val timeFmt = SimpleDateFormat("hh:mm a", Locale.US)
        val out = ArrayList<ChatMessage>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val senderUid = o.optString("sender_uid", "")
            val ch = o.optString("channel_key", senderUid).ifBlank { senderUid }
            out.add(
                ChatMessage(
                    id = o.optString("id", "supa_${System.currentTimeMillis()}_$i"),
                    sender = o.optString("sender_name", "Friend"),
                    text = o.optString("body", ""),
                    isFromUser = false,
                    timestamp = timeFmt.format(Date()),
                    channelKey = ch,
                    isRead = false,
                    status = MessageStatus.DELIVERED
                )
            )
        }
        return out
    }

    fun startForegroundChatPolling(
        receiverUid: String,
        pollIntervalMs: Long = 3500L,
        onDelivered: (List<ChatMessage>) -> Unit
    ) {
        if (!SupabaseClient.isConfigured || receiverUid.isBlank()) return
        pollingJob?.cancel()
        pollingJob = scope.launch {
            while (isActive) {
                val delivered = popUnreadMessages(receiverUid)
                if (delivered.isNotEmpty()) {
                    onDelivered(delivered)
                }
                delay(pollIntervalMs)
            }
        }
    }

    fun stopForegroundChatPolling() {
        pollingJob?.cancel()
        pollingJob = null
    }
}
