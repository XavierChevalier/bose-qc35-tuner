package io.github.xavierchevalier.qc35tuner.ui

import androidx.lifecycle.ViewModelStore
import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.AppContainer
import io.github.xavierchevalier.qc35tuner.FakeDirectory
import io.github.xavierchevalier.qc35tuner.FakeLink
import io.github.xavierchevalier.qc35tuner.FakeMemory
import io.github.xavierchevalier.qc35tuner.FakeReleases
import io.github.xavierchevalier.qc35tuner.FakeWidgetSettings
import io.github.xavierchevalier.qc35tuner.QC35
import io.github.xavierchevalier.qc35tuner.SPEAKER
import io.github.xavierchevalier.qc35tuner.connected
import io.github.xavierchevalier.qc35tuner.headphones.NoiseState
import io.github.xavierchevalier.qc35tuner.headphones.Problem
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import io.github.xavierchevalier.qc35tuner.update.Release
import io.github.xavierchevalier.qc35tuner.update.UpdateState
import io.github.xavierchevalier.qc35tuner.update.Updater
import io.github.xavierchevalier.qc35tuner.update.Version
import io.github.xavierchevalier.qc35tuner.widget.PillPosition
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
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
    private val widgetSettings = FakeWidgetSettings()
    private val releases = FakeReleases()
    private val updater = Updater(Version(1, 0, 0), releases, {}, File("unused"), { 0 })

    /** Where the pill was each time the widget was drawn. */
    private val drawnAt = mutableListOf<PillPosition>()
    private val viewModel by lazy {
        AppContainer(
            directory,
            memory,
            widgetSettings,
            updater,
            link,
            onStateChanged = { drawnAt += widgetSettings.pillPosition.value }
        )
            .run { NoiseViewModel(directory, selector, controller, widgetSettings, updater) }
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
            .isEqualTo(ScreenState.Controlling(QC35, connected(level = NoiseLevel.HIGH)))
    }

    @Test
    fun `applies the selected level`() = observing {
        viewModel.onResume()

        viewModel.select(NoiseLevel.OFF)

        assertThat(link.level).isEqualTo(NoiseLevel.OFF)
        assertThat(viewModel.state.value)
            .isEqualTo(ScreenState.Controlling(QC35, connected(level = NoiseLevel.OFF)))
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

        viewModel.returnToControls()
        assertThat(viewModel.state.value).isInstanceOf(ScreenState.Controlling::class.java)
    }

    @Test
    fun `keeps the choice open, up to date, when the app comes back to the front`() = observing {
        viewModel.onResume()
        viewModel.chooseAgain()
        directory.devices = listOf(QC35, SPEAKER)

        viewModel.onResume()

        assertThat(viewModel.state.value)
            .isEqualTo(ScreenState.ChoosingHeadphones(listOf(QC35, SPEAKER), canCancel = true))
    }

    @Test
    fun `does not pretend that nothing is paired when Bluetooth is off`() = observing {
        viewModel.onResume()
        directory.problem = Problem.BLUETOOTH_OFF

        viewModel.chooseAgain()

        assertThat(viewModel.state.value).isEqualTo(ScreenState.BluetoothOff)
    }

    @Test
    fun `leaves the permission screen as soon as the permission is granted`() = observing {
        directory.problem = Problem.PERMISSION_MISSING
        viewModel.onResume()
        viewModel.select(NoiseLevel.LOW)
        directory.problem = null
        link.holdAnswers()

        viewModel.onResume()

        assertThat(viewModel.state.value).isEqualTo(ScreenState.Controlling(QC35, connected(isReading = true)))
        link.answer()
    }

    @Test
    fun `applies the tapped level even if the screen closes at once`() = observing {
        val store = ViewModelStore().apply { put("screen", viewModel) }
        link.holdAnswers()
        viewModel.select(NoiseLevel.OFF)

        store.clear()
        link.answer()

        assertThat(link.applied).containsExactly(NoiseLevel.OFF)
    }

    @Test
    fun `moves the pill of the widget at once`() = observing {
        backgroundScope.launch { viewModel.pillPosition.collect {} }

        viewModel.movePill(PillPosition.RIGHT)

        assertThat(viewModel.pillPosition.value).isEqualTo(PillPosition.RIGHT)
        assertThat(drawnAt).containsExactly(PillPosition.RIGHT)
    }

    @Test
    fun `looks for a new version of the app when it is opened`() = observing {
        releases.latest = Release(Version(1, 1, 0), "url", 1)

        viewModel.onResume()

        assertThat(viewModel.update.value).isEqualTo(UpdateState.Available(Version(1, 1, 0)))
    }

    @Test
    fun `finishes changing headphones even if the screen closes at once`() = observing {
        val store = ViewModelStore().apply { put("screen", viewModel) }
        directory.devices = listOf(QC35, SPEAKER)
        directory.slowAnswer = CompletableDeferred()
        viewModel.choose(SPEAKER)

        store.clear()
        directory.slowAnswer?.complete(Unit)

        assertThat(link.reached).containsExactly(SPEAKER)
    }

    /** The widget counts on this reading. */
    @Test
    fun `finishes reading the level even if the screen closes at once`() = observing {
        val store = ViewModelStore().apply { put("screen", viewModel) }
        link.holdAnswers()
        viewModel.onResume()

        store.clear()
        link.answer()

        assertThat(memory.level.value).isEqualTo(NoiseLevel.HIGH)
    }

    @Test
    fun `does not close the choice when Android is slow to answer`() = observing {
        viewModel.onResume()
        directory.slowAnswer = CompletableDeferred()
        viewModel.onResume()
        viewModel.chooseAgain()

        directory.slowAnswer?.complete(Unit)

        assertThat(viewModel.state.value)
            .isEqualTo(ScreenState.ChoosingHeadphones(listOf(QC35), canCancel = true))
    }

    @Test
    fun `stays on the controls when the headphones are out of reach`() = observing {
        link.failure = IOException()

        viewModel.onResume()

        assertThat(viewModel.state.value)
            .isEqualTo(ScreenState.Controlling(QC35, connected(problem = Problem.UNREACHABLE)))
    }

    private fun observing(test: suspend TestScope.() -> Unit) = runTest(dispatcher) {
        backgroundScope.launch { viewModel.state.collect {} }
        test()
    }
}
