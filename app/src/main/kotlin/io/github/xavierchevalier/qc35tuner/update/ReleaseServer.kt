package io.github.xavierchevalier.qc35tuner.update

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/**
 * The server that gives the last release published by scripts/release.sh, and nothing else.
 *
 * `<address>/latest` describes the release, as Gitea does. `<address>/download/<tag>/<file>` is the app.
 */
class ReleaseServer(
    private val address: String,
    private val dispatcher: CoroutineDispatcher,
    private val open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }
) : Releases {

    override suspend fun latest(): Release? = withContext(dispatcher) {
        get("$address/latest") { connection ->
            // No release yet.
            if (connection.responseCode == HttpURLConnection.HTTP_NOT_FOUND) return@get null
            connection.requireOk()
            val answer = connection.inputStream.bufferedReader().use { it.readText() }
            try {
                parse(JSONObject(answer))
            } catch (e: JSONException) {
                throw IOException("Unexpected answer from the server", e)
            }
        }
    }

    override suspend fun download(release: Release, destination: File, onProgress: (Int) -> Unit) =
        withContext(dispatcher) {
            get(release.apkUrl) { connection ->
                connection.requireOk()
                destination.parentFile?.mkdirs()
                connection.inputStream.use { input ->
                    destination.outputStream().use { output ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        var received = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            received += count
                            if (received > release.apkSize) throw IOException("Longer than announced")
                            output.write(buffer, 0, count)
                            onProgress((received * 100 / release.apkSize).toInt())
                        }
                        if (received !=
                            release.apkSize
                        ) {
                            throw IOException("Cut at $received of ${release.apkSize} bytes")
                        }
                    }
                }
            }
        }

    /** The app is attached a few minutes after the release is created. */
    private fun parse(release: JSONObject): Release? {
        val tag = release.getString("tag_name")
        // Nothing but digits and dots after the "v": it goes into the address of the download.
        val version = Version.parse(tag) ?: return null
        val assets = release.getJSONArray("assets")
        return (0 until assets.length()).map(assets::getJSONObject)
            .firstOrNull { it.getString("name") == APK }
            ?.let { Release(version, "$address/download/$tag/$APK", it.getLong("size")) }
            ?.takeIf { it.apkSize > 0 }
    }

    private fun <T> get(url: String, read: (HttpURLConnection) -> T): T {
        val connection = open(URL(url))
        try {
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            // Android would send the model of the phone.
            connection.setRequestProperty("User-Agent", "qc35-tuner")
            return read(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun HttpURLConnection.requireOk() {
        if (responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP $responseCode")
    }

    private companion object {
        const val APK = "qc35-tuner.apk"
        const val TIMEOUT_MILLIS = 15_000
        const val BUFFER_SIZE = 64 * 1024
    }
}
