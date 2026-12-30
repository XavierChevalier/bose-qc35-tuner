package io.github.xavierchevalier.qc35tuner.widget

import android.content.Context
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.CircularProgressIndicator
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.material3.ColorProviders
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.github.xavierchevalier.qc35tuner.R
import io.github.xavierchevalier.qc35tuner.container
import io.github.xavierchevalier.qc35tuner.headphones.NoiseState
import io.github.xavierchevalier.qc35tuner.headphones.Problem
import io.github.xavierchevalier.qc35tuner.icon
import io.github.xavierchevalier.qc35tuner.label
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import io.github.xavierchevalier.qc35tuner.ui.DarkColors
import io.github.xavierchevalier.qc35tuner.ui.LightColors
import io.github.xavierchevalier.qc35tuner.ui.MainActivity
import kotlinx.coroutines.flow.first

/** Three buttons on the home screen, one per level. */
class NoiseWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(COMPACT, REGULAR, TALL))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val states = context.container.controller.state
        val current = states.first()
        provideContent {
            val state by states.collectAsState(current)
            NoiseWidgetTheme { NoiseWidgetContent(state) }
        }
    }

    companion object {
        /** Icons only. */
        val COMPACT = DpSize(width = 110.dp, height = 40.dp)

        /** Icons and names. */
        val REGULAR = DpSize(width = 180.dp, height = 60.dp)

        /** Icons, names and a line of status. */
        val TALL = DpSize(width = 180.dp, height = 100.dp)
    }
}

class NoiseWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = NoiseWidget()
}

/** Follows the colours of the wallpaper where Android offers them, like the app. */
@Composable
internal fun NoiseWidgetTheme(content: @Composable () -> Unit) {
    val hasDynamicColors = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    GlanceTheme(if (hasDynamicColors) GlanceTheme.colors else ColorProviders(LightColors, DarkColors), content)
}

@Composable
internal fun NoiseWidgetContent(state: NoiseState) {
    val context = LocalContext.current
    val size = LocalSize.current
    val isTall = size.height >= NoiseWidget.TALL.height
    val isCompact = size.width < NoiseWidget.REGULAR.width || size.height < NoiseWidget.REGULAR.height
    val status = state.problem?.label
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(24.dp)
            .shape(R.drawable.widget_panel, GlanceTheme.colors.widgetBackground)
            .padding(6.dp)
    ) {
        if (isTall || (status != null && !isCompact)) {
            Text(
                text = context.getString(status ?: R.string.noise_cancelling),
                modifier = GlanceModifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                style = TextStyle(
                    color = if (status == null) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.error,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
        }
        Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
            NoiseLevel.entries.forEach { level ->
                LevelButton(
                    level = level,
                    state = state,
                    // The only sign of a problem when there is no room to name it.
                    isAlert = isCompact && status != null,
                    showLabel = !isCompact && (isTall || status == null)
                )
            }
        }
    }
}

@Composable
private fun RowScope.LevelButton(level: NoiseLevel, state: NoiseState, isAlert: Boolean, showLabel: Boolean) {
    val context = LocalContext.current
    val name = context.getString(level.label)
    val isPending = state.pending == level
    val isSelected = isPending || (state.pending == null && state.problem == null && state.level == level)
    val content = when {
        isSelected -> GlanceTheme.colors.onPrimary
        isAlert -> GlanceTheme.colors.error
        else -> GlanceTheme.colors.onSurface
    }

    Column(
        modifier = GlanceModifier
            .defaultWeight()
            .fillMaxHeight()
            .then(
                if (isSelected) {
                    GlanceModifier.shape(R.drawable.widget_button, GlanceTheme.colors.primary)
                } else {
                    GlanceModifier
                }
            )
            .clickable(state.actionFor(level))
            .semantics { contentDescription = context.getString(R.string.noise_cancelling_level, name) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = GlanceModifier.size(24.dp), contentAlignment = Alignment.Center) {
            if (isPending) {
                CircularProgressIndicator(modifier = GlanceModifier.size(20.dp), color = content)
            } else {
                Image(ImageProvider(level.icon), contentDescription = null, colorFilter = ColorFilter.tint(content))
            }
        }
        if (showLabel) {
            Text(
                name,
                style = TextStyle(color = content, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                maxLines = 1
            )
        }
    }
}

/** Rounded corners for every Android version: Glance only clips to a radius from Android 12. */
private fun GlanceModifier.shape(@DrawableRes shape: Int, color: ColorProvider): GlanceModifier =
    background(ImageProvider(shape), colorFilter = ColorFilter.tint(color))

/** What only the app can solve opens the app; everything else is worth another try. */
private fun NoiseState.actionFor(level: NoiseLevel): Action = when (problem) {
    Problem.PERMISSION_MISSING, Problem.BLUETOOTH_OFF, Problem.NO_HEADPHONES -> actionStartActivity<MainActivity>()

    Problem.UNREACHABLE, Problem.UNSUPPORTED, null ->
        actionRunCallback<SelectLevelAction>(actionParametersOf(SelectLevelAction.LEVEL to level.name))
}
