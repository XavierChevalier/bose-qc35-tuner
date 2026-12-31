package io.github.xavierchevalier.qc35tuner.ui

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.xavierchevalier.qc35tuner.R
import io.github.xavierchevalier.qc35tuner.update.UpdateState

/** Nothing at all when the app is up to date. */
@Composable
fun UpdateButton(update: UpdateState, onUpdate: () -> Unit, modifier: Modifier = Modifier) {
    val text = when (update) {
        UpdateState.None -> return

        is UpdateState.Available ->
            if (update.hasFailed) {
                stringResource(R.string.update_failed)
            } else {
                stringResource(R.string.update_available, update.version.toString())
            }

        is UpdateState.Downloading -> stringResource(R.string.update_downloading, update.percent)

        is UpdateState.Downloaded -> stringResource(R.string.update_install, update.version.toString())
    }
    TextButton(onUpdate, modifier, enabled = update !is UpdateState.Downloading) { Text(text) }
}
