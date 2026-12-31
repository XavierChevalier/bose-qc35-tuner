package io.github.xavierchevalier.qc35tuner

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import androidx.core.content.getSystemService
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import io.github.xavierchevalier.qc35tuner.bluetooth.BondedHeadphonesDirectory
import io.github.xavierchevalier.qc35tuner.bluetooth.FixedChannelSocketFactory
import io.github.xavierchevalier.qc35tuner.bluetooth.HeadphonesSocketFactory
import io.github.xavierchevalier.qc35tuner.bluetooth.RfcommHeadphonesLink
import io.github.xavierchevalier.qc35tuner.bluetooth.SerialPortSocketFactory
import io.github.xavierchevalier.qc35tuner.headphones.HeadphonesDirectory
import io.github.xavierchevalier.qc35tuner.headphones.HeadphonesLink
import io.github.xavierchevalier.qc35tuner.headphones.HeadphonesMemory
import io.github.xavierchevalier.qc35tuner.headphones.HeadphonesSelector
import io.github.xavierchevalier.qc35tuner.headphones.NoiseController
import io.github.xavierchevalier.qc35tuner.headphones.NoiseState
import io.github.xavierchevalier.qc35tuner.storage.DataStoreHeadphonesMemory
import io.github.xavierchevalier.qc35tuner.storage.DataStoreWidgetSettings
import io.github.xavierchevalier.qc35tuner.widget.NoiseWidget
import io.github.xavierchevalier.qc35tuner.widget.WidgetSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first

/** Wires the app together. One instance per process. */
class AppContainer(
    val directory: HeadphonesDirectory,
    val memory: HeadphonesMemory,
    val widgetSettings: WidgetSettings,
    link: HeadphonesLink,
    onStateChanged: suspend (NoiseState) -> Unit
) {
    val selector = HeadphonesSelector(directory, memory)
    val controller = NoiseController(directory, selector, link, memory, onStateChanged)

    companion object {
        fun forDevice(context: Context): AppContainer {
            val adapter = context.getSystemService<BluetoothManager>()?.adapter
            val store = PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                // The address of the headphones is personal: this folder is never backed up.
                produceFile = { context.noBackupFilesDir.resolve("headphones.preferences_pb") }
            )
            val widgetSettings = DataStoreWidgetSettings(store)
            return AppContainer(
                directory = BondedHeadphonesDirectory(context, adapter),
                memory = DataStoreHeadphonesMemory(store),
                widgetSettings = widgetSettings,
                link = RfcommHeadphonesLink(
                    socketFactories = adapter?.let(::waysToReachQc35).orEmpty(),
                    dispatcher = Dispatchers.IO
                ),
                onStateChanged = { state -> NoiseWidget(context, widgetSettings.pillPosition.first()).redraw(state) }
            )
        }

        /** The control channel is usually 8, sometimes 9, and not always advertised. */
        private fun waysToReachQc35(adapter: BluetoothAdapter): List<HeadphonesSocketFactory> = listOf(
            SerialPortSocketFactory(adapter),
            FixedChannelSocketFactory(adapter, channel = 8),
            FixedChannelSocketFactory(adapter, channel = 9)
        )
    }
}
