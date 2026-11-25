package com.pico.theelectricfactory.vibelab.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.pico.theelectricfactory.vibelab.content.AppLanguage
import com.pico.theelectricfactory.vibelab.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLanguage.init(this)
        launch(::mainApp)
    }
}
