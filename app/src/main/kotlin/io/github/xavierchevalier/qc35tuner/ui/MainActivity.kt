package io.github.xavierchevalier.qc35tuner.ui

import android.Manifest
import android.appwidget.AppWidgetManager
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.getSystemService
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.xavierchevalier.qc35tuner.container
import io.github.xavierchevalier.qc35tuner.widget.NoiseWidgetReceiver

class MainActivity : ComponentActivity() {

    private val viewModel: NoiseViewModel by viewModels { NoiseViewModel.factory(container) }

    /** Null on the rare devices without widgets. */
    private val widgets by lazy { getSystemService<AppWidgetManager>() }
    private val widget by lazy { ComponentName(this, NoiseWidgetReceiver::class.java) }

    /** Bluetooth can be switched from the notification shade, which does not pause the app. */
    private val bluetoothWatcher = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val adapterState = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
            if (adapterState in listOf(BluetoothAdapter.STATE_ON, BluetoothAdapter.STATE_OFF)) viewModel.onResume()
        }
    }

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
        val pillPosition by viewModel.pillPosition.collectAsStateWithLifecycle()
        val update by viewModel.update.collectAsStateWithLifecycle()
        var canAddWidget by remember { mutableStateOf(false) }
        var hasWidget by remember { mutableStateOf(false) }

        // Android asks to explain the permission after a first refusal. When it does not, the user either closed the
        // dialog or refused for good, and in the second case only the settings of the app can grant the permission.
        var mayBeRefusedForGood by rememberSaveable { mutableStateOf(false) }
        val permissionRequest = rememberLauncherForActivityResult(RequestPermission()) { isGranted ->
            mayBeRefusedForGood = !isGranted && !hasToExplainPermission()
        }
        val bluetoothRequest = rememberLauncherForActivityResult(StartActivityForResult()) {}

        // Also runs when a permission dialog closes, or when coming back from the settings.
        LifecycleResumeEffect(viewModel) {
            viewModel.onResume()
            hasWidget = widgets?.getAppWidgetIds(widget)?.isNotEmpty() == true
            canAddWidget = !hasWidget && widgets?.isRequestPinAppWidgetSupported == true
            registerReceiver(bluetoothWatcher, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
            onPauseOrDispose { unregisterReceiver(bluetoothWatcher) }
        }

        BackHandler(enabled = (state as? ScreenState.ChoosingHeadphones)?.canCancel == true) {
            viewModel.returnToControls()
        }

        NoiseScreen(
            state = state,
            update = update,
            pillPosition = pillPosition.takeIf { hasWidget },
            actions = NoiseScreenActions(
                onSelect = viewModel::select,
                onRetry = viewModel::onResume,
                onChoose = viewModel::choose,
                onChooseAgain = viewModel::chooseAgain,
                onAllow = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        permissionRequest.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    }
                },
                onOpenAppSettings = ::openAppSettings.takeIf { mayBeRefusedForGood },
                onEnableBluetooth = { bluetoothRequest.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) },
                onOpenBluetoothSettings = { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
                onAddWidget = {
                    widgets?.requestPinAppWidget(widget, null, null)
                    Unit
                }.takeIf { canAddWidget },
                onMovePill = viewModel::movePill,
                onUpdate = viewModel::update
            )
        )
    }

    private fun hasToExplainPermission(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT)

    private fun openAppSettings() = startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
    )
}
