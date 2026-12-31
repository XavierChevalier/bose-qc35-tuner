package io.github.xavierchevalier.qc35tuner.update

import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.FakeReleases
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UpdaterTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val next = Version(1, 1, 0)
    private val releases = FakeReleases().apply { latest = Release(next, "url", 1) }
    private val installed = mutableListOf<String>()
    private var now = 0L
    private val apk by lazy { File(folder.root, "app.apk") }
    private val updater by lazy { updaterOf(Version(1, 0, 0)) }

    private fun updaterOf(version: Version?) = Updater(version, releases, { installed += it.readText() }, apk) { now }

    @Test
    fun `offers a newer version, and waits for the user`() = runTest {
        updater.check()

        assertThat(updater.state.value).isEqualTo(UpdateState.Available(next))
        assertThat(releases.downloads).isEqualTo(0)
    }

    @Test
    fun `offers neither the same version nor an older one`() = runTest {
        listOf(next, Version(2, 0, 0)).forEach { version ->
            val updater = updaterOf(version)
            apk.writeText("previous update")

            updater.check()

            assertThat(updater.state.value).isEqualTo(UpdateState.None)
            assertThat(apk.exists()).isFalse()
        }
    }

    @Test
    fun `does not ask anything for an app that cannot be updated`() = runTest {
        updaterOf(null).check()

        assertThat(releases.checks).isEqualTo(0)
    }

    @Test
    fun `asks the server at most every six hours`() = runTest {
        releases.latest = null
        updater.check()
        now += 6 * 60 * 60 * 1000L - 1
        updater.check()
        assertThat(releases.checks).isEqualTo(1)

        now++
        updater.check()
        assertThat(releases.checks).isEqualTo(2)
    }

    @Test
    fun `asks again soon when there was no network`() = runTest {
        releases.isOnline = false
        updater.check()
        assertThat(updater.state.value).isEqualTo(UpdateState.None)

        releases.isOnline = true
        updater.check()
        assertThat(updater.state.value).isEqualTo(UpdateState.Available(next))
    }

    @Test
    fun `downloads once, then installs`() = runTest {
        updater.check()
        releases.onDownload = {
            assertThat(updater.state.value).isEqualTo(UpdateState.Downloading(next, 50))
            // An impatient user.
            updater.update()
        }

        updater.update()

        assertThat(updater.state.value).isEqualTo(UpdateState.Downloaded(next))
        assertThat(installed).containsExactly("1.1.0")
        assertThat(releases.downloads).isEqualTo(1)
    }

    @Test
    fun `installs again without downloading, unless Android cleaned the cache`() = runTest {
        updater.check()
        updater.update()

        updater.update()
        assertThat(releases.downloads).isEqualTo(1)

        apk.delete()
        updater.update()
        assertThat(releases.downloads).isEqualTo(2)
        assertThat(installed).hasSize(3)
    }

    @Test
    fun `never installs half a download`() = runTest {
        updater.check()
        releases.isOnline = false
        updater.update()

        assertThat(updater.state.value).isEqualTo(UpdateState.Available(next, hasFailed = true))
        assertThat(apk.exists()).isFalse()
        assertThat(installed).isEmpty()

        releases.isOnline = true
        updater.update()
        assertThat(installed).containsExactly("1.1.0")
    }
}
