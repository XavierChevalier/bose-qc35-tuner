package io.github.xavierchevalier.qc35tuner.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.xavierchevalier.qc35tuner.AppContainer
import io.github.xavierchevalier.qc35tuner.headphones.Headphones
import io.github.xavierchevalier.qc35tuner.headphones.HeadphonesDirectory
import io.github.xavierchevalier.qc35tuner.headphones.HeadphonesSelector
import io.github.xavierchevalier.qc35tuner.headphones.NoiseController
import io.github.xavierchevalier.qc35tuner.headphones.NoiseState
import io.github.xavierchevalier.qc35tuner.headphones.Problem
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import io.github.xavierchevalier.qc35tuner.update.UpdateState
import io.github.xavierchevalier.qc35tuner.update.Updater
import io.github.xavierchevalier.qc35tuner.widget.PillPosition
import io.github.xavierchevalier.qc35tuner.widget.WidgetSettings
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the single screen of the app shows. */
sealed interface ScreenState {
    data object Loading : ScreenState

    data object PermissionNeeded : ScreenState

    data object BluetoothOff : ScreenState

    /** @param canCancel whether some headphones are already under control. */
    data class ChoosingHeadphones(val candidates: List<Headphones>, val canCancel: Boolean) : ScreenState

    data class Controlling(val headphones: Headphones, val noise: NoiseState) : ScreenState
}

class NoiseViewModel(
    private val directory: HeadphonesDirectory,
    private val selector: HeadphonesSelector,
    private val controller: NoiseController,
    private val widgetSettings: WidgetSettings,
    private val updater: Updater
) : ViewModel() {

    /** What stands between the user and the controls, checked each time the app comes to the front. */
    private sealed interface Setup {
        data object Unchecked : Setup

        data class Blocked(val problem: Problem) : Setup

        data class Choosing(val candidates: List<Headphones>, val canCancel: Boolean) : Setup

        data class Ready(val headphones: Headphones) : Setup
    }

    private val setup = MutableStateFlow<Setup>(Setup.Unchecked)

    val state: StateFlow<ScreenState> = combine(setup, controller.state, ::toScreenState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ScreenState.Loading)

    /** Null until it is read. */
    val pillPosition: StateFlow<PillPosition?> = widgetSettings.pillPosition
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val update: StateFlow<UpdateState> = updater.state

    /** Permissions, Bluetooth, pairings and the level can all change while the app is in the background. */
    fun onResume() {
        viewModelScope.launch { updater.check() }
        val current = setup.value
        if (current is Setup.Choosing && current.canCancel) chooseAgain() else returnToControls()
    }

    fun returnToControls() = launchToTheEnd {
        val before = setup.value
        controller.checkConnection()
        // Android can take two seconds to answer. The user may have done something else meanwhile.
        if (setup.compareAndSet(before, check()) && setup.value is Setup.Ready) controller.refresh()
    }

    fun select(level: NoiseLevel) = launchToTheEnd { controller.select(level) }

    fun movePill(position: PillPosition) = launchToTheEnd {
        widgetSettings.movePill(position)
        controller.redraw()
    }

    fun update() = launchToTheEnd { updater.update() }

    fun chooseAgain() {
        setup.value = directory.blocker()?.let(Setup::Blocked)
            ?: Setup.Choosing(directory.paired(), canCancel = true)
    }

    fun choose(headphones: Headphones) = launchToTheEnd {
        setup.value = Setup.Ready(headphones)
        controller.choose(headphones)
    }

    /** Closing the screen does not stop what it started: the widget shows the result too. */
    private fun launchToTheEnd(action: suspend () -> Unit) {
        viewModelScope.launch { withContext(NonCancellable) { action() } }
    }

    private suspend fun check(): Setup {
        directory.blocker()?.let { return Setup.Blocked(it) }
        return selector.current()?.let(Setup::Ready) ?: Setup.Choosing(directory.paired(), canCancel = false)
    }

    private fun toScreenState(setup: Setup, noise: NoiseState): ScreenState = when (setup) {
        Setup.Unchecked -> ScreenState.Loading

        is Setup.Blocked -> setup.problem.toScreenState()

        is Setup.Choosing -> ScreenState.ChoosingHeadphones(setup.candidates, setup.canCancel)

        is Setup.Ready -> when (noise.problem) {
            Problem.PERMISSION_MISSING, Problem.BLUETOOTH_OFF -> noise.problem.toScreenState()
            else -> ScreenState.Controlling(setup.headphones, noise)
        }
    }

    private fun Problem.toScreenState(): ScreenState =
        if (this == Problem.PERMISSION_MISSING) ScreenState.PermissionNeeded else ScreenState.BluetoothOff

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                NoiseViewModel(
                    container.directory,
                    container.selector,
                    container.controller,
                    container.widgetSettings,
                    container.updater
                )
            }
        }
    }
}
