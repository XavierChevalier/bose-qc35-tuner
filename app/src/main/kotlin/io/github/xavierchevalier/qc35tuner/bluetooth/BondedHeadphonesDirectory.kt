package io.github.xavierchevalier.qc35tuner.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import io.github.xavierchevalier.qc35tuner.headphones.Headphones
import io.github.xavierchevalier.qc35tuner.headphones.HeadphonesDirectory
import io.github.xavierchevalier.qc35tuner.headphones.Problem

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

    private fun isPermissionGranted(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun BluetoothDevice.playsAudio(): Boolean =
        bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO
}
