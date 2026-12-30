package io.github.xavierchevalier.qc35tuner.protocol

import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream

/** An open, bidirectional byte stream to the headphones. Closing it unblocks any pending read. */
public interface BmapConnection : Closeable {
    public val input: InputStream
    public val output: OutputStream
}
