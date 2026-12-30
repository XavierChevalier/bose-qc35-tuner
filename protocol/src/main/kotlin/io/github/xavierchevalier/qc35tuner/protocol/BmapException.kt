package io.github.xavierchevalier.qc35tuner.protocol

import java.io.IOException

/** The conversation with the headphones failed for a reason other than the Bluetooth link itself. */
public sealed class BmapException(message: String) : IOException(message) {

    /** The headphones understood the request and refused it. */
    public class Refused(public val address: BmapAddress, public val code: Int?) :
        BmapException("Headphones refused $address, code $code")

    /** The other side does not speak the expected protocol, or not the way a QC35 does. */
    public class Malformed(message: String) : BmapException(message)
}
