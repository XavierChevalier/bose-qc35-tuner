package io.github.xavierchevalier.qc35tuner.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import io.github.xavierchevalier.qc35tuner.container
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** What Android and the buttons of the widget talk to. */
class NoiseWidgetReceiver : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_SELECT -> levelNamed(intent.getStringExtra(LEVEL))?.let { select(context, it) }

            // The texts of the widget are chosen when it is drawn.
            Intent.ACTION_LOCALE_CHANGED -> followHeadphones(context)

            else -> super.onReceive(context, intent)
        }
    }

    /** After a restart of the phone, an update of the app, or when the widget is added. */
    override fun onUpdate(context: Context, manager: AppWidgetManager, widgetIds: IntArray) = followHeadphones(context)

    /** Before Android 12, the size is chosen when the app draws. */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        followHeadphones(context)

    private fun select(context: Context, level: NoiseLevel) = runInBackground {
        context.container.controller.announce(level)
        SelectLevelWorker.enqueue(context, level)
    }

    companion object {
        private const val ACTION_SELECT = "io.github.xavierchevalier.qc35tuner.SELECT_LEVEL"
        private const val LEVEL = "level"

        /** What a button sends when it is tapped. */
        fun selection(context: Context, level: NoiseLevel): PendingIntent = PendingIntent.getBroadcast(
            context,
            level.ordinal,
            Intent(context, NoiseWidgetReceiver::class.java)
                .setAction(ACTION_SELECT)
                .putExtra(LEVEL, level.name)
                // Android delivers it at once: the user is waiting.
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
}

/**
 * Unfolds or folds the widget when headphones come and go.
 *
 * The broadcast is only a reason to look: which headphones, and in which direction, is not read from it, because
 * Android skips some announcements. Connections made by this app cause some too.
 */
class HeadphonesConnectionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        // Another app can send any other action by the name of this class.
        if (intent.action in ANNOUNCEMENTS) followHeadphones(context)
    }

    companion object {
        val ANNOUNCEMENTS = listOf(
            BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
            BluetoothDevice.ACTION_ACL_DISCONNECTED,
            // Often the only one sent when Bluetooth is turned off. Not publicly documented.
            "android.bluetooth.a2dp.profile.action.ACTIVE_DEVICE_CHANGED"
        )
    }
}

private fun BroadcastReceiver.followHeadphones(context: Context) = runInBackground {
    if (context.container.controller.checkConnection()) ReadLevelWorker.enqueue(context)
}

/** Keeps the process alive after onReceive() has returned, for 10 seconds at least. */
private fun BroadcastReceiver.runInBackground(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(Dispatchers.Default).launch {
        try {
            block()
        } finally {
            pending.finish()
        }
    }
}
