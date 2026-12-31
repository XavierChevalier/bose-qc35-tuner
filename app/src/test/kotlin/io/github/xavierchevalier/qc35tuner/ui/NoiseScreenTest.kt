package io.github.xavierchevalier.qc35tuner.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.QC35
import io.github.xavierchevalier.qc35tuner.SPEAKER
import io.github.xavierchevalier.qc35tuner.headphones.Headphones
import io.github.xavierchevalier.qc35tuner.headphones.NoiseState
import io.github.xavierchevalier.qc35tuner.headphones.Problem
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import io.github.xavierchevalier.qc35tuner.update.UpdateState
import io.github.xavierchevalier.qc35tuner.update.Version
import io.github.xavierchevalier.qc35tuner.widget.PillPosition
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
class NoiseScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun setUp() {
        // The wave never stops moving: without this, tests would wait for it forever.
        compose.mainClock.autoAdvance = false
    }

    @Test
    fun `marks the confirmed level and sends the tapped one`() {
        val selections = mutableListOf<NoiseLevel>()
        show(controlling(NoiseState(level = NoiseLevel.HIGH)), NoiseScreenActions(onSelect = selections::add))

        level("High").assertIsSelected()
        level("Low").assertIsNotSelected()
        compose.onNodeWithText("Outside noise is reduced to a minimum").assertIsDisplayed()

        level("Off").performClick()

        assertThat(selections).containsExactly(NoiseLevel.OFF)
    }

    @Test
    fun `marks the pending level instead of the previous one`() {
        show(controlling(NoiseState(level = NoiseLevel.HIGH, pending = NoiseLevel.LOW)))

        level("Low").assertIsSelected()
        level("High").assertIsNotSelected()
        compose.onNodeWithText("Applying…").assertIsDisplayed()
    }

    @Test
    fun `explains a failure and offers to retry`() {
        var retries = 0
        show(
            controlling(NoiseState(problem = Problem.UNREACHABLE)),
            NoiseScreenActions(onRetry = { retries++ })
        )

        compose.onNodeWithText("Out of reach").assertIsDisplayed()
        compose.onNodeWithText("Retry").performClick()

        assertThat(retries).isEqualTo(1)
    }

    @Test
    @Config(qualifiers = "w640dp-h320dp-land")
    fun `keeps the retry button within reach on a phone in landscape`() {
        var retries = 0
        show(controlling(NoiseState(problem = Problem.UNREACHABLE)), NoiseScreenActions(onRetry = { retries++ }))

        compose.onNodeWithText("Retry").performScrollTo().assertIsDisplayed().performClick()

        assertThat(retries).isEqualTo(1)
    }

    @Test
    fun `says that it is connecting while the level is unknown`() {
        show(controlling(NoiseState(isReading = true)))

        compose.onNodeWithText("Connecting…").assertIsDisplayed()
    }

    @Test
    fun `lets the user pick headphones`() {
        val picked = mutableListOf<Headphones>()
        show(
            ScreenState.ChoosingHeadphones(listOf(QC35, SPEAKER), canCancel = false),
            NoiseScreenActions(onChoose = picked::add)
        )

        compose.onNodeWithText(SPEAKER.name).performClick()

        assertThat(picked).containsExactly(SPEAKER)
    }

    @Test
    fun `offers to pair other headphones than the listed ones`() {
        var openings = 0
        show(
            ScreenState.ChoosingHeadphones(listOf(SPEAKER), canCancel = false),
            NoiseScreenActions(onOpenBluetoothSettings = { openings++ })
        )

        compose.onNodeWithText("Bluetooth settings").performClick()

        assertThat(openings).isEqualTo(1)
    }

    @Test
    fun `offers to change headphones`() {
        var changes = 0
        show(controlling(NoiseState()), NoiseScreenActions(onChooseAgain = { changes++ }))

        compose.onNodeWithContentDescription("Bose QC35 II, change headphones").performClick()

        assertThat(changes).isEqualTo(1)
    }

    @Test
    fun `offers the widget only when it can be added`() {
        var additions = 0
        show(controlling(NoiseState()), NoiseScreenActions(onAddWidget = { additions++ }))

        compose.onNodeWithText("Add the widget").performClick()

        assertThat(additions).isEqualTo(1)
    }

    @Test
    fun `hides the widget button otherwise`() {
        show(controlling(NoiseState()))

        compose.onNodeWithText("Add the widget").assertDoesNotExist()
    }

    @Test
    fun `lets the user place the folded widget`() {
        val positions = mutableListOf<PillPosition>()
        show(controlling(NoiseState()), NoiseScreenActions(onMovePill = positions::add), PillPosition.CENTER)
        level("Center").assertIsSelected()

        level("Left").performScrollTo().performClick()
        level("Right").performClick()

        assertThat(positions).containsExactly(PillPosition.LEFT, PillPosition.RIGHT).inOrder()
    }

    @Test
    fun `does not speak of the folded widget when there is none`() {
        show(controlling(NoiseState()))

        compose.onNodeWithText("Position of the folded widget").assertDoesNotExist()
    }

    @Test
    fun `tells how the update goes`() {
        val version = Version(1, 1, 0)
        var update by mutableStateOf<UpdateState>(UpdateState.None)
        var updates = 0

        fun change(next: UpdateState) {
            update = next
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(100)
        }
        compose.setContent {
            TunerTheme {
                NoiseScreen(controlling(NoiseState()), NoiseScreenActions(onUpdate = { updates++ }), update = update)
            }
        }
        compose.onNodeWithText("Update", substring = true).assertDoesNotExist()

        change(UpdateState.Available(version))
        compose.onNodeWithText("Update to 1.1.0").performScrollTo().performClick()
        change(UpdateState.Downloading(version, 40))
        compose.onNodeWithText("Downloading… 40%").assertIsNotEnabled()
        change(UpdateState.Available(version, hasFailed = true))
        compose.onNodeWithText("Download failed. Try again").performClick()
        change(UpdateState.Downloaded(version))
        compose.onNodeWithText("Install 1.1.0").performClick()

        assertThat(updates).isEqualTo(3)
    }

    @Test
    fun `asks for the permission`() {
        var requests = 0
        show(ScreenState.PermissionNeeded, NoiseScreenActions(onAllow = { requests++ }))

        compose.onNodeWithText("Allow").performClick()

        assertThat(requests).isEqualTo(1)
    }

    @Test
    fun `offers the settings of the app once Android no longer asks`() {
        var openings = 0
        show(ScreenState.PermissionNeeded, NoiseScreenActions(onOpenAppSettings = { openings++ }))

        compose.onNodeWithText("Open the settings").performClick()

        assertThat(openings).isEqualTo(1)
    }

    @Test
    fun `offers to turn Bluetooth on`() {
        var requests = 0
        show(ScreenState.BluetoothOff, NoiseScreenActions(onEnableBluetooth = { requests++ }))

        compose.onNodeWithText("Turn on").performClick()

        assertThat(requests).isEqualTo(1)
    }

    @Test
    fun `sends to the Bluetooth settings when nothing is paired`() {
        var openings = 0
        show(
            ScreenState.ChoosingHeadphones(emptyList(), canCancel = false),
            NoiseScreenActions(onOpenBluetoothSettings = { openings++ })
        )

        compose.onNodeWithText("Bluetooth settings").performClick()

        assertThat(openings).isEqualTo(1)
    }

    private fun show(
        state: ScreenState,
        actions: NoiseScreenActions = NoiseScreenActions(),
        pillPosition: PillPosition? = null
    ) {
        compose.setContent { TunerTheme { NoiseScreen(state, actions, pillPosition = pillPosition) } }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun controlling(noise: NoiseState) = ScreenState.Controlling(QC35, noise)

    private fun level(name: String) = compose.onNode(isSelectable() and hasText(name))
}
