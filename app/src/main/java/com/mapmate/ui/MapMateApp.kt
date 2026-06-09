package com.mapmate.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mapmate.BuildConfig
import com.mapmate.demo.DemoState
import com.mapmate.demo.FriendState
import com.mapmate.privacy.Precision
import com.mapmate.telemetry.KTransportMode
import com.mapmate.ui.auth.LoginScreen
import com.mapmate.ui.auth.OtpScreen
import com.mapmate.ui.auth.ProfileSetupScreen
import com.mapmate.ui.auth.SplashScreen
import com.mapmate.ui.home.FloatingPillNav
import com.mapmate.ui.home.HomeScreen
import com.mapmate.ui.navigate.NavigateScreen
import com.mapmate.ui.notifications.NotificationsScreen
import com.mapmate.ui.profile.EditProfileScreen
import com.mapmate.ui.profile.ProfileScreen
import com.mapmate.ui.profile.SettingsScreen
import com.mapmate.ui.search.SearchScreen
import com.mapmate.ui.social.AddFriendScreen
import com.mapmate.ui.social.FriendsScreen
import com.mapmate.ui.theme.NavX


// top-level shell -> owns the one viewmodel, routes auth -> main tabs + overlay screens
@Composable
fun MapMateApp(vm: MapMateViewModel = viewModel()) {
    val loggedIn by vm.loggedIn.collectAsState()
    val needsSetup by vm.needsProfileSetup.collectAsState()
    val state by vm.state.collectAsState()
    val myProfile by vm.myProfile.collectAsState()
    when {
        !loggedIn -> AuthFlow(vm = vm)
        needsSetup -> ProfileSetupScreen(onSave = { name, uname, phone ->
            vm.finishProfileSetup(name, uname, phone)
        })
        else -> MainShell(state, vm, myProfile)
    }
}

// splash -> login -> otp -> in
@Composable
private fun AuthFlow(vm: MapMateViewModel) {
    var step by remember { mutableStateOf(0) }
    var email by remember { mutableStateOf("") }
    var authBusy by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    // which mode the login screen opens in: "Get Started" -> create account, "Sign in" -> sign in
    var signUpStart by remember { mutableStateOf(false) }
    val debugCode by vm.otpDebugCode.collectAsState()
    when (step) {
        0 -> SplashScreen(
            onGetStarted = { signUpStart = true; authError = null; step = 1 },
            onSignIn = { signUpStart = false; authError = null; step = 1 },
        )
        1 -> LoginScreen(
            initialSignUp = signUpStart,
            isLoading = authBusy,
            errorMessage = authError,
            onSubmit = { typed ->
                if (BuildConfig.DEMO_MODE) {
                    vm.login()
                } else {
                    val normalizedEmail = typed.trim()
                    authBusy = true
                    authError = null
                    email = normalizedEmail
                    vm.requestOtp(normalizedEmail) { ok, message ->
                        authBusy = false
                        if (ok) {
                            step = 2
                        } else {
                            authError = message ?: "Could not send the verification code."
                        }
                    }
                }
            },
        )
        else -> OtpScreen(
            email = email,
            debugCode = debugCode,
            isLoading = authBusy,
            errorMessage = authError,
            onVerify = { code ->
                if (BuildConfig.DEMO_MODE) {
                    vm.login()
                } else {
                    authBusy = true
                    authError = null
                    vm.verifyOtp(email, code) { ok, message ->
                        authBusy = false
                        if (!ok) {
                            authError = message ?: "Verification failed. Request a new code and try again."
                        }
                    }
                }
            },
            onBack = { authError = null; step = 1 },
            onResend = {
                authBusy = true
                authError = null
                vm.requestOtp(email) { ok, message ->
                    authBusy = false
                    if (!ok) {
                        authError = message ?: "Could not resend the verification code."
                    }
                }
            },
        )
    }
}

// full-screen pushes layered over the tab content
private enum class Overlay { None, Search, Navigate, AddFriend, Settings, Notifications, EditProfile }

@Composable
private fun MainShell(state: DemoState, vm: MapMateViewModel, myProfile: com.mapmate.data.remote.MyProfile?) {
    var tab by remember { mutableStateOf(0) }             // 0=map, 1=friends, 2=profile
    var overlay by remember { mutableStateOf(Overlay.None) }
    var selectedFriendId by remember { mutableStateOf<String?>(null) }
    var navTo by remember { mutableStateOf<Pair<String, String>?>(null) }
    val settings by vm.settings.collectAsState()
    val routePoints by vm.routePoints.collectAsState()
    val routeInfo by vm.routeInfo.collectAsState()
    val routeLatLng by vm.routeLatLng.collectAsState()
    val selfLatLng by com.mapmate.location.SelfLocationState.location.collectAsState()
    val selfMotionStatus by vm.selfMotionStatus.collectAsState()
    val selfGpsLost by vm.selfGpsLost.collectAsState()
    val recenterTick by vm.recenterTick.collectAsState()
    val locationLabel by vm.locationLabel.collectAsState()
    val selfInitials = profileInitials(myProfile)

    // overlays take over the whole screen; system back closes them
    if (overlay != Overlay.None) {
        BackHandler { overlay = Overlay.None }
        when (overlay) {
            Overlay.Search -> {
                LaunchedEffect(Unit) { vm.loadVisitedPlaces() }
                SearchScreen(onBack = { overlay = Overlay.None }, onPick = { overlay = Overlay.Navigate }, vm = vm)
            }
            Overlay.Navigate -> NavigateScreen(
                destinationName = navTo?.first ?: "Destination",
                distanceText = navTo?.second.orEmpty(),
                routePoints = routePoints,
                routeInfo = routeInfo,
                routeLatLng = routeLatLng,
                selfLatLng = selfLatLng,
                selfInitials = selfInitials,
                selfBatteryPercent = state.self.batteryPercent,
                onEndTrip = { overlay = Overlay.None; navTo = null; vm.clearRoute() },
            )
            Overlay.AddFriend -> AddFriendScreen(onBack = { overlay = Overlay.None }, vm = vm)
            Overlay.Settings -> SettingsScreen(
                state = state,
                settings = settings,
                onSetPrivacy = vm::setFriendPrivacyMode,
                onSimulateDying = vm::simulatePhoneDying,
                onToggle = vm::toggleSetting,
                onSetLocationMode = vm::setLocationMode,
                onLogout = { overlay = Overlay.None; vm.logout() },
                onBack = { overlay = Overlay.None },
                myProfile = myProfile,
            )
            Overlay.Notifications -> NotificationsScreen(onBack = { overlay = Overlay.None }, vm = vm)
            Overlay.EditProfile -> EditProfileScreen(
                myProfile = myProfile,
                onSave = { name, uname, bio, phone ->
                    vm.updateMyProfile(name, uname, bio, phone)
                    overlay = Overlay.None
                },
                onBack = { overlay = Overlay.None },
            )
            Overlay.None -> {}
        }
        return
    }

    // back on a non-map tab returns to map; back on map goes through the normal system back
    BackHandler(enabled = tab != 0) { tab = 0 }

    Box(Modifier.fillMaxSize().background(NavX.bg)) {
        when (tab) {
            0 -> HomeScreen(
                state = state,
                myProfile = myProfile,
                onFriendClick = { f -> selectedFriendId = f.id },
                onAddFriendClick = { overlay = Overlay.AddFriend },
                onNavigateToProfile = { tab = 2 },
                onTabSelect = { tab = it },
                onRecenter = { vm.recenterOnMe() },
                currentTab = tab,
                routeLatLng = routeLatLng,
                routeInfo = routeInfo,
                onClearRoute = { vm.clearRoute() },
                selfLatLng = selfLatLng,
                selfMotionStatus = selfMotionStatus,
                selfGpsLost = selfGpsLost,
                recenterTick = recenterTick,
                locationLabel = locationLabel,
                selectedFriendId = selectedFriendId,
                onDismissFriendPopup = { selectedFriendId = null },
                onSetFriendPrivacyMode = { id, mode -> vm.setFriendPrivacyMode(id, mode) },
                onStartNavigation = { lat, lng, name ->
                    // route draws on the home map (no NavigateScreen overlay for friend-direction flow)
                    vm.startNavigation(lat, lng, label = name)
                },
                onUnfriendFriend = { id -> vm.unfriendFriend(id) },
                modifier = Modifier.fillMaxSize(),
            )
            1 -> {
                // friends tab — full screen; floating pill nav still visible on top via the Box below
                Box(Modifier.fillMaxSize()) {
                    FriendsScreen(
                        state = state,
                        onFriendClick = { f ->
                            // tap on a friend row: store the id + switch to map tab where the popup shows
                            selectedFriendId = f.id
                            tab = 0
                        },
                        onFriendGo = { f ->
                            // "Go" from friends list: kick off navigation + switch to map to see the route
                            val lat = f.renderLat
                            val lng = f.renderLng
                            if (lat != null && lng != null) vm.startNavigation(lat, lng, label = f.name)
                            tab = 0
                        },
                        onAddFriendClick = { overlay = Overlay.AddFriend },
                        onViewMap = { tab = 0 },
                    )
                    // pill nav floats above the friends list too
                    FloatingPillNav(
                        currentTab = tab,
                        onTabSelect = { tab = it },
                        onRecenter = { vm.recenterOnMe(); tab = 0 },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 20.dp),
                    )
                }
            }
            else -> {
                // profile tab — refresh each time it becomes active
                LaunchedEffect(Unit) { vm.loadMyProfile() }
                Box(Modifier.fillMaxSize()) {
                    ProfileScreen(
                        state = state,
                        onOpenSettings = { overlay = Overlay.Settings },
                        onBack = { tab = 0 },   // back arrow -> return to map tab
                        onOpenNotifications = { overlay = Overlay.Notifications },
                        onEditProfile = { overlay = Overlay.EditProfile },
                        myProfile = myProfile,
                    )
                    // pill nav floats above profile too so the user can always get back
                    FloatingPillNav(
                        currentTab = tab,
                        onTabSelect = { tab = it },
                        onRecenter = { vm.recenterOnMe(); tab = 0 },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 20.dp),
                    )
                }
            }
        }
    }
}

// small label helpers shared across the shell (friend popup in HomeScreen has its own)
private fun distanceLabel(f: FriendState): String {
    val d = f.distanceMeters ?: return "hidden"
    val prefix = if (f.precision == Precision.EXACT) "" else "~"
    return if (d >= 1000) "$prefix${"%.1f".format(d / 1000.0)} km" else "$prefix$d m"
}

private fun precisionToSegment(p: Precision): String = when (p) {
    Precision.APPROXIMATE -> "blurred"
    Precision.FROZEN -> "frozen"
    Precision.HIDDEN -> "hidden"
    else -> "precise"
}

private fun profileInitials(profile: com.mapmate.data.remote.MyProfile?): String {
    val displayName = profile?.displayName?.takeIf { it.isNotBlank() } ?: "Me"
    return displayName
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifBlank { "ME" }
}
