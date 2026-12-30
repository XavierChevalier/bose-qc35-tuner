package io.github.xavierchevalier.qc35tuner.widget

import android.app.Application
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.util.SizeFCompat
import androidx.core.view.children
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.collect.Range
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import io.github.xavierchevalier.qc35tuner.R
import io.github.xavierchevalier.qc35tuner.connected
import io.github.xavierchevalier.qc35tuner.headphones.NoiseState
import io.github.xavierchevalier.qc35tuner.headphones.Problem
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import io.github.xavierchevalier.qc35tuner.ui.MainActivity
import kotlin.math.abs
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [26, 31, 37], shadows = [RealAppWidgetHostView::class])
class NoiseWidgetTest {

    private val away = NoiseState()
    private val low = connected(level = NoiseLevel.LOW)

    @Test
    fun `is a small pill in the middle while the headphones are away`() {
        val screen = homeScreen(away)

        assertThat(screen.panel.width).isEqualTo(screen.dp(40f))
        assertThat(screen.panel.height).isEqualTo(screen.dp(40f))
        assertThat(screen.panel.left + screen.panel.right).isEqualTo(screen.width)
        assertThat(screen.view(R.id.pill).contentDescription).isEqualTo("Headphones not connected, open the app")
        assertThat(screen.view(R.id.level_low).isShown).isFalse()
    }

    @Test
    fun `is already a pill before the app draws it`() {
        val screen = HomeScreen(NoiseWidget.NAMES)
        screen.show(R.layout.widget)
        screen.settle()

        assertThat(screen.describe()).isEqualTo(homeScreen(away).describe())
    }

    /** Not on Android 16 and later, where the launcher reports the tap to a service that Robolectric does not have. */
    @Test
    @Config(sdk = [26, 31, 35])
    fun `the pill opens the app`() {
        homeScreen(away).view(R.id.pill).performClick()

        val opened = shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity
        assertThat(opened.component?.className).isEqualTo(MainActivity::class.java.name)
    }

    @Test
    fun `takes all its cells once the headphones are connected`() {
        val screen = homeScreen(low)

        assertThat(screen.panel.width).isEqualTo(screen.width)
        assertThat(screen.view(R.id.pill).alpha).isEqualTo(0f)
        HomeScreen.LEVELS.forEach { assertThat(screen.view(it).isShown).isTrue() }
    }

    @Test
    fun `tells screen readers what each button is doing`() {
        val screen = homeScreen(low)
        assertThat(screen.descriptions())
            .containsExactly("Noise cancelling: High", "Noise cancelling: Low, active", "Noise cancelling: Off")

        screen.show(connected(level = NoiseLevel.LOW, pending = NoiseLevel.OFF))
        assertThat(screen.descriptions())
            .containsExactly("Noise cancelling: High", "Noise cancelling: Low", "Noise cancelling: Off, Applying…")

        screen.show(connected(problem = Problem.UNREACHABLE))
        assertThat(screen.descriptions().first()).isEqualTo("Noise cancelling: High, Headphones out of reach")
    }

    @Test
    fun `shows what fits in the size chosen by the user`() {
        assertThat(homeScreen(low, NoiseWidget.ICONS).texts()).isEmpty()
        assertThat(homeScreen(low, NoiseWidget.NAMES).texts()).containsExactly("High", "Low", "Off")
        assertThat(homeScreen(low, NoiseWidget.NAMES_AND_TITLE).texts())
            .containsExactly("Noise cancelling", "High", "Low", "Off")
    }

    @Test
    fun `always shows that something went wrong`() {
        val failed = connected(problem = Problem.UNREACHABLE)

        assertThat(homeScreen(failed, NoiseWidget.ICONS).view(R.id.problem_icon).isShown).isTrue()
        assertThat(homeScreen(failed, NoiseWidget.NAMES).texts()).containsExactly("Headphones out of reach")
        assertThat(homeScreen(failed, NoiseWidget.NAMES_AND_TITLE).texts())
            .containsExactly("Headphones out of reach", "High", "Low", "Off")
    }

    @Test
    fun `unfolds smoothly`() {
        val screen = homeScreen(away)
        val root = screen.root

        screen.show(low)
        val widths = screen.widthsDuring(500)

        assertThat(widths).isInOrder()
        assertThat(widths.largestStep()).isLessThan(screen.width / 8)
        assertThat(widths.last()).isEqualTo(screen.width)
        assertThat(screen.view(R.id.content).alpha).isEqualTo(1f)
        assertThat(screen.root).isSameInstanceAs(root)
    }

    @Test
    fun `folds from where it is when the headphones leave at once`() {
        val screen = homeScreen(away)
        screen.show(low)
        screen.advance(160)
        val start = screen.panel.width
        assertThat(start).isIn(Range.open(screen.dp(40f), screen.width))

        screen.show(away)
        val widths = listOf(start) + screen.widthsDuring(700)

        assertThat(widths.max()).isLessThan(screen.width)
        assertThat(widths.largestStep()).isLessThan(screen.width / 8)
        assertThat(widths.last()).isEqualTo(screen.dp(40f))
        assertThat(screen.view(R.id.pill).alpha).isEqualTo(1f)
    }

    @Test
    fun `does not move when only the level changes`() {
        val screen = homeScreen(low)
        val root = screen.root

        screen.show(connected(level = NoiseLevel.OFF))

        assertThat(screen.widthsDuring(500).distinct()).containsExactly(screen.width)
        assertThat(screen.root).isSameInstanceAs(root)
    }

    /** The launcher keeps what a drawing does not set. */
    @Test
    fun `looks the same whatever it showed before`() {
        val states = listOf(
            away,
            low,
            connected(),
            connected(level = NoiseLevel.HIGH, pending = NoiseLevel.OFF),
            connected(problem = Problem.UNSUPPORTED)
        )
        NoiseWidget.SIZES.forEach { size ->
            states.forEach { state ->
                val expected = homeScreen(state, size).describe()
                states.forEach { previous ->
                    val screen = homeScreen(previous, size)
                    screen.show(state)
                    screen.settle()
                    assertWithMessage("$state after $previous").that(screen.describe()).isEqualTo(expected)
                }
            }
        }
    }

    /** Otherwise the launchers of Android 12 and later cut the corners themselves, to the final size of the panel. */
    @Test
    @Config(sdk = [31, 37])
    fun `takes care of its own rounded corners`() {
        assertThat(Build.VERSION.SDK_INT).isAtLeast(31)
        assertThat(homeScreen(low).panel.clipToOutline).isTrue()
    }

    private fun homeScreen(state: NoiseState, size: SizeFCompat = NoiseWidget.NAMES) = HomeScreen(size).apply {
        show(state)
        settle()
    }

    private fun HomeScreen.widthsDuring(milliseconds: Long): List<Int> =
        List((milliseconds / HomeScreen.FRAME).toInt()) {
            advance(HomeScreen.FRAME)
            panel.width
        }

    private fun List<Int>.largestStep() = zipWithNext { before, after -> abs(after - before) }.max()

    private fun HomeScreen.descriptions() = HomeScreen.LEVELS.map { view(it).contentDescription.toString() }

    private fun HomeScreen.texts() =
        root.tree().filterIsInstance<TextView>().filter { it.isShown }.map { it.text.toString() }.toList()

    /** Everything that a drawing can change. What is hidden does not matter. */
    private fun HomeScreen.describe() = root.tree().filter { it.isShown }.map { view ->
        val text = (view as? TextView)?.text
        "${view.id} ${view.isEnabled} ${view.alpha} ${view.width}x${view.height} ${view.contentDescription} $text"
    }.toList()

    private fun View.tree(): Sequence<View> =
        sequenceOf(this) + ((this as? ViewGroup)?.children?.flatMap { it.tree() } ?: emptySequence())
}
