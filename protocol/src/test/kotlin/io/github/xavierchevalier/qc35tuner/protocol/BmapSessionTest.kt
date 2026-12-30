package io.github.xavierchevalier.qc35tuner.protocol

import com.google.common.truth.Truth.assertThat
import java.io.EOFException
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * The greeting, the levels and the refusal were captured on real QC35 headphones by the projects listed in
 * docs/PROTOCOL.md. The unsolicited and malformed packets are made up.
 */
class BmapSessionTest {

    @Test
    fun `greets the headphones on opening`() {
        val headphones = FakeHeadphones(GREETING)

        BmapSession.open(headphones)

        assertThat(headphones.received).isEqualTo("00 01 01 00")
    }

    @Test
    fun `sets each level with its own code`() {
        val expectedCodes = mapOf(NoiseLevel.HIGH to "01", NoiseLevel.LOW to "03", NoiseLevel.OFF to "00")

        expectedCodes.forEach { (level, code) ->
            val headphones = FakeHeadphones("$GREETING 01 06 03 02 $code 0b")

            val applied = BmapSession.open(headphones).setNoiseLevel(level)

            assertThat(applied).isEqualTo(level)
            assertThat(headphones.received).isEqualTo("00 01 01 00 01 06 02 01 $code")
        }
        assertThat(expectedCodes.keys).containsExactlyElementsIn(NoiseLevel.entries)
    }

    @Test
    fun `reads the current level`() {
        val headphones = FakeHeadphones("$GREETING 01 06 03 02 03 0b")

        assertThat(BmapSession.open(headphones).readNoiseLevel()).isEqualTo(NoiseLevel.LOW)
        assertThat(headphones.received).isEqualTo("00 01 01 00 01 06 01 00")
    }

    @Test
    fun `returns the level the headphones report rather than the requested one`() {
        val headphones = FakeHeadphones("$GREETING 01 06 03 02 01 0b")

        assertThat(BmapSession.open(headphones).setNoiseLevel(NoiseLevel.OFF)).isEqualTo(NoiseLevel.HIGH)
    }

    @Test
    fun `skips unsolicited packets and progress reports`() {
        val headphones = FakeHeadphones("$GREETING 05 05 03 01 0a 05 05 04 01 0c 01 06 07 00 01 06 03 02 00 0b")

        assertThat(BmapSession.open(headphones).readNoiseLevel()).isEqualTo(NoiseLevel.OFF)
    }

    @Test
    fun `reassembles answers delivered byte by byte`() {
        val headphones = FakeHeadphones("$GREETING 01 06 03 02 01 0b", chunkSize = 1)

        assertThat(BmapSession.open(headphones).readNoiseLevel()).isEqualTo(NoiseLevel.HIGH)
    }

    @Test
    fun `reports a refusal with its code`() {
        val session = BmapSession.open(FakeHeadphones("$GREETING 01 06 04 01 04"))

        val refusal = assertThrows(BmapException.Refused::class.java) { session.setNoiseLevel(NoiseLevel.LOW) }

        assertThat(refusal.code).isEqualTo(4)
        assertThat(refusal.address).isEqualTo(BmapAddress(0x01, 0x06))
    }

    @Test
    fun `reports an answer it cannot interpret`() {
        listOf("01 06 03 02 7f 0b", "01 06 03 00").forEach { answer ->
            val session = BmapSession.open(FakeHeadphones("$GREETING $answer"))

            assertThrows(BmapException.Malformed::class.java) { session.readNoiseLevel() }
        }
    }

    @Test
    fun `gives up on a device that never answers the question`() {
        val chatter = List(100) { "05 05 03 01 0a" }.joinToString(" ")
        val session = BmapSession.open(FakeHeadphones("$GREETING $chatter"))

        assertThrows(BmapException.Malformed::class.java) { session.readNoiseLevel() }
    }

    @Test
    fun `reports a connection closed before the greeting`() {
        assertThrows(EOFException::class.java) { BmapSession.open(FakeHeadphones("")) }
    }

    private companion object {
        /** Protocol version "1.0.4". */
        const val GREETING = "00 01 03 05 31 2e 30 2e 34"
    }
}
