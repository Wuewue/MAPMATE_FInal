package com.mapmate.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.offset
import com.mapmate.ui.components.pressScale
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PinDrop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mapmate.demo.AlertState
import com.mapmate.demo.DemoState
import com.mapmate.demo.FriendState
import com.mapmate.data.remote.MyProfile
import com.mapmate.privacy.OffTheGridReason
import com.mapmate.privacy.Precision
import com.mapmate.telemetry.KMotionStatus
import com.mapmate.telemetry.KTransportMode
import com.mapmate.ui.components.NavXAvatar
import com.mapmate.ui.components.PrimaryButton
import com.mapmate.ui.components.SegmentedControl
import com.mapmate.ui.components.avatarGradient
import com.mapmate.ui.map.OsmMap
import com.mapmate.ui.map.StylizedMapCanvas
import com.mapmate.ui.map.USE_OSM
import com.mapmate.ui.theme.DMSans
import com.mapmate.ui.theme.NavX
import com.mapmate.ui.theme.Syne

// full-screen map home — no destination sheet; overlays float above the map
@Composable
fun HomeScreen(
    state: DemoState,
    myProfile: MyProfile?,
    onFriendClick: (FriendState) -> Unit,
    onAddFriendClick: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onTabSelect: (Int) -> Unit,      // 0=map, 1=friends; for the pill nav
    onRecenter: () -> Unit,
    currentTab: Int,
    modifier: Modifier = Modifier,
    // raw lat/lng route from the vm (null = no active route)
    routeLatLng: List<Pair<Double, Double>>? = null,
    // human-readable "N min · X km" route info (empty = no active route)
    routeInfo: String = "",
    onClearRoute: () -> Unit = {},
    // device's own location
    selfLatLng: Pair<Double, Double>? = null,
    // motion status from gps speed
    selfMotionStatus: KMotionStatus = KMotionStatus.STILL,
    // UC-T4: true when gps hasn't sent a fix for > 60s
    selfGpsLost: Boolean = false,
    // bumped by vm.recenterOnMe()
    recenterTick: Int = 0,
    // reverse-geocoded place name
    locationLabel: String = "Hanoi",
    // selected friend id for the popup (null = no popup)
    selectedFriendId: String? = null,
    onDismissFriendPopup: () -> Unit = {},
    onSetFriendPrivacyMode: (String, String) -> Unit = { _, _ -> },
    onStartNavigation: (Double, Double, String) -> Unit = { _, _, _ -> },
    onUnfriendFriend: (String) -> Unit = {},
) {
    val selfDisplayName = myProfile?.displayName?.takeIf { it.isNotBlank() } ?: "Me"
    val selfInitials = selfDisplayName
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifBlank { "ME" }

    Box(modifier.fillMaxSize()) {

        // 1. the map fills the entire screen (edge to edge)
        if (USE_OSM) {
            OsmMap(
                friends = state.friends,
                routeLatLng = routeLatLng,
                selfLatLng = selfLatLng,
                selfInitials = selfInitials,
                selfBatteryPercent = state.self.batteryPercent,
                recenterTick = recenterTick,
                onFriendClick = { id ->
                    val f = state.friends.firstOrNull { it.id == id }
                    if (f != null) onFriendClick(f)
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // offline canvas fallback
            StylizedMapCanvas(
                friends = state.friends,
                modifier = Modifier.fillMaxSize(),
                showRoute = routeLatLng != null,
                onFriendClick = onFriendClick,
            )
        }

        // 2. subtle dark gradient scrim at the top so text is readable on any tile
        Box(
            Modifier
                .fillMaxWidth()
                .height(120.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent)
                    )
                )
        )

        // 3. top row — location label (left) + profile avatar button (right)
        Row(
            Modifier
                .statusBarsPadding()
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // plain location label: pin icon + place name, no pill background
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    Icons.Rounded.PinDrop,
                    contentDescription = null,
                    // brand purple instead of white — white vanished against the light map tiles
                    tint = NavX.accent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    locationLabel,
                    // brand purple for contrast against the predominantly white/cream map
                    color = NavX.accent,
                    fontFamily = DMSans,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    // soft white halo so the purple text still separates from darker map areas (parks, water)
                    style = androidx.compose.ui.text.TextStyle(
                        shadow = androidx.compose.ui.graphics.Shadow(
                            color = Color.White.copy(alpha = 0.8f),
                            blurRadius = 6f,
                        ),
                    ),
                )
            }

            Spacer(Modifier.width(10.dp))

            // profile avatar button — initials circle, taps → profile tab
            Box(
                Modifier
                    .size(42.dp)
                    .shadow(8.dp, CircleShape)
                    .clip(CircleShape)
                    .background(avatarGradient(selfInitials))
                    .clickable { onNavigateToProfile() },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    selfInitials,
                    color = Color.White,
                    fontFamily = Syne,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                )
            }
        }

        // 4. off-grid alert banner just below the top row
        if (state.alerts.isNotEmpty()) {
            Box(
                Modifier
                    .statusBarsPadding()
                    .padding(top = 78.dp, start = 18.dp, end = 18.dp)
                    .align(Alignment.TopStart)
            ) {
                OffGridBanner(state.alerts.first())
            }
        }

        // 5. UR-E2: empty state — no friends within 1 km overlay
        if (state.nearbyCount == 0) {
            Text(
                "No friends within 1 km",
                color = Color.White.copy(alpha = 0.8f),
                fontFamily = DMSans,
                fontSize = 13.sp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 120.dp),
                // same shadow trick as the location label
                style = androidx.compose.ui.text.TextStyle(
                    shadow = androidx.compose.ui.graphics.Shadow(
                        color = Color.Black.copy(alpha = 0.7f),
                        blurRadius = 8f,
                    ),
                ),
            )
        }

        // 6. route info pill — floats just above the bottom pill nav when a route is active
        AnimatedVisibility(
            visible = routeInfo.isNotEmpty(),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                // 96dp above the bottom so it sits just above the 72dp pill + some gap
                .padding(bottom = 96.dp),
        ) {
            Row(
                Modifier
                    .shadow(10.dp, RoundedCornerShape(24.dp))
                    .clip(RoundedCornerShape(24.dp))
                    .background(NavX.surface)
                    .border(1.dp, NavX.border, RoundedCornerShape(24.dp))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Directions, null, tint = NavX.accentLight, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(routeInfo, color = NavX.text, fontFamily = DMSans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(Modifier.width(12.dp))
                // X button clears the route
                Box(
                    Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(NavX.border)
                        .clickable { onClearRoute() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, null, tint = NavX.muted, modifier = Modifier.size(14.dp))
                }
            }
        }

        // 7. floating pill bottom nav — centered, 3 controls: Map | Recenter | Friends
        FloatingPillNav(
            currentTab = currentTab,
            onTabSelect = onTabSelect,
            onRecenter = onRecenter,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
        )

        // 8. tap-a-friend popup — animates up from near the pill when a friend is selected
        val selectedFriend = selectedFriendId?.let { id -> state.friends.firstOrNull { it.id == id } }

        // dim scrim — shown when the popup is open; tapping it dismisses the popup
        if (selectedFriend != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.30f))
                    .clickable { onDismissFriendPopup() }
            )
        }

        // card animates up from below
        AnimatedVisibility(
            visible = selectedFriend != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        ) {
            // safe cast: AnimatedVisibility only renders when visible=true, but the lambda
            // can still recompose with the old value during exit; guard with ?. so no crash
            selectedFriend?.let { f ->
                FriendPopup(
                    friend = f,
                    onDismiss = onDismissFriendPopup,
                    onSetPrivacyMode = { mode -> onSetFriendPrivacyMode(f.id, mode) },
                    onDirection = {
                        val lat = f.renderLat
                        val lng = f.renderLng
                        if (lat != null && lng != null) {
                            onStartNavigation(lat, lng, f.name)
                        }
                        onDismissFriendPopup()
                    },
                    onUnfriend = {
                        onUnfriendFriend(f.id)
                        onDismissFriendPopup()
                    },
                )
            }
        }
    }
}

// --- floating pill nav — 3 controls: Map | Recenter | Friends ---
// centered near the bottom, floating above the map with elevation shadow
@Composable
fun FloatingPillNav(
    currentTab: Int,
    onTabSelect: (Int) -> Unit,
    onRecenter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // slow glow pulse on the raised recenter button so it feels alive
    val pulse = rememberInfiniteTransition(label = "fab_pulse")
    val glow by pulse.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Reverse),
        label = "fab_glow",
    )
    val fabSource = remember { MutableInteractionSource() }

    // box so the recenter fab can sit raised above the pill bar without being clipped.
    // fillMaxWidth so the bar stretches nearly edge-to-edge instead of floating narrow.
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        Row(
            Modifier
                .fillMaxWidth()
                // 14dp inset + 24dp radius == the friend popup card, so the two line up perfectly
                .padding(horizontal = 14.dp)
                .shadow(12.dp, RoundedCornerShape(24.dp), ambientColor = NavX.accentGlow.copy(alpha = 0.25f), spotColor = NavX.accentGlow.copy(alpha = 0.25f))
                .clip(RoundedCornerShape(24.dp))
                .background(NavX.surface)
                .border(1.dp, NavX.border, RoundedCornerShape(24.dp))
                .height(58.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PillNavItem(Icons.Rounded.Map, "Map", currentTab == 0, Modifier.weight(1f)) { onTabSelect(0) }
            Spacer(Modifier.width(64.dp))   // gap that the raised fab sits over
            PillNavItem(Icons.Rounded.Group, "Friends", currentTab == 1, Modifier.weight(1f)) { onTabSelect(1) }
        }

        // raised recenter fab — lifted above the slim bar, pulsing glow + press squish
        Box(
            Modifier
                .offset(y = (-20).dp)
                .size(60.dp)
                .pressScale(0.90f, fabSource)
                .shadow(16.dp, CircleShape, ambientColor = NavX.accentGlow.copy(alpha = glow), spotColor = NavX.accentGlow.copy(alpha = glow))
                .clip(CircleShape)
                .background(NavX.accent)
                .border(4.dp, NavX.surface, CircleShape)
                .clickable(interactionSource = fabSource, indication = androidx.compose.material3.ripple()) { onRecenter() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.MyLocation, "recenter", tint = Color.White, modifier = Modifier.size(28.dp))
        }
    }
}

// one icon+label item inside the pill nav
@Composable
private fun PillNavItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    Column(
        modifier
            .pressScale(source = src)
            .clip(RoundedCornerShape(22.dp))
            .background(if (selected) NavX.accentSoft else Color.Transparent)
            .clickable(interactionSource = src, indication = androidx.compose.material3.ripple()) { onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = if (selected) NavX.accentLight else NavX.muted, modifier = Modifier.size(23.dp))
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            color = if (selected) NavX.accentLight else NavX.muted,
            fontFamily = Syne,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
        )
    }
}

// --- consolidated friend popup card ---
// dark rounded card that slides up from near the pill nav; shows ghost-mode + direction button.
// the scrim is rendered separately in HomeScreen so this is a clean single-root composable.
@Composable
fun FriendPopup(
    friend: FriendState,
    onDismiss: () -> Unit,
    onSetPrivacyMode: (String) -> Unit,
    onDirection: () -> Unit,
    onUnfriend: () -> Unit = {},
) {
    // segment binds to myPrecision — the CALLER's outbound toward this friend
    // (not friend.precision, which is the friend's pin / what they share with the caller)
    val segmentValue = when (friend.myPrecision) {
        Precision.APPROXIMATE -> "blurred"
        Precision.FROZEN -> "frozen"
        Precision.HIDDEN -> "hidden"
        else -> "precise"
    }

    // card sits at the bottom of its parent, with a clear gap above the raised recenter FAB
    // (124dp bottom padding — the FAB tip reaches ~100dp above the nav bar, so this leaves air)
    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, bottom = 124.dp)
            .shadow(24.dp, RoundedCornerShape(24.dp))
            .clip(RoundedCornerShape(24.dp))
            .background(NavX.surface)
            .border(1.dp, NavX.border, RoundedCornerShape(24.dp))
            .clickable(enabled = false) {}   // absorbs taps — don't fall through to map
            .padding(20.dp),
    ) {
        // header: avatar + name/status + dismiss X
        Row(verticalAlignment = Alignment.CenterVertically) {
            NavXAvatar(initials = friend.initials, size = 48)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(friend.name, color = NavX.text, fontFamily = Syne, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                // status line: transport · distance · privacy mode
                val transportStr = transportLabel(friend.transport)
                val distStr = distanceLabel(friend)
                val privStr = privacyLabel(friend.precision)
                Text(
                    "$transportStr · $distStr · $privStr",
                    color = NavX.muted,
                    fontFamily = DMSans,
                    fontSize = 12.5.sp,
                )
            }
            // X dismiss button
            Box(
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(NavX.card)
                    .clickable { onDismiss() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, "close", tint = NavX.muted, modifier = Modifier.size(16.dp))
            }
        }

        Spacer(Modifier.height(18.dp))

        // ghost mode section — controls what THIS FRIEND sees of the caller's location
        Text(
            "GHOST MODE",
            color = NavX.muted,
            fontFamily = Syne,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            letterSpacing = 1.sp,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            "What ${friend.name} can see of your location",
            color = NavX.muted.copy(alpha = 0.7f),
            fontFamily = DMSans,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(8.dp))
        SegmentedControl(selected = segmentValue, onSelect = onSetPrivacyMode)

        Spacer(Modifier.height(18.dp))

        // direction button — disabled if the friend has no location (hidden or null coords)
        val hasLocation = friend.renderLat != null && friend.renderLng != null && friend.precision != Precision.HIDDEN
        PrimaryButton(
            text = "Get Directions",
            onClick = onDirection,
            enabled = hasLocation,
            leadingIcon = Icons.Rounded.Directions,
        )

        Spacer(Modifier.height(12.dp))

        // remove friend (UC-A8 Unfriend) — subtle danger-tinted text button
        Text(
            "Remove friend",
            color = NavX.danger,
            fontFamily = DMSans,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .clip(RoundedCornerShape(10.dp))
                .clickable { onUnfriend() }
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

// off-grid warning banner — danger tinted with icon + friend name + reason
@Composable
private fun OffGridBanner(alert: AlertState) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(NavX.danger.copy(alpha = 0.16f))
            .border(1.dp, NavX.danger.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.WarningAmber, null, tint = NavX.danger, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            "${alert.friendName} · ${reasonLabel(alert.reason)}",
            color = NavX.text,
            fontFamily = DMSans,
            fontSize = 13.sp,
        )
    }
}

// ---- private label helpers ----

private fun transportLabel(t: KTransportMode): String = when (t) {
    KTransportMode.WALK -> "Walking"
    KTransportMode.BIKE -> "Cycling"
    KTransportMode.CAR -> "Driving"
    KTransportMode.SHIP -> "Boat"
    KTransportMode.UNKNOWN -> "—"
}

// prefix "~" unless exact; "hidden" when no distance data
private fun distanceLabel(f: FriendState): String {
    val d = f.distanceMeters ?: return "hidden"
    val prefix = if (f.precision == Precision.EXACT) "" else "~"
    return if (d >= 1000) "$prefix${"%.1f".format(d / 1000.0)} km" else "$prefix${d} m"
}

private fun privacyLabel(p: Precision): String = when (p) {
    Precision.EXACT -> "precise"
    Precision.APPROXIMATE -> "blurred"
    Precision.FROZEN -> "frozen"
    Precision.LAST_KNOWN -> "last known"
    Precision.HIDDEN -> "hidden"
}

private fun reasonLabel(r: OffTheGridReason): String = when (r) {
    OffTheGridReason.BATTERY_DEAD -> "phone battery died"
    OffTheGridReason.SIGNAL_LOST -> "lost signal"
    OffTheGridReason.NO_RECENT_UPDATE -> "no recent update"
}
