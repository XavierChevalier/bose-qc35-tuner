package io.github.xavierchevalier.qc35tuner.ui

import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.xavierchevalier.qc35tuner.QC35
import io.github.xavierchevalier.qc35tuner.SPEAKER
import io.github.xavierchevalier.qc35tuner.headphones.NoiseState
import io.github.xavierchevalier.qc35tuner.headphones.Problem
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import io.github.xavierchevalier.qc35tuner.update.UpdateState
import io.github.xavierchevalier.qc35tuner.update.Version
import io.github.xavierchevalier.qc35tuner.widget.PillPosition
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Fails when a screen cannot be drawn. With `-Pscreenshots`, saves the pictures in docs/screenshots. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "fr-w411dp-h891dp-xhdpi")
class ScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun high() = capture("high", controlling(NoiseState(level = NoiseLevel.HIGH)), hasWidgetButton = true)

    @Test
    fun withWidget() = capture(
        "widget-position",
        controlling(NoiseState(level = NoiseLevel.HIGH)),
        pillPosition = PillPosition.RIGHT
    )

    @Test
    fun update() = capture(
        "update",
        controlling(NoiseState(level = NoiseLevel.HIGH)),
        pillPosition = PillPosition.CENTER,
        update = UpdateState.Available(Version(1, 1, 0))
    )

    @Test
    fun low() = capture("low", controlling(NoiseState(level = NoiseLevel.LOW)))

    @Test
    fun offInTheDark() = capture("off-dark", controlling(NoiseState(level = NoiseLevel.OFF)), dark = true)

    @Test
    fun applying() = capture("applying", controlling(NoiseState(NoiseLevel.HIGH, pending = NoiseLevel.LOW)))

    @Test
    fun unreachable() = capture("unreachable", controlling(NoiseState(problem = Problem.UNREACHABLE)))

    @Test
    fun permission() = capture("permission", ScreenState.PermissionNeeded)

    @Test
    fun choosing() = capture("choosing", ScreenState.ChoosingHeadphones(listOf(QC35, SPEAKER), canCancel = false))

    @Test
    @Config(qualifiers = "fr-w640dp-h320dp-land-xhdpi")
    fun landscape() = capture("landscape", controlling(NoiseState(level = NoiseLevel.LOW)))

    @Test
    @Config(qualifiers = "fr-w640dp-h320dp-land-xhdpi")
    fun landscapeProblem() = capture("landscape-problem", controlling(NoiseState(problem = Problem.UNREACHABLE)))

    @Test
    @Config(qualifiers = "fr-w320dp-h534dp-xhdpi", fontScale = 2f)
    fun smallScreenLargeText() = capture("large-text", controlling(NoiseState(level = NoiseLevel.OFF)))

    private fun capture(
        name: String,
        state: ScreenState,
        dark: Boolean = false,
        hasWidgetButton: Boolean = false,
        pillPosition: PillPosition? = PillPosition.CENTER,
        update: UpdateState = UpdateState.None
    ) {
        compose.mainClock.autoAdvance = false
        val actions = NoiseScreenActions(onAddWidget = {}.takeIf { hasWidgetButton })
        compose.setContent {
            TunerTheme(dark = dark, dynamic = false) {
                NoiseScreen(state, actions, pillPosition = pillPosition, update = update)
            }
        }
        compose.mainClock.advanceTimeBy(5_000)
        // Roborazzi draws nothing unless it records.
        compose.onRoot().captureToImage()
        compose.onRoot().captureRoboImage("$FOLDER/$name.png")
    }

    private fun controlling(noise: NoiseState) = ScreenState.Controlling(QC35, noise)

    private companion object {
        const val FOLDER = "../docs/screenshots"
    }
}
