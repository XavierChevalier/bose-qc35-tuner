package io.github.xavierchevalier.qc35tuner.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.xavierchevalier.qc35tuner.R
import io.github.xavierchevalier.qc35tuner.icon
import io.github.xavierchevalier.qc35tuner.label
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import kotlinx.coroutines.delay

/** One large button per level, within reach of the thumb. */
@Composable
fun LevelSelector(
    selected: NoiseLevel?,
    pending: NoiseLevel?,
    onSelect: (NoiseLevel) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(6.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        NoiseLevel.entries.forEach { level ->
            LevelButton(
                level = level,
                isSelected = (pending ?: selected) == level,
                isPending = pending == level,
                onClick = { onSelect(level) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun LevelButton(
    level: NoiseLevel,
    isSelected: Boolean,
    isPending: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val name = stringResource(level.label)
    val description = stringResource(R.string.noise_cancelling_level, name)
    val background by animateColorAsState(if (isSelected) colors.primary else Color.Transparent, label = "background")
    val content by animateColorAsState(if (isSelected) colors.onPrimary else colors.onSurface, label = "content")
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(26.dp))
            .background(background)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = description }
            .heightIn(min = 88.dp)
            .padding(vertical = 14.dp, horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            painter = painterResource(level.icon),
            contentDescription = null,
            modifier = Modifier.size(28.dp).padding(2.dp).breathing(isPending),
            tint = content
        )
        Text(
            text = name,
            color = content,
            autoSize = TextAutoSize.StepBased(
                minFontSize = 10.sp,
                maxFontSize = MaterialTheme.typography.labelLarge.fontSize
            ),
            maxLines = 1,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

/** The same movement as in the widget: see widget_pulse.xml. The delay hides it when the headphones answer at once. */
@Composable
private fun Modifier.breathing(isActive: Boolean): Modifier {
    val breath = remember { Animatable(0f) }
    LaunchedEffect(isActive) {
        if (isActive) {
            delay(200)
            breath.animateTo(1f, infiniteRepeatable(tween(500), RepeatMode.Reverse))
        } else {
            breath.animateTo(0f, tween(200))
        }
    }
    return graphicsLayer {
        alpha = 1f - 0.5f * breath.value
        scaleX = 1f - 0.2f * breath.value
        scaleY = scaleX
    }
}
