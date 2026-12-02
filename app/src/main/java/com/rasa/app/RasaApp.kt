package com.rasa.app

import android.app.Application
import com.rasa.app.data.AppContainer

class RasaApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
