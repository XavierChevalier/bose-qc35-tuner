package io.github.xavierchevalier.qc35tuner.bluetooth

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Parcel
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.QC35
import io.github.xavierchevalier.qc35tuner.SPEAKER
import io.github.xavierchevalier.qc35tuner.headphones.Headphones
import io.github.xavierchevalier.qc35tuner.headphones.Problem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowBluetoothAdapter

@OptIn(ExperimentalCoroutinesApi::class)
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

    @Test
    @Config(sdk = [26, 30, 31, 36, 37])
    fun `knows which headphones are connected for sound`() {
        connectForMusic(QC35.address)
        assertThat(isConnected(QC35)).isTrue()

        connectForMusic(QC35.address)
        assertThat(isConnected(SPEAKER)).isFalse()
    }

    @Test
    fun `releases what it borrowed from Android`() {
        connectForMusic(QC35.address)

        isConnected(QC35)

        assertThat(shadowOf(adapter).hasActiveProfileProxy(BluetoothProfile.A2DP)).isFalse()
    }

    @Test
    fun `nothing is connected while Bluetooth is off`() {
        connectForMusic(QC35.address)
        shadowOf(adapter).setEnabled(false)

        assertThat(isConnected(QC35)).isFalse()
    }

    @Test
    @Config(sdk = [26, 30, 31, 36, 37])
    fun `does not know when Android refuses to answer`() {
        shadowOf(adapter).setProfileProxy(BluetoothProfile.A2DP, null)

        assertThat(isConnected(QC35)).isNull()
    }

    /** What happens while the Bluetooth service of the phone is starting. */
    @Test
    @Config(sdk = [26, 30, 31, 36, 37], shadows = [SlowBluetoothAdapter::class])
    fun `gives up when Android does not answer, and releases a late answer`() = runTest {
        val slowAdapter = Shadow.extract<SlowBluetoothAdapter>(adapter)

        assertThat(directory.isConnected(QC35)).isNull()
        assertThat(currentTime).isAtMost(3_000)

        val music = Shadow.newInstanceOf(BluetoothA2dp::class.java)
        slowAdapter.listener?.onServiceConnected(BluetoothProfile.A2DP, music)
        assertThat(slowAdapter.released).containsExactly(music)
    }

    private fun isConnected(headphones: Headphones) = runBlocking { directory.isConnected(headphones) }

    private fun connectForMusic(address: String) {
        val music = Shadow.newInstanceOf(BluetoothA2dp::class.java)
        shadowOf(music).addDevice(adapter.getRemoteDevice(address), BluetoothProfile.STATE_CONNECTED)
        shadowOf(adapter).setProfileProxy(BluetoothProfile.A2DP, music)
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

/** Accepts the question, and leaves the answer to the test. */
@Implements(BluetoothAdapter::class)
class SlowBluetoothAdapter : ShadowBluetoothAdapter() {
    var listener: BluetoothProfile.ServiceListener? = null
    val released = mutableListOf<BluetoothProfile>()

    @Implementation
    override fun getProfileProxy(context: Context, listener: BluetoothProfile.ServiceListener, profile: Int): Boolean {
        this.listener = listener
        return true
    }

    @Implementation
    override fun closeProfileProxy(profile: Int, proxy: BluetoothProfile) {
        released += proxy
    }
}
