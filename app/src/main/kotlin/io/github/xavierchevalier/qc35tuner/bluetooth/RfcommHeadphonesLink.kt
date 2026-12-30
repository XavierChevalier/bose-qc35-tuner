package io.github.xavierchevalier.qc35tuner.bluetooth

import io.github.xavierchevalier.qc35tuner.headphones.Headphones
import io.github.xavierchevalier.qc35tuner.headphones.HeadphonesLink
import io.github.xavierchevalier.qc35tuner.protocol.BmapException
import io.github.xavierchevalier.qc35tuner.protocol.BmapSession
import java.io.IOException
import java.net.SocketTimeoutException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * Talks to the headphones over a Bluetooth serial channel, trying each of [socketFactories] in order.
 *
 * Quick failures are worth another try: the channel may be the wrong one, or still busy after a disconnection.
 * Slow ones mean that the headphones are off or away, and end the attempt.
 *
 * @param dispatcher must have several threads: one blocks on the socket while another watches for cancellation.
 */
class RfcommHeadphonesLink(
    private val socketFactories: List<HeadphonesSocketFactory>,
    private val dispatcher: CoroutineDispatcher,
    private val timing: Timing = Timing()
) : HeadphonesLink {

    data class Timing(
        val connection: Duration = 6.seconds,
        /** A channel that stays silent this long is not the control channel. */
        val greeting: Duration = 1.5.seconds,
        val exchange: Duration = 2.seconds,
        /** No new try starts after this long. */
        val patience: Duration = 4.seconds,
        val pauseBetweenRounds: Duration = 1.seconds,
        val rounds: Int = 2
    )

    override suspend fun <T> converse(headphones: Headphones, exchange: (BmapSession) -> T): T =
        withContext(dispatcher) {
            val start = TimeSource.Monotonic.markNow()
            var failure = IOException("No way to reach the headphones")
            repeat(timing.rounds) { round ->
                if (round > 0) delay(timing.pauseBetweenRounds)
                for (factory in socketFactories) {
                    try {
                        return@withContext converseThrough(factory.create(headphones), exchange)
                    } catch (refusal: BmapException.Refused) {
                        throw refusal
                    } catch (exception: IOException) {
                        currentCoroutineContext().ensureActive()
                        failure = exception
                        if (start.elapsedNow() > timing.patience) throw failure
                    }
                }
            }
            throw failure
        }

    private suspend fun <T> converseThrough(socket: HeadphonesSocket, exchange: (BmapSession) -> T): T = socket.use {
        socket.within(timing.connection) { connect() }
        val session = socket.within(timing.greeting) { BmapSession.open(this) }
        socket.within(timing.exchange) { exchange(session) }
    }

    /** Blocking Bluetooth calls ignore thread interruption: only closing the socket stops them. */
    private suspend fun <T> HeadphonesSocket.within(limit: Duration, block: HeadphonesSocket.() -> T): T = try {
        withTimeout(limit) {
            var isDone = false
            val closer = launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    if (!isDone) close()
                }
            }
            block().also {
                isDone = true
                closer.cancel()
            }
        }
    } catch (timeout: TimeoutCancellationException) {
        currentCoroutineContext().ensureActive()
        throw SocketTimeoutException("No answer in $limit").apply { initCause(timeout) }
    }
}
