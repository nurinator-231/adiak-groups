package az.adiak.teammaker.mobile

import android.app.Application
import android.content.Context
import az.adiak.teammaker.mobile.data.AppContainer

class AdiakApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

val Context.container: AppContainer
    get() = (applicationContext as AdiakApp).container
