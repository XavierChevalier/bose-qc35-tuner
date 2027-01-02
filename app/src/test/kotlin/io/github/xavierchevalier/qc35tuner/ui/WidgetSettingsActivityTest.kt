package io.github.xavierchevalier.qc35tuner.ui

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.TestApp
import io.github.xavierchevalier.qc35tuner.widget.PillPosition
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetSettingsActivityTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<TestApp>()

    /** As a home screen does, for the widget 7. */
    private fun open(): ActivityScenario<WidgetSettingsActivity> = ActivityScenario.launchActivityForResult(
        Intent(app, WidgetSettingsActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 7)
    )

    @Test
    fun `places the folded widget at once`() {
        open().use {
            compose.onNode(isSelected() and hasText("Center")).assertExists()

            compose.onNodeWithText("Right").performClick()
            compose.waitForIdle()

            compose.onNode(isSelected() and hasText("Right")).assertExists()
            assertThat(app.widgetSettings.pillPosition.value).isEqualTo(PillPosition.RIGHT)
        }
    }

    @Test
    fun `tells the home screen to keep the widget`() {
        open().use { scenario ->
            compose.onNodeWithText("Done").performClick()

            assertThat(scenario.result.resultCode).isEqualTo(Activity.RESULT_OK)
            assertThat(scenario.result.resultData.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)).isEqualTo(7)
        }
    }
}
