package com.mapmate.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView

// non-interactive osm map used as a decorative hero behind the auth screens.
// shows the SAME real (light) map the rest of the app uses, centered on HUST, so the
// onboarding/login looks consistent with the in-app map instead of the old mismatched
// dark stylized canvas. callers layer a dark gradient scrim on top for text legibility.
@Composable
fun StaticMapHero(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current

    val mapView = remember(ctx) {
        MapView(ctx).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            // purely decorative — no panning/zooming, and swallow touches so it never
            // intercepts gestures meant for the auth UI layered above it.
            setMultiTouchControls(false)
            isClickable = false
            setOnTouchListener { _, _ -> true }
            controller.setZoom(15.0)
            controller.setCenter(GeoPoint(21.0045, 105.8430))  // HUST, Hanoi
            setUseDataConnection(true)
        }
    }

    // same lifecycle hookup as OsmMap so tile loading starts/stops cleanly
    DisposableEffect(mapView) {
        mapView.onResume()
        onDispose {
            mapView.onPause()
            mapView.onDetach()
        }
    }

    // clipToBounds: osmdroid's MapView can paint tiles past its layout box — clip so it
    // never bleeds below the hero into the form/panel below it.
    AndroidView(factory = { mapView }, modifier = modifier.clipToBounds())
}
