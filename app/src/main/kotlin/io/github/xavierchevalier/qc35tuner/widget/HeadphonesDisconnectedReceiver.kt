package io.github.xavierchevalier.qc35tuner.widget

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.IntentCompat
import io.github.xavierchevalier.qc35tuner.container
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Keeps the widget honest: once the headphones are gone, their last level is no longer known. */
class HeadphonesDisconnectedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        // Only the system can send this action.
        if (intent.action != BluetoothDevice.ACTION_ACL_DISCONNECTED) return
        val address = IntentCompat
            .getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            ?.address
            ?: return

        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                context.container.controller.onDisconnected(address)
            } finally {
                pending.finish()
            }
        }
    }
}
