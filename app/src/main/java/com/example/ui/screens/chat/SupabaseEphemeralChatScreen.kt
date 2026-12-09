package com.example.ui.screens.chat

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedContent
import com.example.ui.components.AppRouteTransitions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppRepository
import com.example.data.ChatMessage
import com.example.data.DirectChatUser
import com.example.data.MessageStatus
import com.example.data.supabase.SupabaseChatRepository
import com.example.data.supabase.SupabaseClient
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Self-destructing Supabase Peer Chat screen.
 * - Messages fetched via `pop_ephemeral_messages` are persisted on-device in SharedPreferences
 *   and deleted from the Supabase server in the exact same transaction.
 * - Displays an automatic countdown timer when free-tier usage quota / flood protection triggers.
 */
@Composable
fun SupabaseEphemeralChatScreen(
    repository: AppRepository,
    onNavigateBack: () -> Unit = {},
    initialActiveUserId: String? = null,
    onClearInitialActiveUser: () -> Unit = {},
    onActiveChatChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val myUid = remember { repository.getEffectiveUserId() }
    val myName by repository.userName.collectAsState()
    val myHandle by repository.userHandle.collectAsState()
    val myDigit by repository.userDigit.collectAsState()

    val cooldownSeconds by SupabaseChatRepository.cooldownSeconds.collectAsState()
    val statusBanner by SupabaseChatRepository.statusBanner.collectAsState()

    var peers by remember { mutableStateOf(SupabaseChatLocalStore.loadPeers(context)) }
    var messagesByPeer by remember { mutableStateOf(SupabaseChatLocalStore.loadMessagesMap(context)) }
    var activePeer by remember { mutableStateOf<DirectChatUser?>(null) }

    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<DirectChatUser>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var draftText by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }

    LaunchedEffect(initialActiveUserId, peers) {
        if (!initialActiveUserId.isNullOrBlank()) {
            peers.firstOrNull { it.id == initialActiveUserId }?.let {
                activePeer = it
            }
            onClearInitialActiveUser()
        }
    }

    LaunchedEffect(activePeer) {
        onActiveChatChanged(activePeer != null)
    }

    DisposableEffect(myUid) {
        scope.launch {
            SupabaseChatRepository.upsertOwnProfile(
                uid = myUid,
                username = myHandle,
                displayName = myName,
                targetExam = "Competitive",
                userDigit = myDigit.toInt(),
                avatarBgColor = 0xFF0F4739L,
                userCharId = 0,
                userPoseIndex = 0
            )
        }
        SupabaseChatRepository.startForegroundChatPolling(myUid) { incoming ->
            val updatedMsgs = messagesByPeer.toMutableMap()
            val updatedPeers = peers.toMutableList()
            for (msg in incoming) {
                val peerKey = msg.channelKey.ifBlank { msg.sender }
                val currentList = updatedMsgs[peerKey].orEmpty()
                updatedMsgs[peerKey] = currentList + msg
                if (updatedPeers.none { it.id == peerKey }) {
                    updatedPeers.add(
                        0,
                        DirectChatUser(
                            id = peerKey,
                            name = msg.sender,
                            username = "@${peerKey.take(8)}",
                            targetExam = "Peer",
                            lastMessage = msg.text,
                            lastMessageTime = msg.timestamp,
                            unreadCount = if (activePeer?.id == peerKey) 0 else 1
                        )
                    )
                } else {
                    val idx = updatedPeers.indexOfFirst { it.id == peerKey }
                    val existing = updatedPeers[idx]
                    updatedPeers[idx] = existing.copy(
                        lastMessage = msg.text,
                        lastMessageTime = msg.timestamp,
                        unreadCount = if (activePeer?.id == peerKey) 0 else existing.unreadCount + 1
                    )
                }
            }
            messagesByPeer = updatedMsgs
            peers = updatedPeers
            SupabaseChatLocalStore.saveMessagesMap(context, updatedMsgs)
            SupabaseChatLocalStore.savePeers(context, updatedPeers)
        }
        onDispose {
            SupabaseChatRepository.stopForegroundChatPolling()
            onActiveChatChanged(false)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .imePadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0F4739))
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (activePeer != null) activePeer = null else onNavigateBack()
                }
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activePeer?.name ?: "Ephemeral Peer Chat",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (activePeer != null) {
                        "${activePeer!!.username} • Self-destructing server relay"
                    } else if (SupabaseClient.isConfigured) {
                        "Auto-deletes from server on receipt • Zero bloat"
                    } else {
                        "Configure SUPABASE_URL & SUPABASE_ANON_KEY in .env for live sync"
                    },
                    color = Color(0xFFA7F3D0),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = "Ephemeral Privacy",
                tint = Color(0xFF6EE7B7),
                modifier = Modifier.padding(end = 8.dp).size(20.dp)
            )
        }

        // Rate-limit Cooldown Timer Banner
        if (cooldownSeconds > 0) {
            Surface(
                color = Color(0xFFFEF3C7),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.LockClock,
                        contentDescription = null,
                        tint = Color(0xFFB45309),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val mins = cooldownSeconds / 60
                    val secs = cooldownSeconds % 60
                    Text(
                        text = "${statusBanner.ifBlank { "Rate-limit cooldown" }} • ${String.format(Locale.US, "%02d:%02d", mins, secs)}",
                        color = Color(0xFF92400E),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        AnimatedContent(
            targetState = activePeer != null,
            transitionSpec = {
                AppRouteTransitions.folderDepthTransition(goingDeeper = targetState)
            },
            label = "ephemeral_chat_room_transition",
            modifier = Modifier.weight(1f)
        ) { inChat ->
            if (!inChat) {
                // Peer List + Search View
            Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search friend @username or name...", fontSize = 13.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = ""; searchResults = emptyList() }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear")
                                }
                            }
                        }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (searchQuery.trim().length < 2) {
                                Toast.makeText(context, "Type at least 2 characters", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            isSearching = true
                            scope.launch {
                                searchResults = SupabaseChatRepository.searchUsers(searchQuery, myUid)
                                isSearching = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F4739))
                    ) {
                        if (isSearching) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.PersonSearch, contentDescription = "Search")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                val listToShow = if (searchResults.isNotEmpty()) searchResults else peers
                if (listToShow.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                            Text(
                                text = "Instant Ephemeral Study Chat",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Messages stay saved on your phone and disappear immediately from the Supabase server after delivery.",
                                fontSize = 13.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listToShow, key = { it.id }) { peer ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (peers.none { it.id == peer.id }) {
                                            val updated = listOf(peer) + peers
                                            peers = updated
                                            SupabaseChatLocalStore.savePeers(context, updated)
                                        }
                                        activePeer = peer
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .background(Color(0xFF0F4739), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = peer.name.firstOrNull()?.uppercase() ?: "A",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(peer.name, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = Color(0xFF0F172A))
                                        Text(
                                            text = peer.lastMessage.ifBlank { peer.username },
                                            fontSize = 12.sp,
                                            color = Color(0xFF64748B),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(peer.lastMessageTime, fontSize = 11.sp, color = Color(0xFF94A3B8))
                                }
                            }
                        }
                    }
                }
            }
            } else {
                // Active Conversation View
                val peer = activePeer!!
                val thread = messagesByPeer[peer.id].orEmpty()
                Column(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                items(thread, key = { it.id }) { msg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (msg.isFromUser) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (msg.isFromUser) Color(0xFF0F4739) else Color.White,
                            border = if (msg.isFromUser) null else BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.widthIn(max = 280.dp)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(
                                    text = msg.text,
                                    color = if (msg.isFromUser) Color.White else Color(0xFF0F172A),
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = msg.timestamp,
                                    color = if (msg.isFromUser) Color(0xFFA7F3D0) else Color(0xFF94A3B8),
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = draftText,
                    onValueChange = { if (it.length <= 1200) draftText = it },
                    placeholder = {
                        Text(
                            if (cooldownSeconds > 0) "Cooldown: ${cooldownSeconds}s..." else "Type message...",
                            fontSize = 13.sp
                        )
                    },
                    enabled = cooldownSeconds == 0,
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    enabled = draftText.isNotBlank() && !isSending && cooldownSeconds == 0,
                    onClick = {
                        val txt = draftText.trim()
                        if (txt.isEmpty()) return@IconButton
                        draftText = ""
                        isSending = true
                        val nowStr = SimpleDateFormat("hh:mm a", Locale.US).format(Date())
                        val localMsg = ChatMessage(
                            id = "loc_${System.currentTimeMillis()}",
                            sender = myName.ifBlank { "Me" },
                            text = txt,
                            isFromUser = true,
                            timestamp = nowStr,
                            channelKey = peer.id,
                            status = MessageStatus.SENT
                        )
                        val updatedMap = messagesByPeer.toMutableMap()
                        updatedMap[peer.id] = updatedMap[peer.id].orEmpty() + localMsg
                        messagesByPeer = updatedMap
                        SupabaseChatLocalStore.saveMessagesMap(context, updatedMap)

                        scope.launch {
                            val outcome = SupabaseChatRepository.sendEphemeralMessage(
                                senderUid = myUid,
                                receiverUid = peer.id,
                                senderName = myName,
                                channelKey = myUid,
                                body = txt
                            )
                            isSending = false
                            if (!outcome.deliveredToRelay && outcome.infoMessage.isNotBlank()) {
                                Toast.makeText(context, outcome.infoMessage, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send",
                        tint = if (draftText.isNotBlank() && cooldownSeconds == 0) Color(0xFF0F4739) else Color(0xFF94A3B8)
                    )
                }
            }
                }
            }
        }
    }
}
