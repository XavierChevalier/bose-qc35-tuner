package io.github.xavierchevalier.qc35tuner

import android.app.Application
import android.content.Context

open class TunerApp : Application() {
    open val container: AppContainer by lazy { AppContainer.forDevice(this) }
}

/** For components that Android creates itself: activity, widget, worker, receiver. */
val Context.container: AppContainer get() = (applicationContext as TunerApp).container
