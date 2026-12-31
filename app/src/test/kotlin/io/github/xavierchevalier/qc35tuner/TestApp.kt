package io.github.xavierchevalier.qc35tuner

import io.github.xavierchevalier.qc35tuner.headphones.NoiseState
import java.util.concurrent.CopyOnWriteArrayList

/** The app without Bluetooth: components created by Android get fakes. */
class TestApp : TunerApp() {
    val directory = FakeDirectory()
    val memory = FakeMemory()
    val link = FakeLink()
    val widgetSettings = FakeWidgetSettings()

    /** What the widget was asked to show, the latest last. */
    val drawings = CopyOnWriteArrayList<NoiseState>()

    override val container =
        AppContainer(directory, memory, widgetSettings, link, onStateChanged = { state -> drawings += state })
}
