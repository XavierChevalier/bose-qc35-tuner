package io.github.xavierchevalier.qc35tuner.headphones

import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.FakeDirectory
import io.github.xavierchevalier.qc35tuner.FakeLink
import io.github.xavierchevalier.qc35tuner.FakeMemory
import io.github.xavierchevalier.qc35tuner.QC35
import io.github.xavierchevalier.qc35tuner.protocol.BmapAddress
import io.github.xavierchevalier.qc35tuner.protocol.BmapException
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import java.io.IOException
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
    private var redraws = 0
    private val controller =
        NoiseController(directory, HeadphonesSelector(directory, memory), link, memory) { redraws++ }

    private suspend fun state() = controller.state.first()

    @Test
    fun `knows nothing at first`() = runTest {
        assertThat(state()).isEqualTo(NoiseState(level = null, pending = null, problem = null))
    }

    @Test
    fun `applies the selected level and remembers it`() = runTest {
        controller.select(NoiseLevel.LOW)

        assertThat(link.applied).containsExactly(NoiseLevel.LOW)
        assertThat(link.reached).containsExactly(QC35)
        assertThat(state()).isEqualTo(NoiseState(level = NoiseLevel.LOW))
    }

    @Test
    fun `shows the level as pending until the headphones answer`() = runTest {
        link.holdAnswers()

        launch { controller.select(NoiseLevel.OFF) }
        runCurrent()
        assertThat(state()).isEqualTo(NoiseState(pending = NoiseLevel.OFF))
        assertThat(redraws).isEqualTo(1)

        link.answer()
        runCurrent()
        assertThat(state()).isEqualTo(NoiseState(level = NoiseLevel.OFF))
        assertThat(redraws).isEqualTo(2)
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
        assertThat(state()).isEqualTo(NoiseState(level = NoiseLevel.OFF))
    }

    @Test
    fun `is not left pending when it is cancelled`() = runTest {
        link.holdAnswers()
        val selection = launch { controller.select(NoiseLevel.OFF) }
        runCurrent()

        selection.cancelAndJoin()

        assertThat(state()).isEqualTo(NoiseState())
    }

    @Test
    fun `reads the level changed from the headphones`() = runTest {
        controller.select(NoiseLevel.HIGH)
        link.level = NoiseLevel.LOW

        controller.refresh()

        assertThat(state().level).isEqualTo(NoiseLevel.LOW)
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

            assertThat(state()).isEqualTo(NoiseState(problem = problem))
        }
    }

    @Test
    fun `recovers after a failure`() = runTest {
        link.failure = IOException()
        controller.select(NoiseLevel.OFF)
        link.failure = null

        controller.select(NoiseLevel.OFF)

        assertThat(state()).isEqualTo(NoiseState(level = NoiseLevel.OFF))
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
    fun `forgets the level when its headphones disconnect`() = runTest {
        controller.select(NoiseLevel.OFF)

        controller.onDisconnected("00:00:00:00:00:00")
        assertThat(state().level).isEqualTo(NoiseLevel.OFF)

        controller.onDisconnected(QC35.address)
        assertThat(state().level).isNull()
    }

    private fun TestScope.tap(level: NoiseLevel) {
        launch { controller.select(level) }
        runCurrent()
    }
}
