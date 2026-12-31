package io.github.xavierchevalier.qc35tuner.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.xavierchevalier.qc35tuner.R
import io.github.xavierchevalier.qc35tuner.widget.PillPosition

/** Where the widget goes when it is folded. */
@Composable
fun PillPositionSelector(selected: PillPosition, onSelect: (PillPosition) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.pill_position),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            PillPosition.entries.forEachIndexed { index, position ->
                SegmentedButton(
                    selected = position == selected,
                    onClick = { onSelect(position) },
                    shape = SegmentedButtonDefaults.itemShape(index, PillPosition.entries.size),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                        activeContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    icon = {}
                ) {
                    Text(stringResource(position.label), overflow = TextOverflow.Ellipsis, maxLines = 1)
                }
            }
        }
    }
}

@get:StringRes
private val PillPosition.label: Int
    get() = when (this) {
        PillPosition.LEFT -> R.string.pill_left
        PillPosition.CENTER -> R.string.pill_center
        PillPosition.RIGHT -> R.string.pill_right
    }
