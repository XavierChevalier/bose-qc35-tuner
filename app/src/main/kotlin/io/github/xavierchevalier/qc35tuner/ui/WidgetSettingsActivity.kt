package io.github.xavierchevalier.qc35tuner.ui

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.xavierchevalier.qc35tuner.R
import io.github.xavierchevalier.qc35tuner.container
import io.github.xavierchevalier.qc35tuner.widget.PillPosition

/** What the home screen opens to set the widget up, after a long press. It needs neither headphones nor permissions. */
class WidgetSettingsActivity : ComponentActivity() {

    private val viewModel: NoiseViewModel by viewModels { NoiseViewModel.factory(container) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Each choice applies at once. Without this answer, some home screens remove a widget that was just added.
        val widget = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget))
        enableEdgeToEdge()
        setContent {
            val pillPosition by viewModel.pillPosition.collectAsStateWithLifecycle()
            TunerTheme { WidgetSettingsScreen(pillPosition, viewModel::movePill, onClose = ::finish) }
        }
    }
}

/** @param pillPosition null until it is read. */
@Composable
private fun WidgetSettingsScreen(pillPosition: PillPosition?, onMovePill: (PillPosition) -> Unit, onClose: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.widget_settings),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )
            pillPosition?.let { PillPositionSelector(it, onMovePill, Modifier.widthIn(max = 440.dp)) }
            Button(onClose, Modifier.heightIn(min = 56.dp)) { Text(stringResource(R.string.widget_settings_close)) }
        }
    }
}
