package io.github.xavierchevalier.qc35tuner.widget

import android.app.Application
import android.graphics.Rect
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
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
import io.github.xavierchevalier.qc35tuner.icon
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import io.github.xavierchevalier.qc35tuner.ui.MainActivity
import kotlin.math.abs
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [26, 31, 37], shadows = [RealAppWidgetHostView::class])
class NoiseWidgetTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val widget = NoiseWidget(app)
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
    fun `puts the pill where the user wants it`() {
        val screen = homeScreen(away)
        val free = screen.width - screen.dp(40f)

        // From one to the other and back: the launcher keeps the previous one.
        mapOf(PillPosition.LEFT to 0, PillPosition.RIGHT to free, PillPosition.CENTER to free / 2)
            .forEach { (position, left) ->
                screen.show(away, position)
                screen.settle()

                assertWithMessage("$position").that(screen.panel.left).isEqualTo(left)
                assertThat(screen.panel.top).isEqualTo((screen.root.height - screen.panel.height) / 2)
            }
    }

    @Test
    fun `unfolds from the side of the pill, and folds back to it`() {
        listOf(PillPosition.LEFT, PillPosition.RIGHT).forEach { position ->
            val screen = homeScreen(away)
            val side = { if (position == PillPosition.LEFT) screen.panel.left else screen.width - screen.panel.right }
            screen.show(away, position)
            screen.settle()

            listOf(low, away).forEach { state ->
                screen.show(state, position)
                val moves = screen.during(700) { screen.panel.width to side() }

                assertThat(moves.map { it.first }.largestStep()).isLessThan(screen.width / 8)
                assertWithMessage("$position").that(moves.map { it.second }.distinct()).containsExactly(0)
            }
        }
    }

    @Test
    fun `is already a pill before the app draws it`() {
        val screen = HomeScreen(widget.names)
        screen.show(R.layout.widget)
        screen.settle()

        assertThat(screen.describe()).isEqualTo(homeScreen(away).describe())
    }

    /** Not on Android 16 and later, where the launcher reports the tap to a service that Robolectric does not have. */
    @Test
    @Config(sdk = [26, 31, 35])
    fun `the pill opens the app`() {
        homeScreen(away).view(R.id.pill).performClick()

        val opened = shadowOf(app).nextStartedActivity
        assertThat(opened.component?.className).isEqualTo(MainActivity::class.java.name)
    }

    @Test
    fun `takes all its cells once the headphones are connected`() {
        val screen = homeScreen(low)

        assertThat(screen.panel.width).isEqualTo(screen.width)
        val buttons = HomeScreen.LEVELS.map(screen::view)
        val padding = 2 * screen.dp(6f)
        assertThat(buttons.sumOf { it.width }).isEqualTo(screen.width - padding)
        buttons.forEach { assertThat(it.height).isEqualTo(screen.panel.height - padding) }
    }

    @Test
    fun `highlights the current level, or the one being applied`() {
        assertThat(homeScreen(connected()).marks()).containsExactly("", "", "").inOrder()
        assertThat(homeScreen(low).marks()).containsExactly("", "selected white", "").inOrder()
        assertThat(homeScreen(connected(level = NoiseLevel.LOW, pending = NoiseLevel.OFF)).marks())
            .containsExactly("", "", "selected white breathing").inOrder()
    }

    @Test
    fun `gives each level the same icon as the app`() {
        val screen = homeScreen(low)
        val icons = listOf(R.id.level_high_icon, R.id.level_low_icon, R.id.level_off_icon)
            .map { shadowOf((screen.view(it) as ImageView).drawable).createdFromResId }

        assertThat(icons).isEqualTo(listOf(NoiseLevel.HIGH, NoiseLevel.LOW, NoiseLevel.OFF).map { it.icon })
    }

    /** The app may take a moment to start. */
    @Test
    fun `answers the finger before the app does`() {
        val screen = homeScreen(low)
        val before = screen.picture()

        screen.view(R.id.level_off).isPressed = true
        screen.settle()

        assertThat(screen.picture().sameAs(before)).isFalse()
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
        assertThat(screen.descriptions().first()).isEqualTo("Noise cancelling: High, Out of reach")
    }

    @Test
    fun `shows what fits in the size chosen by the user`() {
        assertThat(homeScreen(low, widget.icons).texts()).isEmpty()
        assertThat(homeScreen(low, widget.names).texts()).containsExactly("High", "Low", "Off")
        assertThat(homeScreen(low, widget.namesAndTitle).texts())
            .containsExactly("Noise cancelling", "High", "Low", "Off")
    }

    /** Cells are 130 x 102 dp for a widget of 2 x 1 on a common phone, and 203 dp wide for 3 x 1. */
    @Test
    @Config(sdk = [37], qualifiers = "fr")
    fun `never cuts a text, whatever the size of the font`() {
        listOf(0.8f, 1f, 1.15f, 1.3f, 2f).forEach { scale ->
            RuntimeEnvironment.setFontScale(scale)
            val sizes = NoiseWidget(app).sizes + SizeFCompat(130f, 102f) + SizeFCompat(203f, 102f)
            listOf(low, connected(problem = Problem.UNREACHABLE)).forEach { state ->
                sizes.forEach { size ->
                    homeScreen(state, size).root.tree().filterIsInstance<TextView>().filter { it.isShown }.forEach {
                        assertWithMessage("${it.text} at font scale $scale in $size").that(it.isWhole()).isTrue()
                    }
                }
            }
        }
    }

    @Test
    fun `shows the names in the size proposed by Android`() {
        assertThat(homeScreen(low, SizeFCompat(130f, 102f)).texts()).containsAtLeast("High", "Low", "Off")
    }

    @Test
    fun `always shows that something went wrong`() {
        val failed = connected(problem = Problem.UNREACHABLE)

        assertThat(homeScreen(failed, widget.icons).view(R.id.problem_icon).isShown).isTrue()
        assertThat(homeScreen(failed, widget.names).texts()).containsExactly("Out of reach")
        assertThat(homeScreen(failed, widget.namesAndTitle).texts())
            .containsExactly("Out of reach", "High", "Low", "Off")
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

    /** Android skips it when a drawing changes the visibility of the buttons at the wrong time. */
    @Test
    fun `fades the buttons in, then out`() {
        val screen = homeScreen(away)

        screen.show(low)
        val appearing = screen.opacitiesDuring(500)
        assertThat(appearing).isInOrder()
        assertThat(appearing.first()).isEqualTo(0f)
        assertThat(appearing.last()).isEqualTo(1f)
        assertThat(appearing.count { it in HALF_VISIBLE }).isAtLeast(3)

        screen.show(away)
        assertThat(screen.opacitiesDuring(500).count { it in HALF_VISIBLE }).isAtLeast(2)
    }

    /** The piece of the headphones becomes the icon of the level: both must end at the same place. */
    @Test
    fun `slides each piece of the headphones to its button`() {
        widget.sizes.forEach { size ->
            val screen = homeScreen(away, size)
            screen.show(low)
            val path =
                screen.during(500) { screen.centerOf(R.id.glyph_off).first - screen.centerOf(R.id.glyph_high).first }

            assertThat(path).isInOrder()
            assertThat(path.distinct().size).isAtLeast(8)
            mapOf(
                R.id.glyph_high to R.id.level_high_icon,
                R.id.glyph_low to R.id.level_low_icon,
                R.id.glyph_off to R.id.level_off_icon
            ).forEach { (glyph, icon) ->
                val (x, y) = screen.centerOf(glyph)
                val (expectedX, expectedY) = screen.centerOf(icon)
                assertWithMessage("$size").that(abs(x - expectedX)).isAtMost(1)
                assertWithMessage("$size").that(abs(y - expectedY)).isAtMost(1)
            }
        }
    }

    @Test
    fun `breathes while a level is being applied, then rests`() {
        val screen = homeScreen(low)
        val sizeOfIcon = { screen.view(R.id.level_off_icon).scaleX }

        screen.show(connected(level = NoiseLevel.LOW, pending = NoiseLevel.OFF))
        val scales = screen.during(2_000) { sizeOfIcon() }
        assertThat(scales.min()).isLessThan(0.85f)
        assertThat(scales.zipWithNext { a, b -> abs(b - a) }.max()).isLessThan(0.05f)

        screen.show(connected(level = NoiseLevel.OFF))
        screen.settle()
        assertThat(sizeOfIcon()).isEqualTo(1f)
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
        assertThat(screen.view(R.id.glyphs).width).isEqualTo(screen.dp(40f))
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
        widget.sizes.forEach { size ->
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

    private fun homeScreen(state: NoiseState, size: SizeFCompat = widget.names) = HomeScreen(size).apply {
        show(state)
        settle()
    }

    private fun HomeScreen.centerOf(id: Int): Pair<Int, Int> {
        val corner = IntArray(2).also(view(id)::getLocationInWindow)
        return corner[0] + view(id).width / 2 to corner[1] + view(id).height / 2
    }

    private fun HomeScreen.widthsDuring(milliseconds: Long) = during(milliseconds) { panel.width }

    private fun HomeScreen.opacitiesDuring(milliseconds: Long) = during(milliseconds) { view(R.id.content).alpha }

    private fun <T> HomeScreen.during(milliseconds: Long, measure: () -> T): List<T> =
        List((milliseconds / HomeScreen.FRAME).toInt()) {
            advance(HomeScreen.FRAME)
            measure()
        }

    private fun List<Int>.largestStep() = zipWithNext { before, after -> abs(after - before) }.max()

    private fun HomeScreen.descriptions() = HomeScreen.LEVELS.map { view(it).contentDescription.toString() }

    /** What tells the buttons apart, from left to right. */
    private fun HomeScreen.marks() = listOf(
        R.id.level_high_chip to R.id.level_high_icon,
        R.id.level_low_chip to R.id.level_low_icon,
        R.id.level_off_chip to R.id.level_off_icon
    ).map { (chip, icon) ->
        listOfNotNull(
            "selected".takeIf { view(chip).isEnabled },
            "white".takeIf { view(icon).isShown },
            "breathing".takeIf { !view(icon).isEnabled }
        ).joinToString(" ")
    }

    private fun TextView.isWhole(): Boolean {
        val visible = Rect()
        return layout.getEllipsisCount(0) == 0 && getLocalVisibleRect(visible) && visible.height() == height &&
            layout.height <= height
    }

    private fun HomeScreen.texts() =
        root.tree().filterIsInstance<TextView>().filter { it.isShown }.map { it.text.toString() }.toList()

    /** Everything that a drawing can change, but how far an icon is in its breath. What is hidden does not matter. */
    private fun HomeScreen.describe() = root.tree().filter { it.isShown }.map { view ->
        val text = (view as? TextView)?.text
        "${view.id} ${view.isEnabled} ${view.alpha.takeUnless { view.id in BREATHING }} ${view.width}x${view.height} ${view.contentDescription} $text"
    }.toList()

    private fun View.tree(): Sequence<View> =
        sequenceOf(this) + ((this as? ViewGroup)?.children?.flatMap { it.tree() } ?: emptySequence())

    private companion object {
        val BREATHING = listOf(R.id.level_high_icon, R.id.level_low_icon, R.id.level_off_icon)
        val HALF_VISIBLE = 0.01f..0.99f
    }
}
