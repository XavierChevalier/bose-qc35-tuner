package io.github.xavierchevalier.qc35tuner.protocol

/** What a [BmapPacket] asks for or reports. */
public enum class BmapOperator(internal val code: Int) {
    SET(0),
    GET(1),
    SET_GET(2),
    STATUS(3),
    ERROR(4),
    START(5),
    RESULT(6),
    PROCESSING(7)
    ;

    internal companion object {
        fun fromCode(code: Int): BmapOperator? = entries.firstOrNull { it.code == code }
    }
}

/** Address of a feature on the headphones, for example `01.06` for noise cancelling. */
public data class BmapAddress(val block: Int, val function: Int) {
    init {
        require(block in BYTE_RANGE && function in BYTE_RANGE) { "Address does not fit in two bytes: $block.$function" }
    }

    override fun toString(): String = "%02x.%02x".format(block, function)
}

/**
 * One message of the protocol spoken by Bose headphones.
 *
 * On the wire: `block, function, flags, length, payload...`. The low four bits of `flags` hold the operator;
 * the others address a device and a port, which are always zero on the QC35.
 */
public data class BmapPacket(
    val address: BmapAddress,
    val operator: BmapOperator,
    val payload: List<Byte> = emptyList()
) {
    init {
        require(payload.size in BYTE_RANGE) { "Payload too long: ${payload.size} bytes" }
    }

    public fun encode(): ByteArray = byteArrayOf(
        address.block.toByte(),
        address.function.toByte(),
        operator.code.toByte(),
        payload.size.toByte()
    ) + payload
}

internal val BYTE_RANGE = 0..0xFF
