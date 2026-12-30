package io.github.xavierchevalier.qc35tuner.widget

import android.content.Context
import android.view.View.MeasureSpec
import android.widget.FrameLayout
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.view.drawToBitmap
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.headphones.NoiseState
import io.github.xavierchevalier.qc35tuner.headphones.Problem
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Inflates the widget as a launcher does. With `-Pscreenshots`, saves the pictures in docs/screenshots. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "fr-xhdpi")
class WidgetScreenshotTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun compact() = capture("widget-compact", NoiseState(level = NoiseLevel.OFF), NoiseWidget.COMPACT)

    @Test
    fun regular() = capture("widget-regular", NoiseState(level = NoiseLevel.HIGH), DpSize(260.dp, 72.dp))

    @Test
    fun tall() = capture("widget-tall", NoiseState(level = NoiseLevel.LOW), DpSize(260.dp, 104.dp))

    @Test
    fun problem() = capture("widget-problem", NoiseState(problem = Problem.UNREACHABLE), DpSize(260.dp, 104.dp))

    @Test
    fun problemWithLittleRoom() =
        capture("widget-compact-problem", NoiseState(problem = Problem.UNREACHABLE), NoiseWidget.COMPACT)

    @Test
    @Config(sdk = [30])
    fun beforeAndroid12() = capture("widget-android-11", NoiseState(level = NoiseLevel.HIGH), DpSize(260.dp, 72.dp))

    private fun capture(name: String, state: NoiseState, size: DpSize) {
        val remoteViews = runBlocking {
            GlanceRemoteViews().compose(context, size) { NoiseWidgetTheme { NoiseWidgetContent(state) } }.remoteViews
        }
        val parent = FrameLayout(context)
        val density = context.resources.displayMetrics.density
        val width = (size.width.value * density).toInt()
        val height = (size.height.value * density).toInt()
        parent.addView(remoteViews.apply(context, parent), width, height)
        parent.measure(
            MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
        )
        parent.layout(0, 0, width, height)

        assertThat(parent.childCount).isEqualTo(1)
        parent.drawToBitmap().captureRoboImage("../docs/screenshots/$name.png")
    }
}
