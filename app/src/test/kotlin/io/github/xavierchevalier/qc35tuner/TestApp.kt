package io.github.xavierchevalier.qc35tuner

import io.github.xavierchevalier.qc35tuner.headphones.NoiseState
import io.github.xavierchevalier.qc35tuner.update.Updater
import io.github.xavierchevalier.qc35tuner.update.Version
import java.util.concurrent.CopyOnWriteArrayList

/** The app without Bluetooth: components created by Android get fakes. */
class TestApp : TunerApp() {
    val directory = FakeDirectory()
    val memory = FakeMemory()
    val link = FakeLink()
    val widgetSettings = FakeWidgetSettings()
    val releases = FakeReleases()

    /** The clock of the updates. */
    var now = 0L

    /** What Android was asked to install. */
    val installed = mutableListOf<String>()
    private val updater by lazy {
        Updater(Version(1, 0, 0), releases, { installed += it.readText() }, cacheDir.resolve("app.apk")) { now }
    }

    /** What the widget was asked to show, the latest last. */
    val drawings = CopyOnWriteArrayList<NoiseState>()

    override val container by lazy {
        AppContainer(directory, memory, widgetSettings, updater, link, onStateChanged = { state -> drawings += state })
    }
}
