package io.github.xavierchevalier.qc35tuner.protocol

import java.io.EOFException
import java.io.InputStream

/**
 * Cuts a byte stream into packets.
 *
 * RFCOMM is a stream: one read may return half a packet or several of them, so lengths always come from the header.
 */
internal class BmapPacketReader(private val input: InputStream) {

    fun read(): BmapPacket {
        val header = readExactly(HEADER_SIZE)
        val operatorCode = header[2].toUnsigned() and OPERATOR_MASK
        val operator = BmapOperator.fromCode(operatorCode)
            ?: throw BmapException.Malformed("Unknown operator $operatorCode")
        return BmapPacket(
            address = BmapAddress(header[0].toUnsigned(), header[1].toUnsigned()),
            operator = operator,
            payload = readExactly(header[3].toUnsigned()).asList()
        )
    }

    private fun readExactly(count: Int): ByteArray {
        val bytes = ByteArray(count)
        var filled = 0
        while (filled < count) {
            val read = input.read(bytes, filled, count - filled)
            if (read < 0) throw EOFException("Stream ended after $filled of $count bytes")
            filled += read
        }
        return bytes
    }

    private companion object {
        const val HEADER_SIZE = 4
        const val OPERATOR_MASK = 0x0F
    }
}

internal fun Byte.toUnsigned(): Int = toInt() and 0xFF
