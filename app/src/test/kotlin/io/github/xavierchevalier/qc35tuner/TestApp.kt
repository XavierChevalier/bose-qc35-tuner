package io.github.xavierchevalier.qc35tuner

/** The app without Bluetooth: components created by Android get fakes. */
class TestApp : TunerApp() {
    val directory = FakeDirectory()
    val memory = FakeMemory()
    val link = FakeLink()
    var widgetRedraws = 0

    override val container = AppContainer(directory, memory, link, onStateChanged = { widgetRedraws++ })
}
