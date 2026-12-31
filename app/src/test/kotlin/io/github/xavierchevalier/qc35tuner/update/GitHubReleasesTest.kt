package io.github.xavierchevalier.qc35tuner.update

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GitHubReleasesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private class FakeConnection(url: URL, private val status: Int, private val body: ByteArray) :
        HttpURLConnection(url) {
        override fun getResponseCode() = status

        override fun getInputStream() = ByteArrayInputStream(body)

        override fun connect() = Unit

        override fun disconnect() = Unit

        override fun usingProxy() = false
    }

    private val connections = mutableListOf<FakeConnection>()
    private var status = 200
    private var body = ByteArray(0)
    private val releases = GitHubReleases(Dispatchers.Unconfined) { url ->
        FakeConnection(url, status, body).also { connections += it }
    }

    private fun answer(
        tag: String = "v1.2.3",
        name: String = "qc35-tuner.apk",
        url: String = "$DOWNLOADS/v1.2.3/$name"
    ) {
        body = """{"tag_name":"$tag","assets":[
            {"name":"other.txt","size":1,"browser_download_url":"$DOWNLOADS/v1.2.3/other.txt"},
            {"name":"$name","size":5,"browser_download_url":"$url"}]}""".toByteArray()
    }

    @Test
    fun `finds the app of the last release`() = runTest {
        answer()

        assertThat(releases.latest())
            .isEqualTo(Release(Version(1, 2, 3), "$DOWNLOADS/v1.2.3/qc35-tuner.apk", 5))
        assertThat(connections.single().url.toString())
            .isEqualTo("https://api.github.com/repos/XavierChevalier/bose-qc35-tuner/releases/latest")
    }

    @Test
    fun `says nothing of the phone`() = runTest {
        answer()
        releases.latest()

        assertThat(connections.single().requestProperties).containsExactly("User-Agent", listOf("qc35-tuner"))
    }

    @Test
    fun `finds nothing when there is nothing to install`() = runTest {
        answer(name = "not-attached-yet.txt")
        assertThat(releases.latest()).isNull()

        answer(tag = "nightly")
        assertThat(releases.latest()).isNull()

        answer(url = "https://example.com/qc35-tuner.apk")
        assertThat(releases.latest()).isNull()

        status = 404
        assertThat(releases.latest()).isNull()
    }

    @Test
    fun `fails like a network when GitHub does`() {
        status = 503
        assertThrows(IOException::class.java) { runTest { releases.latest() } }

        status = 200
        body = "<html>".toByteArray()
        assertThrows(IOException::class.java) { runTest { releases.latest() } }
    }

    @Test
    fun `downloads the whole app`() = runTest {
        val file = File(folder.root, "new/app.apk")
        val progress = mutableListOf<Int>()
        body = "12345".toByteArray()

        releases.download(RELEASE, file, progress::add)

        assertThat(file.readText()).isEqualTo("12345")
        assertThat(progress.last()).isEqualTo(100)
    }

    @Test
    fun `refuses a download of another size`() {
        listOf("1234", "123456").forEach { content ->
            body = content.toByteArray()
            assertThrows(IOException::class.java) {
                runTest { releases.download(RELEASE, File(folder.root, "app.apk")) {} }
            }
        }
    }

    private companion object {
        const val DOWNLOADS = "https://github.com/XavierChevalier/bose-qc35-tuner/releases/download"
        val RELEASE = Release(Version(1, 2, 3), "$DOWNLOADS/v1.2.3/qc35-tuner.apk", 5)
    }
}
