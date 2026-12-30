package io.github.xavierchevalier.qc35tuner.bluetooth

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.os.Parcel
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.headphones.Problem
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
class BondedHeadphonesDirectoryTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val adapter = checkNotNull(app.getSystemService<BluetoothManager>()).adapter
    private val directory = BondedHeadphonesDirectory(app, adapter)

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        shadowOf(adapter).setEnabled(true)
    }

    @Test
    fun `needs the permission first, then Bluetooth`() {
        assertThat(directory.blocker()).isNull()

        shadowOf(adapter).setEnabled(false)
        assertThat(directory.blocker()).isEqualTo(Problem.BLUETOOTH_OFF)

        shadowOf(app).denyPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        assertThat(directory.blocker()).isEqualTo(Problem.PERMISSION_MISSING)
        assertThat(directory.paired()).isEmpty()
    }

    @Test
    @Config(sdk = [30])
    fun `needs no runtime permission before Android 12`() {
        shadowOf(app).denyPermissions(Manifest.permission.BLUETOOTH_CONNECT)

        assertThat(directory.blocker()).isNull()
    }

    @Test
    fun `reports a phone without Bluetooth`() {
        assertThat(BondedHeadphonesDirectory(app, adapter = null).blocker()).isEqualTo(Problem.BLUETOOTH_OFF)
    }

    @Test
    fun `lists audio devices only, QC35 first`() {
        pair(
            device("00:00:00:00:00:01", "Car", BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE),
            device("00:00:00:00:00:02", "Keyboard", BluetoothClass.Device.PERIPHERAL_KEYBOARD),
            device("00:00:00:00:00:03", "Bose QC35 II", BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES),
            device("00:00:00:00:00:04", "Bose QC35", BluetoothClass.Device.Major.UNCATEGORIZED)
        )

        assertThat(directory.paired().map { it.name }).containsExactly("Bose QC35", "Bose QC35 II", "Car").inOrder()
    }

    @Test
    fun `ignores the low energy twin of the headphones`() {
        val twin = device("00:00:00:00:00:05", "LE-Bose QC35 II", BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES)
        shadowOf(twin).setType(BluetoothDevice.DEVICE_TYPE_LE)
        pair(twin)

        assertThat(directory.paired()).isEmpty()
    }

    private fun pair(vararg devices: BluetoothDevice) = shadowOf(adapter).setBondedDevices(devices.toSet())

    private fun device(address: String, name: String, deviceClass: Int): BluetoothDevice =
        adapter.getRemoteDevice(address).also {
            shadowOf(it).setName(name)
            shadowOf(it).setType(BluetoothDevice.DEVICE_TYPE_CLASSIC)
            shadowOf(it).setBluetoothClass(bluetoothClass(deviceClass))
        }

    /** The constructor is private; a parcel is the public way in. */
    private fun bluetoothClass(value: Int): BluetoothClass {
        val parcel = Parcel.obtain()
        try {
            parcel.writeInt(value)
            parcel.setDataPosition(0)
            return BluetoothClass.CREATOR.createFromParcel(parcel)
        } finally {
            parcel.recycle()
        }
    }
}
