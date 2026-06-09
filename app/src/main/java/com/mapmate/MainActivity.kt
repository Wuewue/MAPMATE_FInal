package com.mapmate

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.mapmate.location.LocationSharingService
import com.mapmate.ui.MapMateApp
import com.mapmate.ui.MapMateViewModel
import com.mapmate.ui.theme.MapMateTheme
import kotlinx.coroutines.launch

// single entry point. builds the one vm, requests runtime permissions, then starts/stops the
// foreground location service based on login state.
class MainActivity : ComponentActivity() {

    private val vm: MapMateViewModel by viewModels()

    // launcher for the three permissions we need at runtime
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        // if fine location was just granted, start the service immediately if logged in
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true && vm.loggedIn.value) {
            LocationSharingService.start(this)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // request fine + coarse location; also POST_NOTIFICATIONS on api 33+
        val perms = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        permissionLauncher.launch(perms)

        // start / stop the foreground service whenever login state changes
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.loggedIn.collect { loggedIn ->
                    if (loggedIn && hasFineLocation()) {
                        LocationSharingService.start(this@MainActivity)
                    } else if (!loggedIn) {
                        LocationSharingService.stop(this@MainActivity)
                    }
                }
            }
        }

        setContent {
            MapMateTheme {
                // pass the activity's vm so the composable tree shares one instance
                MapMateApp(vm = vm)
            }
        }
    }

    // true if the fine location permission is currently granted
    private fun hasFineLocation(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
    }
}
