package io.github.xavierchevalier.qc35tuner.update

import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Release(val version: Version, val apkUrl: String, val apkSize: Long)

/** Where the versions of the app are published. */
interface Releases {
    /** Null when nothing can be installed. */
    @Throws(IOException::class)
    suspend fun latest(): Release?

    /** @param onProgress is told the percentage. */
    @Throws(IOException::class)
    suspend fun download(release: Release, destination: File, onProgress: (Int) -> Unit)
}

fun interface ApkInstaller {
    /** Android asks the user, and refuses an app that is not signed with the same key as this one. */
    fun install(apk: File)
}

sealed interface UpdateState {
    data object None : UpdateState

    data class Available(val version: Version, val hasFailed: Boolean = false) : UpdateState

    data class Downloading(val version: Version, val percent: Int) : UpdateState

    /** Android has been asked to install it, but the user may have said no, or been in another app. */
    data class Downloaded(val version: Version) : UpdateState
}

/**
 * Finds, downloads and installs the next version of the app.
 *
 * @param installed null when this app cannot be updated.
 * @param elapsedMillis a clock that nobody sets.
 */
class Updater(
    private val installed: Version?,
    private val releases: Releases,
    private val installer: ApkInstaller,
    private val apk: File,
    private val elapsedMillis: () -> Long
) {
    private val mutableState = MutableStateFlow<UpdateState>(UpdateState.None)
    val state: StateFlow<UpdateState> = mutableState.asStateFlow()

    @Volatile
    private var latest: Release? = null

    @Volatile
    private var lastCheck: Long? = null

    /** To call as often as the app is opened. Stays silent without a network, since nobody asked. */
    suspend fun check() {
        if (installed == null || mutableState.value != UpdateState.None) return
        val now = elapsedMillis()
        if (lastCheck?.let { now - it < CHECK_INTERVAL_MILLIS } == true) return
        lastCheck = now
        val found = try {
            releases.latest()
        } catch (_: IOException) {
            lastCheck = null
            return
        }
        if (found != null && found.version > installed) {
            latest = found
            mutableState.compareAndSet(UpdateState.None, UpdateState.Available(found.version))
        } else {
            // What is left of the previous update.
            apk.delete()
        }
    }

    /** Downloads the new version if needed, then asks Android to install it. */
    suspend fun update() {
        val release = latest ?: return
        when (val before = mutableState.value) {
            is UpdateState.Available ->
                if (mutableState.compareAndSet(before, UpdateState.Downloading(release.version, 0))) download(release)

            // Android may have cleaned the cache.
            is UpdateState.Downloaded ->
                if (apk.exists()) {
                    installer.install(apk)
                } else if (mutableState.compareAndSet(before, UpdateState.Downloading(release.version, 0))) {
                    download(release)
                }

            UpdateState.None, is UpdateState.Downloading -> Unit
        }
    }

    private suspend fun download(release: Release) {
        try {
            releases.download(release, apk) { percent ->
                mutableState.value = UpdateState.Downloading(release.version, percent)
            }
        } catch (_: IOException) {
            apk.delete()
            mutableState.value = UpdateState.Available(release.version, hasFailed = true)
            return
        }
        mutableState.value = UpdateState.Downloaded(release.version)
        installer.install(apk)
    }

    private companion object {
        const val CHECK_INTERVAL_MILLIS = 6 * 60 * 60 * 1000L
    }
}
