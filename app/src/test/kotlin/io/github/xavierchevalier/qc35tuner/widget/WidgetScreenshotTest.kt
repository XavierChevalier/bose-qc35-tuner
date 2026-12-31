package io.github.xavierchevalier.qc35tuner.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.graphics.createBitmap
import androidx.core.util.SizeFCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.xavierchevalier.qc35tuner.R
import io.github.xavierchevalier.qc35tuner.connected
import io.github.xavierchevalier.qc35tuner.headphones.NoiseState
import io.github.xavierchevalier.qc35tuner.headphones.Problem
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Fails when the widget cannot be drawn. With `-Pscreenshots`, saves the pictures in docs/screenshots. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "fr-w411dp-h891dp-xhdpi", shadows = [RealAppWidgetHostView::class])
class WidgetScreenshotTest {
    private val widget = NoiseWidget(ApplicationProvider.getApplicationContext())

    @Test
    fun pill() = capture("widget-pill", NoiseState())

    @Test
    fun icons() = capture("widget-icons", connected(level = NoiseLevel.OFF), widget.icons)

    @Test
    fun iconsWithProblem() = capture("widget-icons-problem", connected(problem = Problem.UNREACHABLE), widget.icons)

    @Test
    fun names() = capture("widget-names", connected(level = NoiseLevel.HIGH))

    @Test
    fun namesOnTwoCells() = capture("widget-names-small", connected(level = NoiseLevel.HIGH), widget.names)

    @Test
    @Config(qualifiers = "+night")
    fun namesInTheDark() = capture("widget-names-dark", connected(level = NoiseLevel.LOW))

    @Test
    fun problem() = capture("widget-problem", connected(problem = Problem.UNREACHABLE))

    @Test
    fun title() = capture("widget-title", connected(level = NoiseLevel.HIGH), widget.namesAndTitle)

    @Test
    @Config(sdk = [30])
    fun beforeAndroid12() = capture("widget-android-11", connected(level = NoiseLevel.HIGH))

    /** In the list of widgets of the launcher. */
    @Test
    fun preview() {
        val screen = HomeScreen(REGULAR)
        screen.show(R.layout.widget_preview)
        screen.picture().captureRoboImage("$FOLDER/widget-preview.png")
    }

    @Test
    fun unfolding() = film("widget-unfolding", PillPosition.CENTER)

    @Test
    fun unfoldingFromTheLeft() = film("widget-unfolding-left", PillPosition.LEFT)

    private fun film(name: String, pillPosition: PillPosition) {
        val screen = HomeScreen(REGULAR)
        screen.show(NoiseState(), pillPosition)
        screen.settle()
        val pictures = mutableListOf(screen.picture())
        screen.show(connected(level = NoiseLevel.HIGH), pillPosition)
        repeat(5) {
            screen.advance(80)
            pictures += screen.picture()
        }
        pictures.inColumns(2).captureRoboImage("$FOLDER/$name.png")
    }

    private fun capture(name: String, state: NoiseState, size: SizeFCompat = REGULAR) {
        val screen = HomeScreen(size)
        screen.show(state)
        screen.settle()
        screen.picture().captureRoboImage("$FOLDER/$name.png")
    }

    /** From top to bottom, then from left to right. */
    private fun List<Bitmap>.inColumns(columns: Int): Bitmap {
        val rows = size / columns
        val all = createBitmap(first().width * columns, first().height * rows)
        val canvas = Canvas(all)
        forEachIndexed { index, picture ->
            canvas.drawBitmap(
                picture,
                (index / rows * picture.width).toFloat(),
                (index % rows * picture.height).toFloat(),
                null
            )
        }
        return all
    }

    private companion object {
        const val FOLDER = "../docs/screenshots"

        /** Three cells of a usual phone. */
        val REGULAR = SizeFCompat(260f, 72f)
    }
}
