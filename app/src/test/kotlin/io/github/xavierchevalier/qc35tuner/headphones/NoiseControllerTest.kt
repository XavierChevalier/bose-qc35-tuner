package io.github.xavierchevalier.qc35tuner.headphones

import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.FakeDirectory
import io.github.xavierchevalier.qc35tuner.FakeLink
import io.github.xavierchevalier.qc35tuner.FakeMemory
import io.github.xavierchevalier.qc35tuner.QC35
import io.github.xavierchevalier.qc35tuner.SPEAKER
import io.github.xavierchevalier.qc35tuner.connected
import io.github.xavierchevalier.qc35tuner.protocol.BmapAddress
import io.github.xavierchevalier.qc35tuner.protocol.BmapException
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NoiseControllerTest {

    private val directory = FakeDirectory()
    private val memory = FakeMemory()
    private val link = FakeLink()
    private val drawings = mutableListOf<NoiseState>()
    private val controller =
        NoiseController(directory, HeadphonesSelector(directory, memory), link, memory) { drawings += it }

    private suspend fun state() = controller.state.first()

    @Test
    fun `knows nothing at first`() = runTest {
        assertThat(state()).isEqualTo(NoiseState())
    }

    @Test
    fun `applies the selected level and remembers it`() = runTest {
        controller.select(NoiseLevel.LOW)

        assertThat(link.applied).containsExactly(NoiseLevel.LOW)
        assertThat(link.reached).containsExactly(QC35)
        assertThat(state()).isEqualTo(connected(level = NoiseLevel.LOW))
    }

    @Test
    fun `shows the level as pending until the headphones answer`() = runTest {
        link.holdAnswers()

        launch { controller.select(NoiseLevel.OFF) }
        runCurrent()
        assertThat(state()).isEqualTo(connected(pending = NoiseLevel.OFF))
        assertThat(drawings).containsExactly(connected(pending = NoiseLevel.OFF))

        link.answer()
        runCurrent()
        assertThat(state()).isEqualTo(connected(level = NoiseLevel.OFF))
        assertThat(drawings.last()).isEqualTo(connected(level = NoiseLevel.OFF))
    }

    @Test
    fun `only applies the last of several quick taps`() = runTest {
        link.holdAnswers()

        tap(NoiseLevel.LOW)
        tap(NoiseLevel.HIGH)
        tap(NoiseLevel.OFF)
        link.answer()
        runCurrent()

        assertThat(link.applied).containsExactly(NoiseLevel.LOW, NoiseLevel.OFF).inOrder()
        assertThat(state()).isEqualTo(connected(level = NoiseLevel.OFF))
    }

    @Test
    fun `is not left pending when it is cancelled`() = runTest {
        link.holdAnswers()
        val selection = launch { controller.select(NoiseLevel.OFF) }
        runCurrent()

        selection.cancelAndJoin()

        assertThat(state()).isEqualTo(connected())
    }

    @Test
    fun `reads the level changed from the headphones`() = runTest {
        controller.select(NoiseLevel.HIGH)
        link.level = NoiseLevel.LOW

        controller.refresh()

        assertThat(state().level).isEqualTo(NoiseLevel.LOW)
        assertThat(drawings.last().level).isEqualTo(NoiseLevel.LOW)
    }

    @Test
    fun `explains each kind of failure`() = runTest {
        val refusal = BmapException.Refused(BmapAddress(1, 6), code = 4)
        mapOf(
            IOException("out of range") to Problem.UNREACHABLE,
            BmapException.Malformed("not Bose") to Problem.UNREACHABLE,
            refusal to Problem.UNSUPPORTED,
            SecurityException("revoked") to Problem.PERMISSION_MISSING
        ).forEach { (failure, problem) ->
            link.failure = failure

            controller.select(NoiseLevel.OFF)

            assertThat(state()).isEqualTo(connected(problem = problem))
        }
    }

    @Test
    fun `clears the problem as soon as it tries again`() = runTest {
        directory.problem = Problem.BLUETOOTH_OFF
        controller.select(NoiseLevel.OFF)
        directory.problem = null
        link.holdAnswers()

        launch { controller.refresh() }
        runCurrent()

        assertThat(state()).isEqualTo(NoiseState(isReading = true))
        link.answer()
    }

    @Test
    fun `does not pile up readings`() = runTest {
        link.holdAnswers()

        repeat(5) { launch { controller.refresh() } }
        runCurrent()
        link.answer()
        runCurrent()

        assertThat(link.reached).hasSize(1)
        assertThat(state()).isEqualTo(connected(level = NoiseLevel.HIGH))
    }

    @Test
    fun `keeps showing the tapped level when an older reading fails`() = runTest {
        link.holdAnswers()
        link.failure = IOException()
        launch { controller.refresh() }
        runCurrent()
        val states = mutableListOf<NoiseState>()
        backgroundScope.launch { controller.state.collect(states::add) }

        tap(NoiseLevel.LOW)
        link.answer()
        runCurrent()

        assertThat(states.filter { it.pending != null && it.problem != null }).isEmpty()
        assertThat(states.last()).isEqualTo(connected(problem = Problem.UNREACHABLE))
    }

    @Test
    fun `a cancelled tap does not cancel the next one on the same level`() = runTest {
        link.holdAnswers()
        val first = launch { controller.select(NoiseLevel.LOW) }
        runCurrent()
        launch { controller.select(NoiseLevel.LOW) }
        runCurrent()

        first.cancelAndJoin()
        link.answer()
        runCurrent()

        assertThat(link.applied).containsExactly(NoiseLevel.LOW)
        assertThat(state()).isEqualTo(connected(level = NoiseLevel.LOW))
    }

    @Test
    fun `is not left pending when it is cancelled during the first redraw`() = runTest {
        val slowRedraw = CompletableDeferred<Unit>()
        val controller = NoiseController(directory, HeadphonesSelector(directory, memory), link, memory) {
            slowRedraw.await()
        }
        val selection = launch { controller.select(NoiseLevel.OFF) }
        runCurrent()

        selection.cancel()
        slowRedraw.complete(Unit)
        selection.join()

        assertThat(controller.state.first()).isEqualTo(connected())
    }

    @Test
    fun `ignores the answer of headphones that are no longer controlled`() = runTest {
        directory.devices = listOf(QC35, SPEAKER)
        controller.choose(QC35)
        link.holdAnswers()
        launch { controller.refresh() }
        runCurrent()

        link.level = NoiseLevel.LOW
        launch { controller.choose(SPEAKER) }
        runCurrent()
        val levels = mutableListOf<NoiseState>()
        backgroundScope.launch { controller.state.collect(levels::add) }
        link.failureOf = mapOf(SPEAKER to IOException())
        link.answer()
        runCurrent()

        assertThat(levels.mapNotNull { it.level }).isEmpty()
        assertThat(levels.last()).isEqualTo(NoiseState(problem = Problem.UNREACHABLE))
    }

    @Test
    fun `recovers after a failure`() = runTest {
        link.failure = IOException()
        controller.select(NoiseLevel.OFF)
        link.failure = null

        controller.select(NoiseLevel.OFF)

        assertThat(state()).isEqualTo(connected(level = NoiseLevel.OFF))
    }

    @Test
    fun `does not touch Bluetooth when it cannot be used`() = runTest {
        listOf(Problem.PERMISSION_MISSING, Problem.BLUETOOTH_OFF).forEach { blocker ->
            directory.problem = blocker

            controller.select(NoiseLevel.OFF)

            assertThat(state().problem).isEqualTo(blocker)
        }
        directory.problem = null
        directory.devices = emptyList()
        controller.select(NoiseLevel.OFF)

        assertThat(state().problem).isEqualTo(Problem.NO_HEADPHONES)
        assertThat(link.reached).isEmpty()
    }

    @Test
    fun `forgets the level of headphones that leave`() = runTest {
        controller.select(NoiseLevel.OFF)
        directory.connected = null

        assertThat(controller.checkConnection()).isFalse()

        assertThat(state()).isEqualTo(NoiseState())
        assertThat(drawings.last()).isEqualTo(NoiseState())
    }

    @Test
    fun `tells when the level of the headphones remains to be read`() = runTest {
        directory.connected = null
        assertThat(controller.checkConnection()).isFalse()

        directory.connected = QC35
        assertThat(controller.checkConnection()).isTrue()
        assertThat(drawings.last()).isEqualTo(connected())

        controller.refresh()
        assertThat(controller.checkConnection()).isFalse()
        assertThat(state()).isEqualTo(connected(level = NoiseLevel.HIGH))
    }

    /** The phone may have restarted, and the headphones come back at another level. */
    @Test
    fun `reads again a level that an earlier process has left`() = runTest {
        memory.rememberLevel(NoiseLevel.OFF)

        assertThat(controller.checkConnection()).isTrue()
        assertThat(controller.checkConnection()).isFalse()
    }

    @Test
    fun `reads again a level that is older than the connection`() = runTest {
        directory.connected = null
        controller.checkConnection()
        controller.refresh()

        directory.connected = QC35

        assertThat(controller.checkConnection()).isTrue()
    }

    /** The Bose app may have kept them busy. */
    @Test
    fun `tries to read the level again at the next announcement after a failure`() = runTest {
        link.failure = IOException()
        assertThat(controller.checkConnection()).isTrue()
        controller.refresh(isExpected = false)

        assertThat(controller.checkConnection()).isTrue()
    }

    /** They can be controlled while they play the sound of a computer. */
    @Test
    fun `keeps the level of headphones that play for another device`() = runTest {
        directory.connected = null
        controller.checkConnection()
        controller.select(NoiseLevel.LOW)

        controller.checkConnection()

        assertThat(state()).isEqualTo(NoiseState(level = NoiseLevel.LOW))
    }

    @Test
    fun `does not show an old level when the headphones come back`() = runTest {
        directory.connected = null
        controller.checkConnection()
        controller.select(NoiseLevel.LOW)

        directory.connected = QC35
        controller.checkConnection()

        assertThat(state()).isEqualTo(connected())
    }

    @Test
    fun `the last announcement wins, even when Android is slow to answer`() = runTest {
        val slowAnswer = CompletableDeferred<Unit>()
        directory.slowAnswer = slowAnswer
        launch { controller.checkConnection() }
        runCurrent()

        directory.slowAnswer = null
        directory.connected = null
        launch { controller.checkConnection() }
        runCurrent()
        slowAnswer.complete(Unit)
        runCurrent()

        assertThat(drawings.last()).isEqualTo(NoiseState())
    }

    @Test
    fun `tries again when the headphones arrive during a request that fails`() = runTest {
        directory.connected = null
        controller.checkConnection()
        link.failure = IOException()
        link.holdAnswers()
        tap(NoiseLevel.LOW)

        directory.connected = QC35
        assertThat(controller.checkConnection()).isFalse()
        link.answer()
        link.holdAnswers()
        runCurrent()
        assertThat(state()).isEqualTo(connected(pending = NoiseLevel.LOW))

        link.failure = null
        link.answer()
        runCurrent()
        assertThat(state()).isEqualTo(connected(level = NoiseLevel.LOW))
    }

    @Test
    fun `changes nothing when Android does not tell who is connected`() = runTest {
        controller.select(NoiseLevel.OFF)
        directory.isSilent = true

        controller.checkConnection()

        assertThat(state()).isEqualTo(connected(level = NoiseLevel.OFF))
    }

    @Test
    fun `lets a running request read the level of headphones that arrive`() = runTest {
        link.holdAnswers()
        tap(NoiseLevel.LOW)

        assertThat(controller.checkConnection()).isFalse()

        assertThat(state()).isEqualTo(connected(pending = NoiseLevel.LOW))
        link.answer()
    }

    @Test
    fun `forgets an earlier failure when the headphones come back`() = runTest {
        link.failure = IOException()
        controller.select(NoiseLevel.OFF)
        controller.checkConnection()
        assertThat(state()).isEqualTo(connected(problem = Problem.UNREACHABLE))

        directory.connected = null
        controller.checkConnection()
        directory.connected = QC35
        controller.checkConnection()

        assertThat(state()).isEqualTo(connected())
    }

    @Test
    fun `notices that the headphones have left when they do not answer`() = runTest {
        controller.checkConnection()
        directory.connected = null
        link.failure = IOException()

        controller.select(NoiseLevel.OFF)

        assertThat(drawings.last()).isEqualTo(NoiseState(problem = Problem.UNREACHABLE))
    }

    @Test
    fun `says nothing when a reading that nobody expects fails`() = runTest {
        memory.rememberLevel(NoiseLevel.OFF)
        link.failure = IOException()

        controller.refresh(isExpected = false)

        assertThat(state()).isEqualTo(connected())
    }

    @Test
    fun `explains a failure to a user who joins a reading that nobody expected`() = runTest {
        link.failure = IOException()
        link.holdAnswers()
        launch { controller.refresh(isExpected = false) }
        runCurrent()

        controller.refresh()
        link.answer()
        runCurrent()

        assertThat(state()).isEqualTo(connected(problem = Problem.UNREACHABLE))
        assertThat(link.reached).hasSize(1)
    }

    @Test
    fun `shows a tap before anything is sent`() = runTest {
        controller.announce(NoiseLevel.LOW)

        assertThat(drawings).containsExactly(connected(pending = NoiseLevel.LOW))
        assertThat(link.reached).isEmpty()
    }

    @Test
    fun `follows the connection of the chosen headphones`() = runTest {
        directory.devices = listOf(QC35, SPEAKER)
        directory.connected = SPEAKER
        controller.checkConnection()
        assertThat(state().isConnected).isFalse()

        controller.choose(SPEAKER)

        assertThat(state()).isEqualTo(connected(level = NoiseLevel.HIGH))
    }

    @Test
    fun `asks the chosen headphones even if a reading starts during the change`() = runTest {
        directory.devices = listOf(QC35, SPEAKER)
        val slowWriting = CompletableDeferred<Unit>()
        val memory = object : HeadphonesMemory by memory {
            override suspend fun choose(address: String) {
                slowWriting.await()
                this@NoiseControllerTest.memory.choose(address)
            }
        }
        val controller = NoiseController(directory, HeadphonesSelector(directory, memory), link, memory) {}
        launch { controller.choose(SPEAKER) }
        runCurrent()

        launch { controller.refresh(isExpected = false) }
        link.holdAnswers()
        runCurrent()
        slowWriting.complete(Unit)
        runCurrent()
        link.answer()
        runCurrent()

        assertThat(link.reached).containsExactly(QC35, SPEAKER).inOrder()
    }

    @Test
    fun `the last drawing shows the last state, even when drawing is slow`() = runTest {
        val slowDrawing = CompletableDeferred<Unit>()
        val controller = NoiseController(directory, HeadphonesSelector(directory, memory), link, memory) {
            if (it.pending == NoiseLevel.LOW) slowDrawing.await()
            drawings += it
        }
        launch { controller.announce(NoiseLevel.LOW) }
        runCurrent()

        launch { controller.select(NoiseLevel.OFF) }
        runCurrent()
        slowDrawing.complete(Unit)
        runCurrent()

        assertThat(drawings.last()).isEqualTo(connected(level = NoiseLevel.OFF))
    }

    private fun TestScope.tap(level: NoiseLevel) {
        launch { controller.select(level) }
        runCurrent()
    }
}
