package com.mapmate.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mapmate.data.remote.MyProfile
import com.mapmate.demo.DemoState
import com.mapmate.ui.components.NavXAvatar
import com.mapmate.ui.components.RoundIconButton
import com.mapmate.ui.components.SectionHeader
import com.mapmate.ui.theme.DMSans
import com.mapmate.ui.theme.NavX
import com.mapmate.ui.theme.Syne

@Composable
fun ProfileScreen(
    state: DemoState,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit = {},         // back arrow -> returns to map tab
    onOpenNotifications: () -> Unit = {},
    onEditProfile: () -> Unit = {},
    myProfile: MyProfile? = null,   // real-mode profile; null in demo mode
    modifier: Modifier = Modifier,
) {
    // derive display values — real profile wins, sensible fallbacks for demo mode
    val displayName = myProfile?.displayName?.takeIf { it.isNotBlank() } ?: "You"
    val username = myProfile?.username?.takeIf { it.isNotBlank() }?.let { "@$it" } ?: "@you"
    val email = myProfile?.email?.takeIf { it.isNotBlank() } ?: "—"
    val phone = myProfile?.phone?.takeIf { it.isNotBlank() } ?: "Not set"
    // note: there is no account-level "streak" — per the report (UC-A14) streak is per-friend
    // (consecutive days a friend shares location) and shows as the 🔥 badge on the Friends list.
    // initials: take first char of each space-separated word, up to 2 chars
    val initials = displayName.split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifBlank { "ME" }

    Column(
        modifier
            .fillMaxSize()
            .background(NavX.bg)
            .verticalScroll(rememberScrollState()),
    ) {
        // --- gradient header panel ---
        Box(
            Modifier
                .fillMaxWidth()
                .background(
                    // smooth vertical fade: accent purple at top -> NavX.bg at bottom (no hard line)
                    Brush.verticalGradient(listOf(NavX.accent, NavX.bg)),
                ),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(
                        top = 48.dp,
                        start = 22.dp,
                        end = 22.dp,
                        bottom = 22.dp,
                    ),
            ) {
                // action row: back arrow on the left, notifications + settings on the right
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    RoundIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        onClick = onBack,
                        accent = false,
                    )
                    Row {
                        RoundIconButton(
                            icon = Icons.Rounded.Notifications,
                            onClick = onOpenNotifications,
                            accent = false,
                        )
                        Spacer(Modifier.width(8.dp))
                        RoundIconButton(
                            icon = Icons.Rounded.Settings,
                            onClick = onOpenSettings,
                            accent = false,
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                // avatar + name block — initials derived from real displayName
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clip(CircleShape).background(NavX.bg).padding(4.dp)) {
                        NavXAvatar(initials = initials, size = 84)
                    }

                    Column(Modifier.padding(start = 16.dp)) {
                        Text(
                            displayName,
                            fontFamily = Syne,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 23.sp,
                            color = Color.White,
                        )
                        Text(
                            username,
                            fontFamily = DMSans,
                            fontSize = 13.sp,
                            color = Color.White.copy(alpha = 0.7f),
                        )
                    }
                }
            }
        }

        // --- main content ---
        Column(Modifier.padding(18.dp)) {

            // --- stats: two small rounded cards (friends + nearby), matching the Edit Profile card ---
            // streak is intentionally absent here — it's a per-friend stat (see note above), not a profile one
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StatCard(value = "${state.friends.size}", label = "FRIENDS")
                StatCard(value = "${state.nearbyCount}", label = "NEARBY")
            }

            Spacer(Modifier.height(14.dp))

            // edit profile card row — taps into EditProfileScreen via onEditProfile
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(NavX.card)
                    .border(1.dp, NavX.border, RoundedCornerShape(14.dp))
                    .clickable { onEditProfile() }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Edit,
                    contentDescription = null,
                    tint = NavX.accentLight,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "Edit Profile",
                    fontFamily = Syne,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = NavX.text,
                )
            }

            // personal info section — real values from the profile
            SectionHeader("Personal info")
            InfoRow(icon = Icons.Rounded.Email, label = "Email", value = email)
            InfoRow(icon = Icons.Rounded.Phone, label = "Phone", value = phone)

            // friends section
            SectionHeader("Friends · ${state.friends.size}")

            // horizontal scroll row of friend avatars
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                state.friends.forEach { f ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(end = 14.dp),
                    ) {
                        NavXAvatar(initials = f.initials, size = 52)
                        Spacer(Modifier.height(5.dp))
                        Text(
                            f.name.substringBefore(" "),
                            fontFamily = DMSans,
                            fontSize = 11.sp,
                            color = NavX.muted,
                        )
                    }
                }
            }
        }
    }
}

// one small rounded stat card — same visual language as the Edit Profile / info-well cards
@Composable
private fun RowScope.StatCard(value: String, label: String) {
    Column(
        Modifier
            .weight(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(NavX.card)
            .border(1.dp, NavX.border, RoundedCornerShape(14.dp))
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            value,
            fontFamily = Syne,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 20.sp,
            color = NavX.text,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            fontFamily = Syne,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
            color = NavX.muted,
        )
    }
}

// icon + label/value pair used in personal info section
@Composable
private fun InfoRow(icon: ImageVector, label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 38dp icon well
        Box(
            Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(NavX.card)
                .border(1.dp, NavX.border, RoundedCornerShape(11.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = NavX.accentLight, modifier = Modifier.size(18.dp))
        }

        Spacer(Modifier.width(12.dp))

        Column {
            Text(label, fontFamily = DMSans, fontSize = 11.sp, color = NavX.muted)
            Text(value, fontFamily = DMSans, fontSize = 14.sp, color = NavX.text)
        }
    }
}
