package io.github.xavierchevalier.qc35tuner.bluetooth

import io.github.xavierchevalier.qc35tuner.headphones.Headphones
import io.github.xavierchevalier.qc35tuner.protocol.BmapConnection

/** A socket that still has to be connected. Closing it aborts a pending [connect], read or write. */
interface HeadphonesSocket : BmapConnection {
    fun connect()
}

/** One way of reaching the control channel of the headphones. */
fun interface HeadphonesSocketFactory {

    /** @throws java.io.IOException when this phone does not offer this way. */
    fun create(headphones: Headphones): HeadphonesSocket
}
