package com.mapmate

import android.app.Application
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.storage.FirebaseStorage

// app entry point. when USE_EMULATOR is on (debug / demo), every firebase sdk is pointed at the
// local emulator suite running on the host (10.0.2.2 from inside the android emulator). this must
// happen before anything touches firebase, so we do it here in onCreate, once.
class MapMateApplication : Application() {

    val container by lazy { com.mapmate.data.AppContainer(this) }

    override fun onCreate() {
        super.onCreate()

        // osmdroid needs the user agent set before any MapView is created so tile servers don't
        // reject our requests. also point tile cache into the app's cache dir so it's auto-cleaned.
        org.osmdroid.config.Configuration.getInstance().apply {
            userAgentValue = packageName
            osmdroidBasePath = java.io.File(cacheDir, "osmdroid")
            osmdroidTileCache = java.io.File(cacheDir, "osmdroid/tiles")
        }

        if (BuildConfig.USE_EMULATOR) {
            val host = BuildConfig.EMULATOR_HOST

            // auth + firestore + storage use the default firebase app; functions is region-pinned
            // to match MapMateRepository (getInstance("asia-southeast1")) and the deployed region.
            FirebaseAuth.getInstance().useEmulator(host, 9099)
            FirebaseDatabase.getInstance().useEmulator(host, 9000)
            FirebaseFirestore.getInstance().useEmulator(host, 8080)
            FirebaseFunctions.getInstance("asia-southeast1").useEmulator(host, 5001)
            FirebaseStorage.getInstance().useEmulator(host, 9199)
        }
    }
}
