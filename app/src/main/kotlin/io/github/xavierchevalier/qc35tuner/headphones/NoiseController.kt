package io.github.xavierchevalier.qc35tuner.headphones

import io.github.xavierchevalier.qc35tuner.protocol.BmapException
import io.github.xavierchevalier.qc35tuner.protocol.BmapSession
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import java.io.IOException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Reads and changes the noise-cancelling level, one exchange at a time.
 *
 * There is a single instance per process, shared by the app and the widget: the headphones accept one connection.
 *
 * @param onStateChanged tells surfaces that do not observe [state], such as the widget, to redraw.
 */
class NoiseController(
    private val directory: HeadphonesDirectory,
    private val selector: HeadphonesSelector,
    private val link: HeadphonesLink,
    private val memory: HeadphonesMemory,
    private val onStateChanged: suspend () -> Unit
) {
    private data class Activity(val pending: NoiseLevel? = null, val problem: Problem? = null)

    private val activity = MutableStateFlow(Activity())
    private val exchange = Mutex()

    val state: Flow<NoiseState> = combine(memory.level, activity) { level, (pending, problem) ->
        NoiseState(level, pending, problem)
    }

    /** Shows [level] as being applied, before [select] gets a chance to run. */
    suspend fun announce(level: NoiseLevel) {
        activity.value = Activity(pending = level)
        onStateChanged()
    }

    /** Applies [level], unless another one is requested while waiting for the previous exchange. */
    suspend fun select(level: NoiseLevel) {
        announce(level)
        try {
            exchange.withLock {
                if (activity.value.pending == level) {
                    converse { session -> session.setNoiseLevel(level) }
                }
            }
        } finally {
            withContext(NonCancellable) { settle(level) }
        }
    }

    /** Asks the headphones for their level, which their button changes without telling the phone. */
    suspend fun refresh() {
        exchange.withLock { converse(BmapSession::readNoiseLevel) }
        onStateChanged()
    }

    /** The headphones at [address] went away. They may come back at another level, so the last one means nothing. */
    suspend fun onDisconnected(address: String) {
        memory.forgetLevel(address)
        onStateChanged()
    }

    private suspend fun converse(request: (BmapSession) -> NoiseLevel) {
        val problem = try {
            exchangeWithHeadphones(request)
        } catch (_: SecurityException) {
            Problem.PERMISSION_MISSING
        } catch (_: BmapException.Refused) {
            Problem.UNSUPPORTED
        } catch (_: IOException) {
            Problem.UNREACHABLE
        }
        activity.update { it.copy(problem = problem) }
    }

    private suspend fun exchangeWithHeadphones(request: (BmapSession) -> NoiseLevel): Problem? {
        directory.blocker()?.let { return it }
        val headphones = selector.current() ?: return Problem.NO_HEADPHONES
        memory.rememberLevel(headphones.address, link.converse(headphones, request))
        return null
    }

    private suspend fun settle(level: NoiseLevel) {
        activity.update { if (it.pending == level) it.copy(pending = null) else it }
        onStateChanged()
    }
}
