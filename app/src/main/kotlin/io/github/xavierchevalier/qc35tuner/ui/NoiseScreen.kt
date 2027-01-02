package io.github.xavierchevalier.qc35tuner.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.xavierchevalier.qc35tuner.R
import io.github.xavierchevalier.qc35tuner.headphones.Headphones
import io.github.xavierchevalier.qc35tuner.headphones.NoiseState
import io.github.xavierchevalier.qc35tuner.headphones.Problem
import io.github.xavierchevalier.qc35tuner.label
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import io.github.xavierchevalier.qc35tuner.update.UpdateState
import io.github.xavierchevalier.qc35tuner.widget.PillPosition

/** Everything the user can do on the screen. */
data class NoiseScreenActions(
    val onSelect: (NoiseLevel) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onChoose: (Headphones) -> Unit = {},
    val onChooseAgain: () -> Unit = {},
    val onAllow: () -> Unit = {},
    /** Null until Android seems to refuse to ask for the permission again. */
    val onOpenAppSettings: (() -> Unit)? = null,
    val onEnableBluetooth: () -> Unit = {},
    val onOpenBluetoothSettings: () -> Unit = {},
    /** Null when the widget is already there, or when the launcher cannot add it. */
    val onAddWidget: (() -> Unit)? = null,
    val onMovePill: (PillPosition) -> Unit = {},
    val onUpdate: () -> Unit = {}
)

/** @param pillPosition where the widget goes when it is folded, or null until it is read. */
@Composable
fun NoiseScreen(
    state: ScreenState,
    actions: NoiseScreenActions,
    modifier: Modifier = Modifier,
    pillPosition: PillPosition? = null,
    update: UpdateState = UpdateState.None
) {
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        when (state) {
            ScreenState.Loading -> Unit

            ScreenState.PermissionNeeded -> Message(
                title = R.string.permission_title,
                text = R.string.permission_text,
                action = R.string.permission_action,
                onAction = actions.onAllow
            ) {
                actions.onOpenAppSettings?.let { onOpenAppSettings ->
                    Body(R.string.permission_settings_text)
                    TextButton(onOpenAppSettings) { Text(stringResource(R.string.permission_settings_action)) }
                }
            }

            ScreenState.BluetoothOff -> Message(
                title = R.string.bluetooth_title,
                text = R.string.bluetooth_text,
                action = R.string.bluetooth_action,
                onAction = actions.onEnableBluetooth
            )

            is ScreenState.ChoosingHeadphones -> if (state.candidates.isEmpty()) {
                Message(
                    title = R.string.none_title,
                    text = R.string.none_text,
                    action = R.string.none_action,
                    onAction = actions.onOpenBluetoothSettings
                )
            } else {
                HeadphonesPicker(state.candidates, actions.onChoose, actions.onOpenBluetoothSettings)
            }

            is ScreenState.Controlling -> Controls(state.headphones, state.noise, pillPosition, update, actions)
        }
    }
}

@Composable
private fun Controls(
    headphones: Headphones,
    noise: NoiseState,
    pillPosition: PillPosition?,
    update: UpdateState,
    actions: NoiseScreenActions
) {
    ScrollableScreen { isShort ->
        HeadphonesName(headphones, actions.onChooseAgain)
        Spacer(Modifier.weight(1f))
        if (isShort) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(32.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Feedback(noise, actions.onRetry, waveHeight = 72.dp, Modifier.weight(1f))
                Commands(noise, pillPosition, update, actions, Modifier.weight(1f))
            }
            Spacer(Modifier.weight(1f))
        } else {
            Feedback(noise, actions.onRetry, waveHeight = 180.dp, Modifier.widthIn(max = CONTENT_WIDTH))
            Spacer(Modifier.weight(1f))
            Commands(noise, pillPosition, update, actions, Modifier.widthIn(max = CONTENT_WIDTH).padding(top = 16.dp))
        }
    }
}

@Composable
private fun HeadphonesName(headphones: Headphones, onChange: () -> Unit) {
    val description = stringResource(R.string.change_headphones, headphones.name)
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    TextButton(onChange, Modifier.semantics { contentDescription = description }) {
        Text(
            text = headphones.name,
            modifier = Modifier.weight(1f, fill = false),
            color = color,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1
        )
        Icon(painterResource(R.drawable.ic_expand), contentDescription = null, tint = color)
    }
}

@Composable
private fun Feedback(noise: NoiseState, onRetry: () -> Unit, waveHeight: Dp, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        NoiseWave(
            level = noise.pending ?: noise.level,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth().height(waveHeight).padding(bottom = 16.dp)
        )
        Status(noise, onRetry)
    }
}

@Composable
private fun Commands(
    noise: NoiseState,
    pillPosition: PillPosition?,
    update: UpdateState,
    actions: NoiseScreenActions,
    modifier: Modifier = Modifier
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        LevelSelector(selected = noise.level, pending = noise.pending, onSelect = actions.onSelect)
        actions.onAddWidget?.let { onAddWidget ->
            TextButton(onAddWidget, Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.add_widget)) }
        }
        pillPosition?.let { PillPositionSelector(it, actions.onMovePill, Modifier.padding(top = 24.dp)) }
        UpdateButton(update, actions.onUpdate, Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun Status(noise: NoiseState, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.heightIn(min = 148.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(noise.title),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(noise.explanation),
            modifier = Modifier.widthIn(max = 320.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (noise.problem != null) {
            TextButton(onRetry) { Text(stringResource(R.string.retry)) }
        }
    }
}

@get:StringRes
private val Problem.help: Int
    get() = when (this) {
        Problem.UNSUPPORTED -> R.string.problem_unsupported_help
        Problem.PERMISSION_MISSING -> R.string.permission_text
        Problem.BLUETOOTH_OFF -> R.string.bluetooth_text
        Problem.NO_HEADPHONES -> R.string.choose_text
        Problem.UNREACHABLE -> R.string.problem_unreachable_help
    }

@get:StringRes
private val NoiseState.title: Int
    get() = problem?.label
        ?: (pending ?: level)?.label
        ?: if (isReading) R.string.connecting else R.string.level_unknown

@get:StringRes
private val NoiseState.explanation: Int
    get() = when {
        problem != null -> problem.help
        pending != null -> R.string.level_applying
        level == NoiseLevel.HIGH -> R.string.level_high_effect
        level == NoiseLevel.LOW -> R.string.level_low_effect
        level == NoiseLevel.OFF -> R.string.level_off_effect
        isReading -> R.string.connecting_effect
        else -> R.string.level_unknown_effect
    }

@Composable
private fun HeadphonesPicker(
    candidates: List<Headphones>,
    onChoose: (Headphones) -> Unit,
    onOpenBluetoothSettings: () -> Unit
) {
    CenteredMessage {
        Title(R.string.choose_title)
        Body(R.string.choose_text)
        Spacer(Modifier.height(16.dp))
        candidates.forEach { headphones ->
            OutlinedButton(
                onClick = { onChoose(headphones) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) {
                Text(headphones.name)
            }
        }
        // The right headphones may not be paired yet.
        TextButton(onOpenBluetoothSettings) { Text(stringResource(R.string.none_action)) }
    }
}

@Composable
private fun Message(
    @StringRes title: Int,
    @StringRes text: Int,
    @StringRes action: Int,
    onAction: () -> Unit,
    extra: @Composable ColumnScope.() -> Unit = {}
) {
    CenteredMessage {
        Title(title)
        Body(text)
        Spacer(Modifier.height(16.dp))
        Button(onAction, Modifier.heightIn(min = 56.dp)) { Text(stringResource(action)) }
        extra()
    }
}

/**
 * Fills the screen when the content fits, scrolls when it does not, on small screens or with large text.
 *
 * @param content is told whether the screen is short, as on a phone in landscape.
 */
@Composable
private fun ScrollableScreen(content: @Composable ColumnScope.(isShort: Boolean) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val isShort = maxHeight < SHORT_SCREEN && maxWidth > maxHeight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) { content(isShort) }
    }
}

@Composable
private fun CenteredMessage(content: @Composable ColumnScope.() -> Unit) = ScrollableScreen {
    Column(
        modifier = Modifier.widthIn(max = CONTENT_WIDTH),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content
    )
}

@Composable
private fun Title(@StringRes text: Int) = Text(
    text = stringResource(text),
    modifier = Modifier.semantics { heading() },
    style = MaterialTheme.typography.headlineMedium,
    textAlign = TextAlign.Center
)

@Composable
private fun Body(@StringRes text: Int) = Text(
    text = stringResource(text),
    style = MaterialTheme.typography.bodyLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = TextAlign.Center
)

private val CONTENT_WIDTH = 440.dp
private val SHORT_SCREEN = 420.dp
