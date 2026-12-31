package io.github.xavierchevalier.qc35tuner.ui

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.TestApp
import io.github.xavierchevalier.qc35tuner.container
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import io.github.xavierchevalier.qc35tuner.update.Release
import io.github.xavierchevalier.qc35tuner.update.Version
import io.github.xavierchevalier.qc35tuner.widget.NoiseWidgetReceiver
import io.github.xavierchevalier.qc35tuner.widget.PillPosition
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** The other tests replace the activity: this one checks that the real one links the screen to the headphones. */
@RunWith(AndroidJUnit4::class)
class MainActivityTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    /** The background is animated for ever. */
    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
        advance()
    }

    @Test
    fun `changes the level`() {
        compose.onNode(isSelected() and hasText("High")).assertExists()

        compose.onNodeWithText("Off").performClick()
        advance()

        compose.onNode(isSelected() and hasText("Off")).assertExists()
        assertThat((compose.activity.application as TestApp).link.applied).containsExactly(NoiseLevel.OFF)
    }

    @Test
    fun `places the folded widget, once there is one`() {
        compose.onNodeWithText("Left").assertDoesNotExist()
        val app = compose.activity.application as TestApp
        val receiver = ComponentName(app, NoiseWidgetReceiver::class.java)
        shadowOf(AppWidgetManager.getInstance(app))
            .addBoundWidget(1, AppWidgetProviderInfo().apply { provider = receiver })
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        advance()

        compose.onNodeWithText("Left").performScrollTo().performClick()
        advance()

        compose.onNode(isSelected() and hasText("Left")).assertExists()
        assertThat(app.widgetSettings.pillPosition.value).isEqualTo(PillPosition.LEFT)
    }

    @Test
    fun `installs the new version of the app`() {
        val app = compose.activity.application as TestApp
        app.releases.latest = Release(Version(1, 1, 0), "url", 1)
        app.now += 24 * 60 * 60 * 1000L
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        advance()

        compose.onNodeWithText("Update to 1.1.0").performScrollTo().performClick()
        advance()

        assertThat(app.installed).containsExactly("1.1.0")
        compose.onNodeWithText("Install 1.1.0").assertExists()
    }

    @Test
    fun `comes back from the choice of headphones with the Back button`() {
        compose.onNodeWithContentDescription("Bose QC35 II, change headphones").performClick()
        advance()
        compose.onNodeWithText("Which headphones?").assertExists()

        compose.activity.onBackPressedDispatcher.onBackPressed()
        advance()

        compose.onNode(isSelected() and hasText("High")).assertExists()
    }

    /** Lets the view model answer, then the screen change. */
    private fun advance() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
    }
}
