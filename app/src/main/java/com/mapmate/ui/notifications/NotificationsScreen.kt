package com.mapmate.ui.notifications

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mapmate.data.remote.NotificationItem
import com.mapmate.ui.MapMateViewModel
import com.mapmate.ui.components.RoundIconButton
import com.mapmate.ui.theme.DMSans
import com.mapmate.ui.theme.NavX
import com.mapmate.ui.theme.Syne

// full-screen notifications list — loads on open, tap marks read
@Composable
fun NotificationsScreen(onBack: () -> Unit, vm: MapMateViewModel = viewModel()) {
    val notifications by vm.notifications.collectAsState()

    // load as soon as the screen opens
    LaunchedEffect(Unit) { vm.loadNotifications() }

    Column(
        Modifier
            .fillMaxSize()
            .background(NavX.bg)
            .statusBarsPadding()
            .padding(horizontal = 18.dp, vertical = 8.dp),
    ) {
        // header row: back + title
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                onClick = onBack,
            )
            Text(
                "Notifications",
                fontFamily = Syne,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 25.sp,
                color = NavX.text,
                modifier = Modifier.padding(start = 12.dp),
            )
        }

        Spacer(Modifier.height(14.dp))

        if (notifications.isEmpty()) {
            // empty state — centered in the remaining space
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Rounded.Notifications,
                        contentDescription = null,
                        tint = NavX.muted,
                        modifier = Modifier.size(48.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "No notifications yet",
                        fontFamily = Syne,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        color = NavX.muted,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Friend requests and alerts will appear here",
                        fontFamily = DMSans,
                        fontSize = 13.sp,
                        color = NavX.muted.copy(alpha = 0.7f),
                    )
                }
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                notifications.forEach { item ->
                    NotificationRow(
                        item = item,
                        onTap = { vm.markRead(item.id) },
                    )
                }
                // bottom padding so the last item clears the nav bar
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

// one notification row — unread items get a subtle accent left-border tint
@Composable
private fun NotificationRow(item: NotificationItem, onTap: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (!item.read) NavX.accentSoft else NavX.card)
            .border(
                1.dp,
                if (!item.read) NavX.accent.copy(alpha = 0.4f) else NavX.border,
                RoundedCornerShape(16.dp),
            )
            .clickable { onTap() }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // notification type icon well
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (!item.read) NavX.accent.copy(alpha = 0.18f) else NavX.surface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Notifications,
                contentDescription = null,
                tint = if (!item.read) NavX.accentLight else NavX.muted,
                modifier = Modifier.size(20.dp),
            )
        }

        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                fontFamily = Syne,
                fontWeight = if (!item.read) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = 14.5.sp,
                color = NavX.text,
            )
            if (item.body.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    item.body,
                    fontFamily = DMSans,
                    fontSize = 12.5.sp,
                    color = NavX.muted,
                    maxLines = 2,
                )
            }
        }

        // unread dot on the right
        if (!item.read) {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(8.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(NavX.accent),
            )
        }
    }
}
