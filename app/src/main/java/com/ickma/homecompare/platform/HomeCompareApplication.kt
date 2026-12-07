package com.ickma.homecompare.platform

import android.app.Application
import com.ickma.homecompare.data.NotesStore
import com.ickma.homecompare.mainApp
import com.pico.spatial.ui.foundation.dsl.launch

class HomeCompareApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        NotesStore.init(this)
        launch(::mainApp)
    }
}
