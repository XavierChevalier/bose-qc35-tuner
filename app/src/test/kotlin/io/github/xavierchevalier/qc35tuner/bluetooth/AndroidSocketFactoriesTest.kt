package io.github.xavierchevalier.qc35tuner.bluetooth

import android.bluetooth.BluetoothManager
import android.content.Context
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.QC35
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The private method behind [FixedChannelSocketFactory] exists on each Android version tested.
 * Whether Android lets apps call it can only be checked on a device.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [26, 31, 36])
class AndroidSocketFactoriesTest {

    private val adapter =
        checkNotNull(ApplicationProvider.getApplicationContext<Context>().getSystemService<BluetoothManager>()).adapter

    @Before
    fun setUp() {
        shadowOf(adapter).setEnabled(true)
    }

    @Test
    fun `creates a socket for a channel`() {
        FixedChannelSocketFactory(adapter, channel = 8).create(QC35).use { assertThat(it).isNotNull() }
    }

    @Test
    fun `creates a socket for the serial port service`() {
        SerialPortSocketFactory(adapter).create(QC35).use { assertThat(it).isNotNull() }
    }
}
