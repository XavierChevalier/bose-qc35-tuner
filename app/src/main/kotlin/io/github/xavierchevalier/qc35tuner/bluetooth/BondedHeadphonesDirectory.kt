package io.github.xavierchevalier.qc35tuner.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import io.github.xavierchevalier.qc35tuner.headphones.Headphones
import io.github.xavierchevalier.qc35tuner.headphones.HeadphonesDirectory
import io.github.xavierchevalier.qc35tuner.headphones.Problem
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/** Lists the devices paired in Android's settings. Never scans, so it needs neither location nor scan permission. */
class BondedHeadphonesDirectory(private val context: Context, private val adapter: BluetoothAdapter?) :
    HeadphonesDirectory {

    override fun blocker(): Problem? = when {
        !isPermissionGranted() -> Problem.PERMISSION_MISSING
        adapter?.isEnabled != true -> Problem.BLUETOOTH_OFF
        else -> null
    }

    @SuppressLint("MissingPermission") // blocker() checks it.
    override fun paired(): List<Headphones> {
        if (blocker() != null) return emptyList()
        return adapter?.bondedDevices.orEmpty()
            .filter { it.type != BluetoothDevice.DEVICE_TYPE_LE }
            .map { device -> device to Headphones(device.address, device.name ?: device.address) }
            .filter { (device, headphones) -> headphones.looksLikeQc35 || device.playsAudio() }
            .map { (_, headphones) -> headphones }
            .sortedWith(compareByDescending(Headphones::looksLikeQc35).thenBy(Headphones::name))
    }

    @SuppressLint("MissingPermission") // blocker() checks it.
    override suspend fun isConnected(headphones: Headphones): Boolean? {
        if (adapter == null || blocker() != null) return false
        return withTimeoutOrNull(PROFILE_TIMEOUT) {
            val music = adapter.awaitMusicProfile() ?: return@withTimeoutOrNull null
            try {
                val device = adapter.getRemoteDevice(headphones.address)
                music.getConnectionState(device) == BluetoothProfile.STATE_CONNECTED
            } finally {
                adapter.closeProfileProxy(BluetoothProfile.A2DP, music)
            }
        }
    }

    /** Android only answers while its Bluetooth service runs, and possibly long after the caller has given up. */
    private suspend fun BluetoothAdapter.awaitMusicProfile(): BluetoothProfile? {
        val answer = CompletableDeferred<BluetoothProfile>()
        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                answer.complete(proxy)
                if (answer.isCancelled) closeProfileProxy(profile, proxy)
            }

            override fun onServiceDisconnected(profile: Int) = Unit
        }
        try {
            val isAsked = getProfileProxy(context, listener, BluetoothProfile.A2DP)
            return if (isAsked) answer.await() else null
        } finally {
            answer.cancel()
        }
    }

    private fun isPermissionGranted(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun BluetoothDevice.playsAudio(): Boolean =
        bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO

    private companion object {
        val PROFILE_TIMEOUT = 2.seconds
    }
}
