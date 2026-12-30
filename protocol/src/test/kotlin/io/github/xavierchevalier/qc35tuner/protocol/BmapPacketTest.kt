package io.github.xavierchevalier.qc35tuner.protocol

import com.google.common.truth.Truth.assertThat
import java.io.EOFException
import org.junit.Assert.assertThrows
import org.junit.Test

class BmapPacketTest {

    private val volume = BmapAddress(0x05, 0x05)

    @Test
    fun `encodes the header then the payload`() {
        val packet = BmapPacket(volume, BmapOperator.SET_GET, listOf(0x0a))

        assertThat(packet.encode()).isEqualTo(hex("05 05 02 01 0a"))
    }

    @Test
    fun `encodes an empty payload`() {
        assertThat(BmapPacket(volume, BmapOperator.GET).encode()).isEqualTo(hex("05 05 01 00"))
    }

    @Test
    fun `rejects what does not fit on the wire`() {
        assertThrows(IllegalArgumentException::class.java) { BmapAddress(0x100, 0) }
        assertThrows(IllegalArgumentException::class.java) { BmapAddress(0, -1) }
        assertThrows(IllegalArgumentException::class.java) {
            BmapPacket(volume, BmapOperator.SET, List(256) { 0 })
        }
    }

    @Test
    fun `reads back the longest payload`() {
        val packet = BmapPacket(volume, BmapOperator.STATUS, List(255) { it.toByte() })

        assertThat(BmapPacketReader(packet.encode().inputStream()).read()).isEqualTo(packet)
    }

    @Test
    fun `reads consecutive packets from one stream`() {
        val reader = BmapPacketReader(hex("05 05 03 01 0a 01 06 03 02 01 0b").inputStream())

        assertThat(reader.read()).isEqualTo(BmapPacket(volume, BmapOperator.STATUS, listOf(0x0a)))
        assertThat(reader.read().payload).isEqualTo(listOf<Byte>(0x01, 0x0b))
    }

    @Test
    fun `ignores the device and port bits of the operator byte`() {
        val packet = BmapPacketReader(hex("05 05 f3 00").inputStream()).read()

        assertThat(packet.operator).isEqualTo(BmapOperator.STATUS)
    }

    @Test
    fun `reports a truncated packet`() {
        val truncatedPayload = BmapPacketReader(hex("05 05 03 04 0a").inputStream())
        val truncatedHeader = BmapPacketReader(hex("05 05").inputStream())

        assertThrows(EOFException::class.java) { truncatedPayload.read() }
        assertThrows(EOFException::class.java) { truncatedHeader.read() }
    }

    @Test
    fun `reports an unknown operator`() {
        assertThrows(BmapException.Malformed::class.java) {
            BmapPacketReader(hex("05 05 09 00").inputStream()).read()
        }
    }
}
