package io.github.xavierchevalier.qc35tuner.headphones

import io.github.xavierchevalier.qc35tuner.protocol.BmapSession

/** Opens a short conversation with the headphones. */
interface HeadphonesLink {

    /**
     * Connects, runs [exchange] on a background thread, then disconnects.
     *
     * [exchange] may run more than once when the connection drops, so it must be repeatable.
     *
     * @throws java.io.IOException when the headphones cannot be reached or refuse the request.
     */
    suspend fun <T> converse(headphones: Headphones, exchange: (BmapSession) -> T): T
}
