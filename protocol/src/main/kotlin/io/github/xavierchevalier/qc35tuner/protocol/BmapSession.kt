package io.github.xavierchevalier.qc35tuner.protocol

/**
 * A conversation with the headphones over an open [connection].
 *
 * Calls block until the answer arrives. The caller owns the connection and bounds the wait by closing it.
 */
public class BmapSession private constructor(private val connection: BmapConnection) {

    private val reader = BmapPacketReader(connection.input)

    public fun readNoiseLevel(): NoiseLevel = request(BmapPacket(NOISE_CANCELLING, BmapOperator.GET)).toNoiseLevel()

    /** Applies [level] and returns the level the headphones report afterwards. */
    public fun setNoiseLevel(level: NoiseLevel): NoiseLevel =
        request(BmapPacket(NOISE_CANCELLING, BmapOperator.SET_GET, listOf(level.code.toByte()))).toNoiseLevel()

    private fun request(packet: BmapPacket): BmapPacket {
        connection.output.write(packet.encode())
        connection.output.flush()
        return awaitAnswer(packet.address)
    }

    /** Headphones also send packets nobody asked for (volume, source changes...): those are skipped. */
    private fun awaitAnswer(address: BmapAddress): BmapPacket {
        repeat(MAX_PACKETS_PER_ANSWER) {
            val packet = reader.read()
            if (packet.address == address) {
                when (packet.operator) {
                    BmapOperator.STATUS, BmapOperator.RESULT -> return packet

                    BmapOperator.ERROR ->
                        throw BmapException.Refused(address, packet.payload.firstOrNull()?.toUnsigned())

                    else -> Unit
                }
            }
        }
        throw BmapException.Malformed("No answer for $address in $MAX_PACKETS_PER_ANSWER packets")
    }

    private fun BmapPacket.toNoiseLevel(): NoiseLevel {
        val code = payload.firstOrNull()?.toUnsigned()
            ?: throw BmapException.Malformed("Noise-cancelling answer without a level")
        return NoiseLevel.fromCode(code)
            ?: throw BmapException.Malformed("Unknown noise-cancelling level $code")
    }

    public companion object {
        private val PROTOCOL_VERSION = BmapAddress(0x00, 0x01)
        private val NOISE_CANCELLING = BmapAddress(0x01, 0x06)
        private const val MAX_PACKETS_PER_ANSWER = 32

        /**
         * Performs the handshake.
         *
         * Sources disagree on whether a QC35 needs it, but only the control channel answers it.
         */
        public fun open(connection: BmapConnection): BmapSession = BmapSession(connection).apply {
            request(BmapPacket(PROTOCOL_VERSION, BmapOperator.GET))
        }
    }
}
