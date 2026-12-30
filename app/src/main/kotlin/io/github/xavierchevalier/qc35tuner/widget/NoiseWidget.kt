package io.github.xavierchevalier.qc35tuner.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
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
class NoiseWidget(private val context: Context) {

    /** Updates every copy of the widget on the home screen. */
    fun redraw(state: NoiseState) {
        val manager = context.getSystemService<AppWidgetManager>() ?: return
        manager.getAppWidgetIds(ComponentName(context, NoiseWidgetReceiver::class.java))
            // The user may be removing it.
            .filter { id -> manager.getAppWidgetInfo(id) != null }
            .forEach { id -> manager.updateAppWidget(id, SIZES) { size -> draw(state, size) } }
    }

    /** @param size one of [SIZES]. */
    fun draw(state: NoiseState, size: SizeFCompat): RemoteViews =
        RemoteViews(context.packageName, R.layout.widget).apply {
            unfold(state.isConnected)
            setOnClickPendingIntent(R.id.pill, openApp())

            val hasProblem = state.problem != null
            val hasProblemText = hasProblem && size != ICONS
            show(R.id.title, !hasProblem && size == NAMES_AND_TITLE)
            show(R.id.problem, hasProblemText)
            state.problem?.let { setTextViewText(R.id.problem, context.getString(it.label)) }
            show(R.id.problem_icon, hasProblem && !hasProblemText)
            // The text of the problem takes the place of the names, unless there is room for both.
            val hasNames = size == NAMES_AND_TITLE || (size == NAMES && !hasProblem)
            BUTTONS.forEach { drawButton(it, state, hasNames) }
        }

    /** The order matters: Android skips the fading of a view that is not visible yet, or not any more. */
    private fun RemoteViews.unfold(isUnfolded: Boolean) {
        if (isUnfolded) show(R.id.controls, true)
        setBoolean(R.id.content, SET_ENABLED, isUnfolded)
        setBoolean(R.id.pill, SET_ENABLED, !isUnfolded)
        if (!isUnfolded) show(R.id.controls, false)
    }

    private fun RemoteViews.drawButton(button: Button, state: NoiseState, hasNames: Boolean) {
        val isPending = state.pending == button.level
        val isSelected = (state.pending ?: state.level) == button.level
        setOnClickPendingIntent(button.root, NoiseWidgetReceiver.selection(context, button.level))
        setContentDescription(button.root, button.level.describe(state, isSelected))
        setBoolean(button.chip, SET_ENABLED, isSelected)
        show(button.icon, !isPending)
        show(button.progress, isPending)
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

    private fun RemoteViews.show(@IdRes view: Int, isVisible: Boolean) =
        setViewVisibility(view, if (isVisible) View.VISIBLE else View.GONE)

    private class Button(
        val level: NoiseLevel,
        @param:IdRes val root: Int,
        @param:IdRes val chip: Int,
        @param:IdRes val icon: Int,
        @param:IdRes val progress: Int,
        @param:IdRes val name: Int
    )

    companion object {
        // The launcher picks the largest of these sizes that fits in the cells of the widget.
        val ICONS = SizeFCompat(110f, 40f)
        val NAMES = SizeFCompat(150f, 60f)
        val NAMES_AND_TITLE = SizeFCompat(150f, 96f)
        val SIZES = listOf(ICONS, NAMES, NAMES_AND_TITLE)

        private const val SET_ENABLED = "setEnabled"

        private val BUTTONS = listOf(
            Button(
                NoiseLevel.HIGH,
                R.id.level_high,
                R.id.level_high_chip,
                R.id.level_high_icon,
                R.id.level_high_progress,
                R.id.level_high_name
            ),
            Button(
                NoiseLevel.LOW,
                R.id.level_low,
                R.id.level_low_chip,
                R.id.level_low_icon,
                R.id.level_low_progress,
                R.id.level_low_name
            ),
            Button(
                NoiseLevel.OFF,
                R.id.level_off,
                R.id.level_off_chip,
                R.id.level_off_icon,
                R.id.level_off_progress,
                R.id.level_off_name
            )
        )
    }
}
