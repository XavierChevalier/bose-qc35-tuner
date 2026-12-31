package io.github.xavierchevalier.qc35tuner.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_IDS
import android.appwidget.AppWidgetProviderInfo
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.AppContainer
import io.github.xavierchevalier.qc35tuner.QC35
import io.github.xavierchevalier.qc35tuner.R
import io.github.xavierchevalier.qc35tuner.TestApp
import io.github.xavierchevalier.qc35tuner.connected
import io.github.xavierchevalier.qc35tuner.headphones.NoiseState
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** From what Android sends to what reaches the headphones and the widget. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [26, 31, 37])
class ReceiversTest {

    private val app = ApplicationProvider.getApplicationContext<TestApp>()

    @Before
    fun setUp() = WorkManagerTestInitHelper.initializeTestWorkManager(app)

    @Test
    fun `follows the headphones whatever Android announces`(): Unit = runBlocking {
        HeadphonesConnectionReceiver.ANNOUNCEMENTS.forEach { action ->
            app.directory.connected = QC35
            broadcast(action)
            awaitDrawing { it.isConnected }

            app.directory.connected = null
            broadcast(action)
            awaitDrawing { !it.isConnected }
        }
    }

    @Test
    fun `reads the level of headphones that arrive`(): Unit = runBlocking {
        app.link.level = NoiseLevel.LOW

        broadcast(HeadphonesConnectionReceiver.ANNOUNCEMENTS.first())

        awaitDrawing { it == connected(level = NoiseLevel.LOW) }
    }

    @Test
    fun `reads nothing when the headphones leave`(): Unit = runBlocking {
        app.directory.connected = null

        broadcast(BluetoothDevice.ACTION_ACL_DISCONNECTED)

        awaitDrawing { !it.isConnected }
        delay(100)
        assertThat(WorkManager.getInstance(app).getWorkInfosForUniqueWork(ReadLevelWorker.UNIQUE_NAME).get()).isEmpty()
    }

    /** Another app can send any action to this receiver by its name. */
    @Test
    fun `ignores what the system does not send`() {
        app.sendBroadcast(Intent("anything").setClass(app, HeadphonesConnectionReceiver::class.java))
        shadowOf(app.mainLooper).idle()
        Thread.sleep(100)

        assertThat(app.drawings).isEmpty()
    }

    @Test
    fun `a new widget shows the headphones at once`(): Unit = runBlocking {
        broadcast(
            Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(EXTRA_APPWIDGET_IDS, intArrayOf(1))
        )

        awaitDrawing { it.isConnected }
    }

    @Test
    fun `the widget speaks the new language of the phone`(): Unit = runBlocking {
        broadcast(Intent.ACTION_LOCALE_CHANGED)

        awaitDrawing { it.isConnected }
    }

    /** Before Android 12, nothing else adapts it to its new size. */
    @Test
    fun `is drawn again when the user resizes it`(): Unit = runBlocking {
        broadcast(
            Intent(AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED)
                .setClass(app, NoiseWidgetReceiver::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 1)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS, Bundle())
        )

        awaitDrawing { it.isConnected }
    }

    /** Drawn by the real container: this is the only test of what links it to the widget. */
    @Test
    fun `each button of the widget applies its own level`(): Unit = runBlocking {
        val widgets = shadowOf(AppWidgetManager.getInstance(app))
        val receiver = ComponentName(app, NoiseWidgetReceiver::class.java)
        widgets.addBoundWidget(1, AppWidgetProviderInfo().apply { provider = receiver })
        val container = AppContainer.forDevice(app)
        container.widgetSettings.movePill(PillPosition.RIGHT)
        container.controller.announce(NoiseLevel.HIGH)
        val widget = widgets.getViewFor(1)
        val gravity = widget.findViewById<LinearLayout>(R.id.cells).gravity
        assertThat(gravity and Gravity.HORIZONTAL_GRAVITY_MASK).isEqualTo(Gravity.RIGHT)
        assertThat(widget.findViewById<View>(R.id.level_high_icon).isEnabled).isFalse()

        mapOf(
            R.id.level_high to NoiseLevel.HIGH,
            R.id.level_low to NoiseLevel.LOW,
            R.id.level_off to NoiseLevel.OFF
        ).forEach { (button, level) ->
            widget.findViewById<View>(button).performClick()
            shadowOf(app.mainLooper).idle()

            awaitDrawing { it == connected(level = level) }
            assertThat(app.link.applied.last()).isEqualTo(level)
        }
    }

    @Test
    fun `shows the tap at once, and the last one wins`(): Unit = runBlocking {
        app.link.holdAnswers()
        tap(NoiseLevel.LOW)
        awaitDrawing { it.pending == NoiseLevel.LOW }

        tap(NoiseLevel.OFF)
        awaitDrawing { it.pending == NoiseLevel.OFF }
        app.link.answer()

        awaitDrawing { it == connected(level = NoiseLevel.OFF) }
        assertThat(app.link.applied.last()).isEqualTo(NoiseLevel.OFF)
    }

    private fun tap(level: NoiseLevel) {
        NoiseWidgetReceiver.selection(app, level).send()
        shadowOf(app.mainLooper).idle()
    }

    private suspend fun awaitDrawing(isExpected: (NoiseState) -> Boolean) = withTimeout(10_000) {
        while (app.drawings.lastOrNull()?.let(isExpected) != true) delay(10)
    }

    private suspend fun broadcast(action: String) = broadcast(Intent(action))

    /**
     * Through Android, so that the declarations of the manifest are tested too.
     *
     * Android calls the last receiver once the others have finished. It would kill an app that never does.
     */
    private suspend fun broadcast(intent: Intent) {
        val finished = CompletableDeferred<Unit>()
        val last = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                finished.complete(Unit)
            }
        }
        app.sendOrderedBroadcast(intent.setPackage(app.packageName), null, last, null, 0, null, null)
        withTimeout(10_000) {
            while (!finished.isCompleted) {
                shadowOf(app.mainLooper).idle()
                delay(10)
            }
        }
    }
}
