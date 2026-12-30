package io.github.xavierchevalier.qc35tuner.widget

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.glance.GlanceTheme
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.testing.unit.GlanceAppWidgetUnitTest
import androidx.glance.appwidget.testing.unit.hasRunCallbackClickAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasContentDescriptionEqualTo
import androidx.glance.testing.unit.hasStartActivityClickAction
import androidx.glance.testing.unit.hasTextEqualTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.xavierchevalier.qc35tuner.headphones.NoiseState
import io.github.xavierchevalier.qc35tuner.headphones.Problem
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import io.github.xavierchevalier.qc35tuner.ui.MainActivity
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NoiseWidgetTest {

    @Test
    fun `each button applies its own level`() = widget(NoiseState(level = NoiseLevel.HIGH)) {
        mapOf("High" to NoiseLevel.HIGH, "Low" to NoiseLevel.LOW, "Off" to NoiseLevel.OFF).forEach { (name, level) ->
            onNode(hasContentDescriptionEqualTo("Noise cancelling: $name")).assert(
                hasRunCallbackClickAction<SelectLevelAction>(
                    actionParametersOf(SelectLevelAction.LEVEL to level.name)
                )
            )
        }
    }

    @Test
    fun `shows names only when there is room`() {
        widget(NoiseState(), NoiseWidget.COMPACT) { onNode(hasTextEqualTo("High")).assertDoesNotExist() }
        widget(NoiseState(), NoiseWidget.REGULAR) { onNode(hasTextEqualTo("High")).assertExists() }
    }

    @Test
    fun `shows what it controls when it is tall`() {
        widget(NoiseState(), NoiseWidget.REGULAR) { onNode(hasTextEqualTo("Noise cancelling")).assertDoesNotExist() }
        widget(NoiseState(), NoiseWidget.TALL) { onNode(hasTextEqualTo("Noise cancelling")).assertExists() }
    }

    @Test
    fun `lets the user try again after a failure`() = widget(
        NoiseState(problem = Problem.UNREACHABLE)
    ) {
        onNode(hasTextEqualTo("Headphones out of reach")).assertExists()
        onNode(hasContentDescriptionEqualTo("Noise cancelling: Off")).assert(
            hasRunCallbackClickAction<SelectLevelAction>(
                actionParametersOf(SelectLevelAction.LEVEL to NoiseLevel.OFF.name)
            )
        )
    }

    @Test
    fun `opens the app for what only the app can solve`() {
        listOf(Problem.PERMISSION_MISSING, Problem.BLUETOOTH_OFF, Problem.NO_HEADPHONES).forEach { problem ->
            widget(NoiseState(problem = problem)) {
                onNode(hasContentDescriptionEqualTo("Noise cancelling: Off"))
                    .assert(hasStartActivityClickAction<MainActivity>())
            }
        }
    }

    private fun widget(
        state: NoiseState,
        size: DpSize = NoiseWidget.REGULAR,
        test: GlanceAppWidgetUnitTest.() -> Unit
    ) = runGlanceAppWidgetUnitTest {
        setContext(ApplicationProvider.getApplicationContext<Context>())
        setAppWidgetSize(size)
        provideComposable { GlanceTheme { NoiseWidgetContent(state) } }
        test()
    }
}
