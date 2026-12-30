package io.github.xavierchevalier.qc35tuner.widget

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Intent
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.QC35
import io.github.xavierchevalier.qc35tuner.TestApp
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class HeadphonesDisconnectedReceiverTest {

    private val app = ApplicationProvider.getApplicationContext<TestApp>()

    @Test
    fun `forgets the level once the headphones are gone`(): Unit = runBlocking {
        app.memory.rememberLevel(QC35.address, NoiseLevel.OFF)

        broadcast(BluetoothDevice.ACTION_ACL_DISCONNECTED)

        withTimeout(10_000) { app.memory.level.first { it == null } }
    }

    @Test
    fun `ignores any other action`(): Unit = runBlocking {
        app.memory.rememberLevel(QC35.address, NoiseLevel.OFF)

        HeadphonesDisconnectedReceiver().onReceive(app, Intent(BluetoothDevice.ACTION_ACL_CONNECTED))

        assertThat(app.memory.level.value).isEqualTo(NoiseLevel.OFF)
    }

    /** Through Android, so that the declaration in the manifest is tested too. */
    private fun broadcast(action: String) {
        val device = checkNotNull(app.getSystemService<BluetoothManager>()).adapter.getRemoteDevice(QC35.address)
        app.sendBroadcast(
            Intent(action)
                .setPackage(app.packageName)
                .putExtra(BluetoothDevice.EXTRA_DEVICE, device)
        )
        shadowOf(app.mainLooper).idle()
    }
}
