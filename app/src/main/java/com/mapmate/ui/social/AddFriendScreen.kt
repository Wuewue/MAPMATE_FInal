package com.mapmate.ui.social

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mapmate.BuildConfig
import com.mapmate.data.remote.NotificationItem
import com.mapmate.data.remote.UserSearchResult
import com.mapmate.ui.MapMateViewModel
import com.mapmate.ui.components.NavXAvatar
import com.mapmate.ui.components.Pill
import com.mapmate.ui.components.RoundIconButton
import com.mapmate.ui.components.SectionHeader
import com.mapmate.ui.theme.DMSans
import com.mapmate.ui.theme.NavX
import com.mapmate.ui.theme.Syne

// real mode: search calls vm.searchUsers, add sends a real friend request, incoming requests come from notifications
// demo mode: requests from hardcoded list, suggestions from DemoData, accept calls vm::acceptRequest (engine path)
@Composable
fun AddFriendScreen(onBack: () -> Unit, vm: MapMateViewModel = viewModel()) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }

    // real-mode search results + already-sent set
    val searchResults by vm.searchResults.collectAsState()
    val sentRequests by vm.sentRequests.collectAsState()

    // real mode: pull friend-request notifications to build the incoming requests list
    // notification type "friend_request" carries actorUid + title/body with the requester's name
    val allNotifications by vm.notifications.collectAsState()
    val incomingRealRequests = remember(allNotifications) {
        allNotifications.filter { it.type == "friend_request" }
    }

    // load real notifications on open (so incoming requests are available in real mode)
    LaunchedEffect(Unit) { vm.loadNotifications() }

    // demo mode: local mutable lists so accept/dismiss removes the item instantly
    val demoRequests = remember {
        mutableStateListOf(
            Triple("Liam Foster", "LF", 3),
            Triple("Zoe Adams", "ZA", 1),
        )
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(NavX.bg)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 8.dp),
    ) {
        // header: back arrow + title
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                onClick = onBack,
            )
            Text(
                "Add Friends",
                fontFamily = Syne,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 25.sp,
                color = NavX.text,
                modifier = Modifier.padding(start = 12.dp),
            )
        }

        Spacer(Modifier.height(14.dp))

        // search field — real mode: fires vm.searchUsers on each change; demo mode: no-op (results stay empty)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(NavX.card)
                .border(1.dp, NavX.border, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = NavX.muted, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        "Search name or @username",
                        color = NavX.muted.copy(alpha = 0.7f),
                        fontFamily = DMSans,
                        fontSize = 14.5.sp,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { q ->
                        query = q
                        // debounce isn't strictly needed here since the user types character-by-character;
                        // the cloud function is cheap so fire on each change in real mode
                        vm.searchUsers(q)
                    },
                    singleLine = true,
                    textStyle = TextStyle(color = NavX.text, fontFamily = DMSans, fontSize = 14.5.sp),
                    cursorBrush = SolidColor(NavX.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // search results — only shown when query is non-empty (real mode returns results; demo mode stays hidden)
        if (query.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            SectionHeader(text = "Search results")
            if (searchResults.isEmpty()) {
                Text(
                    "No users found",
                    fontFamily = DMSans,
                    fontSize = 13.sp,
                    color = NavX.muted,
                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp),
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    searchResults.forEach { user ->
                        SearchResultRow(
                            user = user,
                            sent = user.uid in sentRequests,
                            onAdd = {
                                vm.sendFriendRequest(user.uid)
                                Toast.makeText(context, "Request sent to ${user.displayName}", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // requests section — real mode shows notification-derived requests; demo mode uses hardcoded list
        val requestCount = if (BuildConfig.DEMO_MODE) demoRequests.size else incomingRealRequests.size
        SectionHeader(
            text = "Requests",
            trailing = if (requestCount > 0) {
                { Pill(text = "$requestCount", bg = NavX.accent, fg = Color.White) }
            } else null,
        )

        if (BuildConfig.DEMO_MODE) {
            // demo path: local mutable list of hardcoded requests
            if (demoRequests.isEmpty()) {
                Text(
                    "No pending requests",
                    fontFamily = DMSans, fontSize = 13.sp, color = NavX.muted,
                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp),
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    demoRequests.toList().forEach { item ->
                        val (name, initials, mutual) = item
                        RequestRow(
                            name = name,
                            initials = initials,
                            subtitle = "$mutual mutual friends",
                            onAccept = {
                                vm.acceptRequest(name, initials) // demo engine path
                                demoRequests.remove(item)
                                Toast.makeText(context, "Added $name", Toast.LENGTH_SHORT).show()
                            },
                            onDismiss = { demoRequests.remove(item) },
                        )
                    }
                }
            }
        } else {
            // real mode: friend-request notifications as the source of incoming requests
            if (incomingRealRequests.isEmpty()) {
                Text(
                    "No pending requests",
                    fontFamily = DMSans, fontSize = 13.sp, color = NavX.muted,
                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp),
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    incomingRealRequests.forEach { notif ->
                        RequestRow(
                            name = notif.title,
                            // derive initials from the notification title (first letters of first/last word)
                            initials = notif.title.split(" ").filter { it.isNotBlank() }
                                .take(2).joinToString("") { it.first().uppercase() },
                            subtitle = notif.body,
                            onAccept = {
                                val actorUid = notif.actorUid ?: return@RequestRow
                                vm.acceptRequestUid(actorUid)
                                Toast.makeText(context, "Added ${notif.title}", Toast.LENGTH_SHORT).show()
                            },
                            onDismiss = {
                                // mark read so it disappears from the list on next load
                                vm.markRead(notif.id)
                            },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(32.dp))
    }
}

// one search result row with "Add" or "Sent" pill
@Composable
private fun SearchResultRow(user: UserSearchResult, sent: Boolean, onAdd: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(NavX.card)
            .border(1.dp, NavX.border, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NavXAvatar(initials = user.initials)
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(user.displayName, fontFamily = Syne, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, color = NavX.text)
            if (user.username != null) {
                Text("@${user.username}", fontFamily = DMSans, fontSize = 12.5.sp, color = NavX.muted)
            }
        }
        if (sent) {
            // already sent — show a muted "Sent" pill, not tappable
            Pill(text = "Sent", bg = NavX.card, fg = NavX.muted)
        } else {
            Pill(
                text = "Add",
                bg = NavX.accentSoft,
                fg = NavX.accentLight,
                modifier = Modifier.clickable(onClick = onAdd),
            )
        }
    }
}

// one incoming friend request row with accept & dismiss
@Composable
private fun RequestRow(
    name: String,
    initials: String,
    subtitle: String,
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(NavX.card)
            .border(1.dp, NavX.border, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NavXAvatar(initials = initials)
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(name, fontFamily = Syne, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, color = NavX.text)
            Text(subtitle, fontFamily = DMSans, fontSize = 12.5.sp, color = NavX.muted)
        }
        Spacer(Modifier.width(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RoundIconButton(icon = Icons.Rounded.Check, onClick = onAccept, accent = true, size = 38)
            RoundIconButton(icon = Icons.Rounded.Close, onClick = onDismiss, size = 38)
        }
    }
}
