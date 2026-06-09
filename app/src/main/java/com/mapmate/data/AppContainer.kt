package com.mapmate.data

import android.content.Context
import com.mapmate.data.remote.MapMateRepository
import com.mapmate.location.MapMateSyncCoordinator

// single place that builds the real-mode dependencies, held by MapMateApplication.
class AppContainer(context: Context) {
    private val app = context.applicationContext
    val repository: MapMateRepository by lazy { MapMateRepository(app) }
    val syncCoordinator: MapMateSyncCoordinator by lazy { MapMateSyncCoordinator(app, repository) }
}
