package io.github.xavierchevalier.qc35tuner.bluetooth

import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.QC35
import io.github.xavierchevalier.qc35tuner.SimulatedQc35
import io.github.xavierchevalier.qc35tuner.protocol.BmapAddress
import io.github.xavierchevalier.qc35tuner.protocol.BmapException
import io.github.xavierchevalier.qc35tuner.protocol.BmapSession
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import java.io.IOException
import java.io.InputStream
import java.io.SequenceInputStream
import java.util.concurrent.CountDownLatch
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout

/** Sockets block for real here, but only until they are closed: no test depends on how fast it runs. */
class RfcommHeadphonesLinkTest {

    /** A socket that is never closed would block for ever. */
    @get:Rule
    val timeout: Timeout = Timeout.seconds(30)

    @Test
    fun `answers through the first way that works`() {
        val working = FakeSocket()
        val spare = FakeSocket()

        val level = link(working, spare).setLevel(NoiseLevel.OFF)

        assertThat(level).isEqualTo(NoiseLevel.OFF)
        assertThat(working.isClosed).isTrue()
        assertThat(spare.isConnected).isFalse()
    }

    @Test
    fun `falls back when the service is not advertised or the channel refuses`() {
        val notAdvertised = FakeSocket(onConnect = { throw IOException("no such service") })
        val working = FakeSocket()

        assertThat(link(notAdvertised, working).setLevel(NoiseLevel.LOW)).isEqualTo(NoiseLevel.LOW)
        assertThat(notAdvertised.isClosed).isTrue()
    }

    @Test
    fun `falls back when a channel opens but stays silent`() {
        val silent = FakeSocket(isSilent = true)
        val working = FakeSocket()

        val level = link(silent, working, timing = TIMING.copy(greeting = 50.milliseconds)).setLevel(NoiseLevel.HIGH)

        assertThat(level).isEqualTo(NoiseLevel.HIGH)
        assertThat(silent.isClosed).isTrue()
    }

    @Test
    fun `does not wait for ever when the headphones stop answering after the greeting`() {
        val dying = FakeSocket(isSilentAfterGreeting = true)
        val timing = TIMING.copy(exchange = 50.milliseconds, rounds = 1)

        assertThrows(IOException::class.java) { link(dying, timing = timing).setLevel(NoiseLevel.OFF) }
        assertThat(dying.isClosed).isTrue()
    }

    @Test
    fun `falls back when this phone cannot create the socket`() {
        val unavailable = HeadphonesSocketFactory { throw IOException("hidden") }
        val link = RfcommHeadphonesLink(listOf(unavailable, FakeSocket().asFactory()), Dispatchers.IO, TIMING)

        assertThat(link.setLevel(NoiseLevel.LOW)).isEqualTo(NoiseLevel.LOW)
    }

    @Test
    fun `tries again when the channel was busy`() {
        val sockets = ArrayDeque(listOf(FakeSocket(onConnect = { throw IOException("busy") }), FakeSocket()))
        val busyThenFree = HeadphonesSocketFactory { sockets.removeFirst() }
        val link = RfcommHeadphonesLink(listOf(busyThenFree), Dispatchers.IO, TIMING)

        assertThat(link.setLevel(NoiseLevel.OFF)).isEqualTo(NoiseLevel.OFF)
    }

    @Test
    fun `gives up after the last round`() {
        var attempts = 0
        val refusing = HeadphonesSocketFactory {
            attempts++
            FakeSocket(onConnect = { throw IOException("refused") })
        }
        val link = RfcommHeadphonesLink(listOf(refusing, refusing), Dispatchers.IO, TIMING.copy(rounds = 2))

        assertThrows(IOException::class.java) { link.setLevel(NoiseLevel.OFF) }
        assertThat(attempts).isEqualTo(4)
    }

    @Test
    fun `stops at once when the headphones do not respond to the connection`() {
        val away = FakeSocket(blocksOnConnect = true)
        val spare = FakeSocket()
        val timing = TIMING.copy(connection = 50.milliseconds, patience = 40.milliseconds)

        assertThrows(IOException::class.java) {
            link(away, spare, timing = timing).setLevel(NoiseLevel.OFF)
        }
        assertThat(away.isClosed).isTrue()
        assertThat(spare.isConnected).isFalse()
    }

    @Test
    fun `does not insist when the headphones refuse`() {
        val spare = FakeSocket()

        assertThrows(BmapException.Refused::class.java) {
            runBlocking {
                link(FakeSocket(), spare).converse(QC35) { throw BmapException.Refused(BmapAddress(1, 6), 4) }
            }
        }
        assertThat(spare.isConnected).isFalse()
    }

    @Test
    fun `lets a missing permission through`() {
        val forbidden = FakeSocket(onConnect = { throw SecurityException() })

        assertThrows(SecurityException::class.java) { link(forbidden, FakeSocket()).setLevel(NoiseLevel.OFF) }
    }

    @Test
    fun `cancelling closes the socket and tries nothing else`(): Unit = runBlocking {
        val away = FakeSocket(blocksOnConnect = true)
        val spare = FakeSocket()
        val conversation = launch(Dispatchers.Default) { link(away, spare).converse(QC35, BmapSession::readNoiseLevel) }
        away.awaitConnection()

        conversation.cancelAndJoin()

        assertThat(away.isClosed).isTrue()
        assertThat(spare.isConnected).isFalse()
    }

    @Test
    fun `reports that no way is available`() {
        assertThrows(IOException::class.java) { link().setLevel(NoiseLevel.OFF) }
    }

    private fun link(vararg sockets: FakeSocket, timing: RfcommHeadphonesLink.Timing = TIMING) =
        RfcommHeadphonesLink(sockets.map { it.asFactory() }, Dispatchers.IO, timing)

    private fun RfcommHeadphonesLink.setLevel(level: NoiseLevel) =
        runBlocking { converse(QC35) { it.setNoiseLevel(level) } }

    private class FakeSocket(
        private val onConnect: () -> Unit = {},
        private val blocksOnConnect: Boolean = false,
        private val isSilent: Boolean = false,
        private val isSilentAfterGreeting: Boolean = false
    ) : HeadphonesSocket {
        private val headphones = SimulatedQc35(NoiseLevel.HIGH)
        private val connecting = CountDownLatch(1)
        private val closed = CountDownLatch(1)

        val isConnected get() = connecting.count == 0L
        val isClosed get() = closed.count == 0L

        override val output get() = headphones.output
        override val input: InputStream = when {
            isSilent -> SilentStream()
            isSilentAfterGreeting -> SequenceInputStream(SimulatedQc35.GREETING.inputStream(), SilentStream())
            else -> headphones.input
        }

        fun asFactory() = HeadphonesSocketFactory { this }

        fun awaitConnection() = connecting.await()

        override fun connect() {
            connecting.countDown()
            onConnect()
            if (blocksOnConnect) blockUntilClosed()
        }

        override fun close() = closed.countDown()

        private fun blockUntilClosed(): Nothing {
            closed.await()
            throw IOException("socket closed")
        }

        private inner class SilentStream : InputStream() {
            override fun read(): Int = blockUntilClosed()
        }
    }

    private companion object {
        /** Limits long enough never to matter, unless a test shortens the one it is about. */
        val TIMING = RfcommHeadphonesLink.Timing(
            connection = 1.minutes,
            greeting = 1.minutes,
            exchange = 1.minutes,
            patience = 1.minutes,
            pauseBetweenRounds = 1.milliseconds
        )
    }
}
