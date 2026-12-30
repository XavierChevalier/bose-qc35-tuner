package io.github.xavierchevalier.qc35tuner.ui

import android.Manifest
import android.appwidget.AppWidgetManager
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.xavierchevalier.qc35tuner.container
import io.github.xavierchevalier.qc35tuner.widget.NoiseWidget
import io.github.xavierchevalier.qc35tuner.widget.NoiseWidgetReceiver
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: NoiseViewModel by viewModels { NoiseViewModel.factory(container) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TunerTheme { App() }
        }
    }

    @Composable
    private fun App() {
        val state by viewModel.state.collectAsStateWithLifecycle()
        val scope = rememberCoroutineScope()
        val widgets = remember { GlanceAppWidgetManager(this) }
        var canAddWidget by remember { mutableStateOf(false) }

        // Android tells to explain oneself between a first refusal and a final one. If it does not, neither before nor
        // after the request, then it showed no dialog and only its settings can grant the permission.
        var hadToExplain by rememberSaveable { mutableStateOf(false) }
        val permissionRequest = rememberLauncherForActivityResult(RequestPermission()) { granted ->
            if (!granted && !hadToExplain && !hasToExplain()) openAppSettings()
        }
        val bluetoothRequest = rememberLauncherForActivityResult(StartActivityForResult()) {}

        // Also runs when a permission dialog closes, or when coming back from the settings.
        LifecycleResumeEffect(viewModel) {
            viewModel.onResume()
            val check = scope.launch {
                canAddWidget = AppWidgetManager.getInstance(applicationContext).isRequestPinAppWidgetSupported &&
                    widgets.getGlanceIds(NoiseWidget::class.java).isEmpty()
            }
            onPauseOrDispose { check.cancel() }
        }

        BackHandler(enabled = (state as? ScreenState.ChoosingHeadphones)?.canCancel == true) { viewModel.onResume() }

        NoiseScreen(
            state = state,
            actions = NoiseScreenActions(
                onSelect = viewModel::select,
                onRetry = viewModel::onResume,
                onChoose = viewModel::choose,
                onChooseAgain = viewModel::chooseAgain,
                onAllow = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        hadToExplain = hasToExplain()
                        permissionRequest.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    }
                },
                onEnableBluetooth = { bluetoothRequest.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) },
                onOpenBluetoothSettings = { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
                onAddWidget = {
                    scope.launch { widgets.requestPinGlanceAppWidget(NoiseWidgetReceiver::class.java) }
                    Unit
                }.takeIf { canAddWidget }
            )
        )
    }

    private fun hasToExplain(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT)

    private fun openAppSettings() = startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
    )
}
