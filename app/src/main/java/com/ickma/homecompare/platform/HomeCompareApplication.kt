package com.ickma.homecompare.platform

import android.app.Application
import com.ickma.homecompare.data.HomeRepository
import com.ickma.homecompare.io.PanoramaImporter
import com.ickma.homecompare.io.VisitReminders
import com.ickma.homecompare.mainApp
import com.pico.spatial.ui.foundation.dsl.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch as launchJob

class HomeCompareApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        HomeRepository.onVisitChanged = { ctx, home -> VisitReminders.sync(ctx, home) }
        HomeRepository.onHomeDeleted = { ctx, id -> VisitReminders.cancel(ctx, id) }
        HomeRepository.init(this)
        VisitReminders.ensureChannel(this)
        // Alarms are lost after a force stop or a restart. Set them again at each start.
        val ctx = applicationContext
        HomeRepository.appScope.launchJob { VisitReminders.syncAll(ctx) }
        HomeRepository.appScope.launchJob(Dispatchers.IO) { PanoramaImporter.deleteOldTempFiles(ctx) }
        launch(::mainApp)
    }
}
