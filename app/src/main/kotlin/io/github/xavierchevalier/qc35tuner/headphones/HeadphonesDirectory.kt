package io.github.xavierchevalier.qc35tuner.headphones

/** The headphones this phone knows. */
interface HeadphonesDirectory {

    /** What prevents using Bluetooth right now, or null. */
    fun blocker(): Problem?

    /** Paired audio devices, likely QC35 first. Empty while there is a [blocker]. */
    fun paired(): List<Headphones>

    /** Whether the phone can play its sound on [headphones] right now, or null when Android does not tell. */
    suspend fun isConnected(headphones: Headphones): Boolean?
}
