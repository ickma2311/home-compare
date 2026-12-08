package com.ickma.homecompare.platform

import android.app.Application
import com.ickma.homecompare.data.HomeRepository
import com.ickma.homecompare.io.VisitReminders
import com.ickma.homecompare.mainApp
import com.pico.spatial.ui.foundation.dsl.launch

class HomeCompareApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        HomeRepository.onVisitChanged = { ctx, home -> VisitReminders.sync(ctx, home) }
        HomeRepository.onHomeDeleted = { ctx, id -> VisitReminders.cancel(ctx, id) }
        HomeRepository.init(this)
        VisitReminders.ensureChannel(this)
        launch(::mainApp)
    }
}
