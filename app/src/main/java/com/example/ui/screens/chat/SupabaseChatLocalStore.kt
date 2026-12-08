package com.example.ui.screens.chat

import android.content.Context
import com.example.data.ChatMessage
import com.example.data.DirectChatUser
import org.json.JSONArray
import org.json.JSONObject

/**
 * On-device persistence for delivered ephemeral chat messages & peers.
 * Once fetched via Supabase `pop_ephemeral_messages`, messages live strictly on the device
 * and are deleted from the server immediately.
 */
object SupabaseChatLocalStore {
    private const val PREF_EPHEMERAL_CHAT = "supabase_ephemeral_chat_store"

    fun loadPeers(context: Context): List<DirectChatUser> {
        return try {
            val raw = context.getSharedPreferences(PREF_EPHEMERAL_CHAT, Context.MODE_PRIVATE)
                .getString("peers_json", "[]") ?: "[]"
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                DirectChatUser(
                    id = o.optString("id"),
                    name = o.optString("name", "Peer"),
                    username = o.optString("username", "@peer"),
                    targetExam = o.optString("targetExam", "Competitive"),
                    lastMessage = o.optString("lastMessage", ""),
                    lastMessageTime = o.optString("lastMessageTime", "")
                )
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun savePeers(context: Context, list: List<DirectChatUser>) {
        try {
            val arr = JSONArray()
            list.take(100).forEach { p ->
                arr.put(JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("username", p.username)
                    put("targetExam", p.targetExam)
                    put("lastMessage", p.lastMessage)
                    put("lastMessageTime", p.lastMessageTime)
                })
            }
            context.getSharedPreferences(PREF_EPHEMERAL_CHAT, Context.MODE_PRIVATE)
                .edit().putString("peers_json", arr.toString()).apply()
        } catch (_: Throwable) {}
    }

    fun loadMessagesMap(context: Context): Map<String, List<ChatMessage>> {
        return try {
            val raw = context.getSharedPreferences(PREF_EPHEMERAL_CHAT, Context.MODE_PRIVATE)
                .getString("messages_json", "{}") ?: "{}"
            val root = JSONObject(raw)
            val out = LinkedHashMap<String, List<ChatMessage>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val arr = root.optJSONArray(k) ?: continue
                val msgs = ArrayList<ChatMessage>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    msgs.add(
                        ChatMessage(
                            id = o.optString("id"),
                            sender = o.optString("sender"),
                            text = o.optString("text"),
                            isFromUser = o.optBoolean("isFromUser"),
                            timestamp = o.optString("timestamp"),
                            channelKey = k
                        )
                    )
                }
                out[k] = msgs
            }
            out
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    fun saveMessagesMap(context: Context, map: Map<String, List<ChatMessage>>) {
        try {
            val root = JSONObject()
            map.forEach { (peerId, list) ->
                val arr = JSONArray()
                list.takeLast(200).forEach { m ->
                    arr.put(JSONObject().apply {
                        put("id", m.id)
                        put("sender", m.sender)
                        put("text", m.text)
                        put("isFromUser", m.isFromUser)
                        put("timestamp", m.timestamp)
                    })
                }
                root.put(peerId, arr)
            }
            context.getSharedPreferences(PREF_EPHEMERAL_CHAT, Context.MODE_PRIVATE)
                .edit().putString("messages_json", root.toString()).apply()
        } catch (_: Throwable) {}
    }
}
