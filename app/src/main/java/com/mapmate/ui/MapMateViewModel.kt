package com.mapmate.ui

import android.app.Application
import android.location.Geocoder
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.mapmate.BuildConfig
import com.mapmate.MapMateApplication
import com.mapmate.data.remote.MapMateRepository
import com.mapmate.data.remote.MyProfile
import com.mapmate.data.remote.NotificationItem
import com.mapmate.data.remote.PrivacyMode as RemotePrivacy
import com.mapmate.data.remote.UserSearchResult
import com.mapmate.data.remote.VisitedPlace
import com.mapmate.location.SelfLocationState
import com.mapmate.demo.AppSettings
import com.mapmate.demo.DemoData
import com.mapmate.demo.DemoState
import com.mapmate.demo.MapMateEngine
import com.mapmate.demo.SelfState
import com.mapmate.device.BatteryLevel
import com.mapmate.device.LocationSharingMode
import com.mapmate.privacy.PrivacyMode
import com.mapmate.telemetry.KMotionStatus
import com.mapmate.telemetry.KTransportMode
import com.mapmate.ui.PolylineDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// drives the whole app. real mode (DEMO_MODE=false) -> MapMateRepository + firebase auth + live feed.
// demo mode -> the seeded MapMateEngine (kept as a fallback / offline test path).
class MapMateViewModel(app: Application) : AndroidViewModel(app) {

    private val realMode = !BuildConfig.DEMO_MODE
    private val repository: MapMateRepository = (app as MapMateApplication).container.repository
    private val auth = FirebaseAuth.getInstance()
    private val engine = MapMateEngine()

    private val _state = MutableStateFlow(emptyState())
    val state: StateFlow<DemoState> = _state.asStateFlow()

    private val _loggedIn = MutableStateFlow(realMode && auth.currentUser != null)
    val loggedIn: StateFlow<Boolean> = _loggedIn.asStateFlow()

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    // dev: requestEmailOtp returns the code (no email provider in the emulator) -> surfaced to the UI
    private val _otpDebugCode = MutableStateFlow<String?>(null)
    val otpDebugCode: StateFlow<String?> = _otpDebugCode.asStateFlow()

    // --- notifications ---
    private val _notifications = MutableStateFlow<List<NotificationItem>>(emptyList())
    val notifications: StateFlow<List<NotificationItem>> = _notifications.asStateFlow()

    // --- user search results ---
    private val _searchResults = MutableStateFlow<List<UserSearchResult>>(emptyList())
    val searchResults: StateFlow<List<UserSearchResult>> = _searchResults.asStateFlow()

    // uids we've already sent a friend request to (so the ui can show "Sent" state)
    private val _sentRequests = MutableStateFlow<Set<String>>(emptySet())
    val sentRequests: StateFlow<Set<String>> = _sentRequests.asStateFlow()

    // UR-T7/UC-T5: visited places from the cloud function (real mode) or demo fallback
    private val _visitedPlaces = MutableStateFlow<List<VisitedPlace>>(emptyList())
    val visitedPlaces: StateFlow<List<VisitedPlace>> = _visitedPlaces.asStateFlow()

    // motion status of this device (STILL/WALKING/MOVING) — derived from last GPS fix speed
    private val _selfMotionStatus = MutableStateFlow(KMotionStatus.STILL)
    val selfMotionStatus: StateFlow<KMotionStatus> = _selfMotionStatus.asStateFlow()

    // UC-T4: true when no GPS fix has arrived for > 60s
    private val _selfGpsLost = MutableStateFlow(false)
    val selfGpsLost: StateFlow<Boolean> = _selfGpsLost.asStateFlow()

    // bump this int to tell OsmMap to animate the camera back to the user's location
    private val _recenterTick = MutableStateFlow(0)
    val recenterTick: StateFlow<Int> = _recenterTick.asStateFlow()

    // human-readable place name for the home header ("Hanoi", "HUST", …)
    // resolved once after first gps fix via Geocoder; falls back to "Hanoi"
    private val _locationLabel = MutableStateFlow("Hanoi")
    val locationLabel: StateFlow<String> = _locationLabel.asStateFlow()

    // caller's own profile loaded from getMyProfile; null until the first successful fetch
    private val _myProfile = MutableStateFlow<MyProfile?>(null)
    val myProfile: StateFlow<MyProfile?> = _myProfile.asStateFlow()

    // true when the user is logged in but has no username yet (new signup path)
    private val _needsProfileSetup = MutableStateFlow(false)
    val needsProfileSetup: StateFlow<Boolean> = _needsProfileSetup.asStateFlow()

    // normalized (0..1) canvas points for the active route; null = no route loaded
    private val _route = MutableStateFlow<List<Pair<Float, Float>>?>(null)
    val routePoints: StateFlow<List<Pair<Float, Float>>?> = _route.asStateFlow()

    // raw (lat, lng) pairs for the osm map overlay; same decode as _route but NOT normalized
    private val _routeLatLng = MutableStateFlow<List<Pair<Double, Double>>?>(null)
    val routeLatLng: StateFlow<List<Pair<Double, Double>>?> = _routeLatLng.asStateFlow()

    // human-readable "X.X km · N min" string, empty until a route loads
    private val _routeInfo = MutableStateFlow("")
    val routeInfo: StateFlow<String> = _routeInfo.asStateFlow()

    init {
        if (realMode) {
            auth.addAuthStateListener { fa ->
                val wasLoggedIn = _loggedIn.value
                _loggedIn.value = fa.currentUser != null
                // load profile whenever auth state transitions to logged-in
                if (!wasLoggedIn && fa.currentUser != null) {
                    viewModelScope.launch { loadMyProfile() }
                }
            }
            // also load profile if already logged in at startup
            if (auth.currentUser != null) {
                viewModelScope.launch { loadMyProfile() }
            }
            viewModelScope.launch {
                while (isActive) {
                    if (_loggedIn.value) refreshFeed()
                    delay(3000L)
                }
            }
            // poll the shared state holder so motion/gps-lost flow into the ui every 3s
            viewModelScope.launch {
                while (isActive) {
                    _selfMotionStatus.value = SelfLocationState.motionStatus
                    _selfGpsLost.value = SelfLocationState.gpsLost
                    delay(3000L)
                }
            }
        } else {
            _state.value = engine.tick()
            viewModelScope.launch {
                while (isActive) { delay(1500L); _state.value = engine.tick() }
            }
        }
        // kick off one geocode resolve once we have a location fix (or immediately if already set)
        viewModelScope.launch {
            SelfLocationState.location.collect { coords ->
                if (coords != null && _locationLabel.value == "Hanoi") {
                    resolveLocationLabel(coords.first, coords.second)
                }
            }
        }
    }

    // fire this when the center-FAB is tapped; OsmMap reacts to the tick changing
    fun recenterOnMe() { _recenterTick.value++ }

    // reverse-geocode lat/lng to a locality name on IO thread; falls back to "Hanoi" on failure
    private suspend fun resolveLocationLabel(lat: Double, lng: Double) {
        try {
            val geocoder = Geocoder(getApplication())
            val result = withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(lat, lng, 1)
            }
            val name = result?.firstOrNull()?.let { addr ->
                addr.locality ?: addr.subAdminArea ?: addr.adminArea
            }
            if (!name.isNullOrBlank()) _locationLabel.value = name
            // else stays "Hanoi" — emulator Geocoder returns null, that's fine
        } catch (_: Exception) {
            // geocoder can fail on emulator; just keep the fallback
        }
    }

    fun requestOtp(email: String, onResult: (Boolean, String?) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            repository.requestEmailOtp(email).fold(
                onSuccess = { debug -> _otpDebugCode.value = debug; onResult(true, debug) },
                onFailure = { onResult(false, it.message) },
            )
        }
    }

    fun verifyOtp(email: String, code: String, onResult: (Boolean, String?) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            repository.verifyEmailOtp(email, code).fold(
                onSuccess = {
                    _otpDebugCode.value = null
                    _loggedIn.value = auth.currentUser != null
                    loadMyProfile()
                    onResult(true, null)
                },
                onFailure = { onResult(false, it.message) },
            )
        }
    }

    // fetch a driving route from the backend, decode the polyline, and store normalized canvas points.
    // label is the destination/friend name used to populate the visited-places list (optional).
    fun startNavigation(destLat: Double, destLng: Double, label: String? = null) {
        viewModelScope.launch {
            // use device location if known, fall back to map center (HCMC)
            val origin = SelfLocationState.location.value
            val originLat = origin?.first ?: 10.7769
            val originLng = origin?.second ?: 106.7009

            repository.requestRoute(originLat, originLng, destLat, destLng).onSuccess { result ->
                val route = result.routes.firstOrNull() ?: return@onSuccess
                // decode the google-encoded polyline and normalize each point onto the 0..1 canvas
                val decoded = PolylineDecoder.decode(route.polyline)
                _route.value = decoded.map { (lat, lng) -> RealModeMapper.normalize(lat, lng) }
                // also store the raw lat/lng pairs so the osm map can place the route on real tiles
                _routeLatLng.value = decoded

                // format distance and duration for the navigate screen
                val distStr = if (route.distanceMeters >= 1000)
                    "${"%.1f".format(route.distanceMeters / 1000.0)} km"
                else
                    "${route.distanceMeters.toInt()} m"
                val minStr = "${(route.durationSeconds / 60).toInt()} min"
                _routeInfo.value = "$minStr · $distStr"

                // UR-T7 record: log this destination so it appears in the visited-places list
                repository.recordVisitedPlace(destLat, destLng, label = label, placeType = null)
            }
        }
    }

    // clear the active route on end trip (clears both the normalized canvas points and the raw lat/lng)
    fun clearRoute() {
        _route.value = null
        _routeLatLng.value = null
        _routeInfo.value = ""
    }

    fun login() { _loggedIn.value = true }            // demo fallback
    fun logout() { if (realMode) auth.signOut() else _loggedIn.value = false }

    private suspend fun refreshFeed() {
        // pass the device's current coords so the server can compute per-friend distances + nearby
        val self = SelfLocationState.location.value
        repository.getHomeMapFeed(self?.first, self?.second).onSuccess { feed ->
            val nearby = feed.nearbyFriendIds.toSet()
            _state.value = DemoState(
                self = selfState(),
                friends = feed.friends.map { RealModeMapper.friendState(it, nearby) },
                alerts = emptyList(),
                nearbyCount = feed.friends.count { it.uid in nearby },
            )
        }
    }

    fun friendIds(): List<String> = if (realMode) _state.value.friends.map { it.id } else engine.friendIds()

    fun setFriendPrivacy(friendId: String, mode: PrivacyMode) {
        if (realMode) return
        engine.setPrivacy(friendId, mode)
        _state.value = engine.tick(0L)
    }

    fun setFriendPrivacyMode(friendId: String, mode: String) {
        if (realMode) {
            // ghost-mode: call updateFriendPrivacy — writes callerUid→friendUid edge so the friend
            // sees the chosen precision of the caller's location. the caller's own pin is unchanged
            // (the effect is visible on the friend's device). on next feed refresh myPrivacyMode
            // reflects the new value so the segment stays in the correct position.
            viewModelScope.launch {
                val remote = RemotePrivacy.values().firstOrNull { it.wireValue == mode }
                    ?: RemotePrivacy.Precise
                repository.updateFriendPrivacy(friendId, remote)
                refreshFeed()
            }
        } else {
            val pm: PrivacyMode = when (mode) {
                "blurred" -> PrivacyMode.Blurred(500)
                "frozen" -> PrivacyMode.Frozen(com.mapmate.device.Coordinates(0.0, 0.0), java.time.Instant.EPOCH)
                else -> PrivacyMode.Precise
            }
            setFriendPrivacy(friendId, pm)
        }
    }

    fun simulatePhoneDying(friendId: String) {
        if (realMode) return
        engine.simulatePhoneDying(friendId)
        _state.value = engine.tick(0L)
    }

    fun toggleSetting(key: String, value: Boolean) {
        _settings.value = when (key) {
            "offgrid" -> { if (!realMode) engine.setAlertsEnabled(value); _settings.value.copy(offGridAlerts = value) }
            "share" -> { if (!realMode) engine.setShareLocation(value); _settings.value.copy(shareLocation = value) }
            "notifications" -> _settings.value.copy(notifications = value)
            "voice" -> _settings.value.copy(voiceGuidance = value)
            "dark" -> _settings.value.copy(darkMode = value)
            // SRS-DI-007: propagate battery sharing preference to the sync coordinator gate
            "battery" -> { SelfLocationState.batterySharingEnabled = value; _settings.value.copy(batterySharing = value) }
            else -> _settings.value
        }
        if (!realMode) _state.value = engine.tick(0L)
    }

    fun setLocationMode(mode: LocationSharingMode) {
        _settings.value = _settings.value.copy(locationMode = mode)
    }

    // UR-T7/UC-T5: load the user's visited places (top 10, real mode only).
    // demo mode falls back to an empty list — SearchScreen uses DemoData.recentPlaces instead.
    fun loadVisitedPlaces() {
        if (!realMode) return
        viewModelScope.launch {
            repository.getVisitedPlaces(10).onSuccess { places ->
                _visitedPlaces.value = places
            }
        }
    }

    // fetch the caller's own profile and update the needsProfileSetup gate
    fun loadMyProfile() {
        if (!realMode) return
        viewModelScope.launch {
            repository.getMyProfile().onSuccess { profile ->
                _myProfile.value = profile
                // new user: username is blank -> show the setup screen instead of MainShell
                _needsProfileSetup.value = profile.username.isNullOrBlank()
            }
        }
    }

    // save display name / username / bio / phone from the edit-profile or setup screens
    fun updateMyProfile(displayName: String, username: String, bio: String, phone: String) {
        if (!realMode) return
        viewModelScope.launch {
            repository.updateProfile(
                displayName = displayName.trim().takeIf { it.isNotBlank() },
                username = username.trim().takeIf { it.isNotBlank() },
                bio = bio.trim().takeIf { it.isNotBlank() },
                phone = phone.trim().takeIf { it.isNotBlank() },
            ).onSuccess {
                // re-fetch so the UI reflects the saved values
                loadMyProfile()
            }
        }
    }

    // called from ProfileSetupScreen after the user saves; clears the setup gate
    fun finishProfileSetup(displayName: String, username: String, phone: String) {
        if (!realMode) return
        viewModelScope.launch {
            // createProfile for brand-new accounts (already handles username uniqueness check)
            repository.createProfile(displayName = displayName, username = username).onSuccess {
                // also write phone via updateProfile (createProfile doesn't take it yet)
                if (phone.isNotBlank()) {
                    repository.updateProfile(phone = phone.trim())
                }
                _needsProfileSetup.value = false
                loadMyProfile()
            }
        }
    }

    // load notifications from the cloud function; safe to call in demo mode (just no-ops)
    fun loadNotifications() {
        if (!realMode) return
        viewModelScope.launch {
            repository.getNotifications(50).onSuccess { items ->
                _notifications.value = items
            }
        }
    }

    // mark one notification read locally + refresh the list
    fun markRead(id: String) {
        if (!realMode) return
        viewModelScope.launch {
            repository.markNotificationRead(id)
            loadNotifications()
        }
    }

    // search users by query (real mode hits the cloud function, demo mode returns empty)
    fun searchUsers(q: String) {
        if (!realMode) { _searchResults.value = emptyList(); return }
        // backend requires a 2..24 char query — skip (and clear) anything shorter so we
        // don't fire doomed calls on the first keystroke
        if (q.trim().length < 2) { _searchResults.value = emptyList(); return }
        viewModelScope.launch {
            repository.searchUsers(q.trim()).onSuccess { results ->
                _searchResults.value = results
            }
        }
    }

    // send a friend request + mark the uid as sent so the ui flips to "Sent"
    fun sendFriendRequest(uid: String) {
        if (!realMode) return
        viewModelScope.launch {
            repository.sendFriendRequest(uid).onSuccess {
                _sentRequests.value = _sentRequests.value + uid
            }
        }
    }

    // accept an incoming request by the requester's uid (real) or by name/initials (demo fallback)
    fun acceptRequestUid(actorUid: String) {
        if (!realMode) return
        viewModelScope.launch {
            repository.acceptFriendRequest(actorUid)
            // remove from notifications list + refresh feed so the new friend appears
            _notifications.value = _notifications.value.filter { it.actorUid != actorUid }
            refreshFeed()
        }
    }

    // unfriend a friend by uid; in demo mode this is a no-op (engine has no remove path)
    fun unfriendFriend(uid: String) {
        if (!realMode) return
        viewModelScope.launch {
            repository.unfriend(uid)
            refreshFeed()
        }
    }

    // block a user by uid; in demo mode this is a no-op
    fun blockFriend(uid: String) {
        if (!realMode) return
        viewModelScope.launch {
            repository.blockUser(uid)
            refreshFeed()
        }
    }

    fun acceptRequest(name: String, initials: String) {
        if (realMode) return   // real accept uses acceptRequestUid(uid) path
        engine.addFriend(name, initials)
        _state.value = engine.tick(0L)
    }

    private fun selfState(): SelfState {
        // use the last battery reading from the service if available, otherwise assume 100%
        val batteryPct = SelfLocationState.lastBatteryPercent ?: 100
        val batteryLevel = if (batteryPct <= 15) BatteryLevel.LOW else BatteryLevel.NORMAL
        return SelfState(KTransportMode.UNKNOWN, batteryPct, batteryLevel, _settings.value.shareLocation)
    }

    private fun emptyState() = DemoState(
        self = SelfState(KTransportMode.WALK, 82, com.mapmate.device.BatteryStatus(82, false).level),
        friends = emptyList(),
        alerts = emptyList(),
        nearbyCount = 0,
    )
}
