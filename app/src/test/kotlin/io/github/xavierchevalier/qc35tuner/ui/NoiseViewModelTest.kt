package io.github.xavierchevalier.qc35tuner.ui

import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.AppContainer
import io.github.xavierchevalier.qc35tuner.FakeDirectory
import io.github.xavierchevalier.qc35tuner.FakeLink
import io.github.xavierchevalier.qc35tuner.FakeMemory
import io.github.xavierchevalier.qc35tuner.QC35
import io.github.xavierchevalier.qc35tuner.SPEAKER
import io.github.xavierchevalier.qc35tuner.headphones.NoiseState
import io.github.xavierchevalier.qc35tuner.headphones.Problem
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NoiseViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val directory = FakeDirectory()
    private val memory = FakeMemory()
    private val link = FakeLink(level = NoiseLevel.HIGH)
    private val viewModel by lazy {
        AppContainer(directory, memory, link, onStateChanged = {})
            .run { NoiseViewModel(directory, memory, selector, controller) }
    }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `shows the level of the headphones on opening`() = observing {
        assertThat(viewModel.state.value).isEqualTo(ScreenState.Loading)

        viewModel.onResume()

        assertThat(viewModel.state.value)
            .isEqualTo(ScreenState.Controlling(QC35, NoiseState(level = NoiseLevel.HIGH)))
    }

    @Test
    fun `applies the selected level`() = observing {
        viewModel.onResume()

        viewModel.select(NoiseLevel.OFF)

        assertThat(link.level).isEqualTo(NoiseLevel.OFF)
        assertThat(viewModel.state.value)
            .isEqualTo(ScreenState.Controlling(QC35, NoiseState(level = NoiseLevel.OFF)))
    }

    @Test
    fun `asks for the permission, then for Bluetooth`() = observing {
        directory.problem = Problem.PERMISSION_MISSING
        viewModel.onResume()
        assertThat(viewModel.state.value).isEqualTo(ScreenState.PermissionNeeded)

        directory.problem = Problem.BLUETOOTH_OFF
        viewModel.onResume()
        assertThat(viewModel.state.value).isEqualTo(ScreenState.BluetoothOff)

        directory.problem = null
        viewModel.onResume()
        assertThat(viewModel.state.value).isInstanceOf(ScreenState.Controlling::class.java)
    }

    @Test
    fun `notices Bluetooth being turned off while it is open`() = observing {
        viewModel.onResume()
        directory.problem = Problem.BLUETOOTH_OFF

        viewModel.select(NoiseLevel.LOW)

        assertThat(viewModel.state.value).isEqualTo(ScreenState.BluetoothOff)
    }

    @Test
    fun `lets the user choose when it cannot guess`() = observing {
        directory.devices = listOf(SPEAKER)
        viewModel.onResume()
        assertThat(viewModel.state.value)
            .isEqualTo(ScreenState.ChoosingHeadphones(listOf(SPEAKER), canCancel = false))

        viewModel.choose(SPEAKER)

        assertThat(memory.chosenAddress.value).isEqualTo(SPEAKER.address)
        assertThat(viewModel.state.value)
            .isEqualTo(ScreenState.Controlling(SPEAKER, NoiseState(level = NoiseLevel.HIGH)))
    }

    @Test
    fun `can change headphones, or change its mind`() = observing {
        directory.devices = listOf(QC35, SPEAKER)
        viewModel.onResume()

        viewModel.chooseAgain()
        assertThat(viewModel.state.value)
            .isEqualTo(ScreenState.ChoosingHeadphones(listOf(QC35, SPEAKER), canCancel = true))

        viewModel.onResume()
        assertThat(viewModel.state.value).isInstanceOf(ScreenState.Controlling::class.java)
    }

    @Test
    fun `stays on the controls when the headphones are out of reach`() = observing {
        link.failure = IOException()

        viewModel.onResume()

        assertThat(viewModel.state.value)
            .isEqualTo(ScreenState.Controlling(QC35, NoiseState(problem = Problem.UNREACHABLE)))
    }

    private fun observing(test: suspend TestScope.() -> Unit) = runTest(dispatcher) {
        backgroundScope.launch { viewModel.state.collect {} }
        test()
    }
}
