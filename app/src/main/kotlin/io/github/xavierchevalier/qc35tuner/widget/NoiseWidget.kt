package io.github.xavierchevalier.qc35tuner.widget

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.Gravity
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.DimenRes
import androidx.annotation.IdRes
import androidx.core.content.getSystemService
import androidx.core.util.SizeFCompat
import androidx.core.widget.updateAppWidget
import io.github.xavierchevalier.qc35tuner.R
import io.github.xavierchevalier.qc35tuner.headphones.NoiseState
import io.github.xavierchevalier.qc35tuner.label
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import io.github.xavierchevalier.qc35tuner.ui.MainActivity

/**
 * Draws the widget: a pill while the headphones are away, three buttons once they are connected.
 *
 * The launcher only plays the transition between two drawings of the same layout. So every state and every size uses the
 * same one, and sets again everything that another may have changed.
 */
class NoiseWidget(private val context: Context, private val pillPosition: PillPosition = PillPosition.CENTER) {
    /** Each size must contain the previous one, even with small fonts: otherwise a wide widget would lose its names. */
    private val fontScale = context.resources.configuration.fontScale.coerceAtLeast(1f)

    /** What the longest names and problems take, with 6 dp on each side. */
    private val textWidth = 12 + 118 * fontScale

    val icons = SizeFCompat(110f, 40f)
    val names = SizeFCompat(textWidth, 36 + 24 * fontScale)
    val namesAndTitle = SizeFCompat(textWidth, 36 + 60 * fontScale)

    /** The launcher picks the closest of these sizes that fits in the cells of the widget. */
    val sizes = listOf(icons, names, namesAndTitle)

    /** Updates every copy of the widget on the home screen. */
    fun redraw(state: NoiseState) {
        val manager = context.getSystemService<AppWidgetManager>() ?: return
        manager.getAppWidgetIds(ComponentName(context, NoiseWidgetReceiver::class.java))
            // The user may be removing it.
            .filter { id -> manager.getAppWidgetInfo(id) != null }
            .forEach { id -> manager.updateAppWidget(id, sizes) { size -> draw(state, size) } }
    }

    /** @param size one of [sizes]. */
    fun draw(state: NoiseState, size: SizeFCompat): RemoteViews =
        RemoteViews(context.packageName, R.layout.widget).apply {
            setInt(R.id.cells, "setGravity", pillPosition.gravity)
            setOnClickPendingIntent(R.id.pill, openApp())

            val hasProblem = state.problem != null
            val hasProblemText = hasProblem && size != icons
            show(R.id.title, !hasProblem && size == namesAndTitle)
            show(R.id.problem, hasProblemText)
            state.problem?.let { setTextViewText(R.id.problem, context.getString(it.label)) }
            show(R.id.problem_icon, hasProblem && !hasProblemText)
            // The text of the problem takes the place of the names, unless there is room for both.
            val hasNames = size == namesAndTitle || (size == names && !hasProblem)
            BUTTONS.forEach { drawButton(it, state, hasNames) }
            placeGlyphs(state, hasStatus = hasProblemText || (!hasProblem && size == namesAndTitle), hasNames)
            unfold(state.isConnected)
        }

    /** Under the buttons, exactly where they have their icons. In the middle of the pill otherwise. */
    private fun RemoteViews.placeGlyphs(state: NoiseState, hasStatus: Boolean, hasNames: Boolean) {
        val side = if (state.isConnected) pixels(R.dimen.widget_padding) else 0
        val top = if (state.isConnected && hasStatus) pixels(R.dimen.widget_status_height) else 0
        val bottom = if (state.isConnected && hasNames) pixels(R.dimen.widget_name_height) else 0
        setViewPadding(R.id.glyphs, side, side + top, side, side + bottom)
        setBoolean(R.id.glyphs, SET_ENABLED, !(state.isConnected && state.isReading))
    }

    private fun pixels(@DimenRes size: Int) = context.resources.getDimensionPixelSize(size)

    /** The order matters: Android skips the fading of a view that is not visible yet, or not any more. */
    private fun RemoteViews.unfold(isUnfolded: Boolean) {
        if (isUnfolded) show(R.id.controls, true)
        setBoolean(R.id.content, SET_ENABLED, isUnfolded)
        if (!isUnfolded) show(R.id.controls, false)
        show(R.id.glyphs_trigger, isUnfolded)
        BUTTONS.forEach { setBoolean(it.glyph, SET_ENABLED, !isUnfolded) }
    }

    private fun RemoteViews.drawButton(button: Button, state: NoiseState, hasNames: Boolean) {
        val isPending = state.pending == button.level
        val isSelected = (state.pending ?: state.level) == button.level
        setOnClickPendingIntent(button.root, NoiseWidgetReceiver.selection(context, button.level))
        setContentDescription(button.root, button.level.describe(state, isSelected))
        setBoolean(button.chip, SET_ENABLED, isSelected)
        setViewVisibility(button.icon, if (isSelected) View.VISIBLE else View.INVISIBLE)
        setBoolean(button.icon, SET_ENABLED, !isPending)
        show(button.name, hasNames)
    }

    /** What a screen reader says of a button, which looks alone would otherwise tell. */
    private fun NoiseLevel.describe(state: NoiseState, isSelected: Boolean): String {
        val name = context.getString(R.string.noise_cancelling_level, context.getString(label))
        val detail = when {
            state.pending == this -> R.string.level_applying
            isSelected -> R.string.level_active
            else -> state.problem?.label
        }
        return if (detail == null) name else "$name, ${context.getString(detail)}"
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /** "Left" is the left of the screen, as the app says, in every language. */
    @get:SuppressLint("RtlHardcoded")
    private val PillPosition.gravity: Int
        get() = Gravity.CENTER_VERTICAL or when (this) {
            PillPosition.LEFT -> Gravity.LEFT
            PillPosition.CENTER -> Gravity.CENTER_HORIZONTAL
            PillPosition.RIGHT -> Gravity.RIGHT
        }

    private fun RemoteViews.show(@IdRes view: Int, isVisible: Boolean) =
        setViewVisibility(view, if (isVisible) View.VISIBLE else View.GONE)

    private class Button(
        val level: NoiseLevel,
        @param:IdRes val root: Int,
        @param:IdRes val chip: Int,
        @param:IdRes val icon: Int,
        @param:IdRes val glyph: Int,
        @param:IdRes val name: Int
    )

    private companion object {
        const val SET_ENABLED = "setEnabled"

        val BUTTONS = listOf(
            Button(
                NoiseLevel.HIGH,
                R.id.level_high,
                R.id.level_high_chip,
                R.id.level_high_icon,
                R.id.glyph_high,
                R.id.level_high_name
            ),
            Button(
                NoiseLevel.LOW,
                R.id.level_low,
                R.id.level_low_chip,
                R.id.level_low_icon,
                R.id.glyph_low,
                R.id.level_low_name
            ),
            Button(
                NoiseLevel.OFF,
                R.id.level_off,
                R.id.level_off_chip,
                R.id.level_off_icon,
                R.id.glyph_off,
                R.id.level_off_name
            )
        )
    }
}
