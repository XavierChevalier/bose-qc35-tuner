package io.github.xavierchevalier.qc35tuner.headphones

import io.github.xavierchevalier.qc35tuner.protocol.BmapException
import io.github.xavierchevalier.qc35tuner.protocol.BmapSession
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import java.io.IOException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Reads and changes the noise-cancelling level, one exchange at a time.
 *
 * There is a single instance per process, shared by the app and the widget: the headphones accept one connection.
 *
 * @param onStateChanged draws the surfaces that do not observe [state], such as the widget.
 */
class NoiseController(
    private val directory: HeadphonesDirectory,
    private val selector: HeadphonesSelector,
    private val link: HeadphonesLink,
    private val memory: HeadphonesMemory,
    private val onStateChanged: suspend (NoiseState) -> Unit
) {
    /**
     * Something asked to the headphones. Compared by identity: two taps on the same level are two requests.
     *
     * @param level to apply, or null to only read the current one.
     */
    private class Request(val level: NoiseLevel?)

    /**
     * The latest [request], if it is still running, or how it failed.
     *
     * @param isExpected whether the user waits for the answer. If not, a failure does not deserve a message.
     */
    private data class Activity(
        val request: Request? = null,
        val isExpected: Boolean = true,
        val problem: Problem? = null
    )

    private val activity = MutableStateFlow(Activity())

    /** Null until it is checked for the first time in this process. */
    private val isConnected = MutableStateFlow<Boolean?>(null)

    private val exchange = Mutex()
    private val connectionCheck = Mutex()
    private val drawing = Mutex()

    val state: Flow<NoiseState> =
        combine(memory.level, activity, isConnected) { level, activity, isConnected ->
            NoiseState(
                level = level,
                pending = activity.request?.level,
                isReading = activity.request != null && activity.request.level == null,
                problem = activity.problem,
                isConnected = isConnected == true
            )
        }

    /** Shows [level] as being applied, before [select] gets a chance to run. */
    suspend fun announce(level: NoiseLevel) {
        activity.value = Activity(Request(level))
        redraw()
    }

    /** Applies [level], unless something else is requested while waiting for the previous exchange. */
    suspend fun select(level: NoiseLevel) {
        val request = Request(level)
        activity.value = Activity(request)
        perform(request) { session -> session.setNoiseLevel(level) }
    }

    /**
     * Asks the headphones for their level, unless a running request is about to tell it.
     *
     * @param isExpected whether the user waits for the answer.
     */
    suspend fun refresh(isExpected: Boolean = true) {
        val request = Request(level = null)
        val latest = activity.updateAndGet {
            if (it.request == null) {
                Activity(request, isExpected)
            } else {
                it.copy(isExpected = it.isExpected || isExpected)
            }
        }
        if (latest.request === request) perform(request, BmapSession::readNoiseLevel)
    }

    /** Controls [headphones] from now on. What was asked to the previous ones no longer matters. */
    suspend fun choose(headphones: Headphones) {
        memory.choose(headphones.address)
        // Only now: a request that starts before still talks to the previous ones.
        activity.value = Activity()
        checkConnection()
        refresh()
    }

    /**
     * Looks whether the headphones are connected to this phone.
     *
     * @return whether they are and their level should be read: they have just arrived, or nobody knows what happened
     *   to them before this process started.
     */
    suspend fun checkConnection(): Boolean = connectionCheck.withLock {
        val before = isConnected.value
        val now = areHeadphonesConnected()
        // Headphones that come back do so at another level, and an earlier failure no longer means anything.
        if (now != (before ?: true)) {
            memory.forgetLevel()
            if (now) activity.update { it.copy(problem = null) }
        }
        isConnected.value = now
        redraw()
        now && activity.value.request == null && (before != true || memory.level.first() == null)
    }

    private suspend fun perform(request: Request, ask: (BmapSession) -> NoiseLevel) {
        var problem: Problem? = null
        try {
            redraw()
            exchange.withLock {
                val wasConnected = isConnected.value == true
                if (request.isLatest()) problem = converse(request, ask)
                val haveArrived = !wasConnected && isConnected.value == true
                if (problem != null && haveArrived && request.isLatest()) problem = converse(request, ask)
                // Who knows what happened to them.
                if (problem != null) memory.forgetLevel()
            }
        } finally {
            withContext(NonCancellable) {
                activity.update { latest ->
                    if (latest.request === request) Activity(problem = problem.takeIf { latest.isExpected }) else latest
                }
                redraw()
            }
        }
        // Android does not always tell that the headphones have left.
        if (problem != null) checkConnection()
    }

    /** Returns what went wrong, or null. */
    private suspend fun converse(request: Request, ask: (BmapSession) -> NoiseLevel): Problem? {
        directory.blocker()?.let { return it }
        val headphones = selector.current() ?: return Problem.NO_HEADPHONES
        return try {
            val level = link.converse(headphones, ask)
            if (request.isLatest()) memory.rememberLevel(level)
            null
        } catch (_: SecurityException) {
            Problem.PERMISSION_MISSING
        } catch (_: BmapException.Refused) {
            Problem.UNSUPPORTED
        } catch (_: IOException) {
            Problem.UNREACHABLE
        }
    }

    /** Trusts the last answer when Android does not give one. */
    private suspend fun areHeadphonesConnected(): Boolean =
        selector.current()?.let { directory.isConnected(it) ?: isConnected.value } ?: false

    /** Draws the last state again. One at a time, so that the last drawing shows the last state. */
    suspend fun redraw() = drawing.withLock {
        if (isConnected.value == null) isConnected.compareAndSet(null, areHeadphonesConnected())
        onStateChanged(state.first())
    }

    private fun Request.isLatest() = activity.value.request === this
}
