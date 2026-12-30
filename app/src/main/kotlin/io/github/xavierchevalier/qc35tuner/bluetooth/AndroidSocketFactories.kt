package io.github.xavierchevalier.qc35tuner.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import io.github.xavierchevalier.qc35tuner.headphones.Headphones
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.lang.reflect.InvocationTargetException
import java.util.UUID

/** Connects to the serial port service the headphones advertise. Uses public API only. */
class SerialPortSocketFactory(private val adapter: BluetoothAdapter) : HeadphonesSocketFactory {

    @SuppressLint("MissingPermission") // HeadphonesDirectory.blocker() has checked it.
    override fun create(headphones: Headphones): HeadphonesSocket = AndroidHeadphonesSocket(
        adapter.getRemoteDevice(headphones.address).createRfcommSocketToServiceRecord(SERIAL_PORT_PROFILE)
    )

    private companion object {
        val SERIAL_PORT_PROFILE: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}

/**
 * Connects straight to an RFCOMM [channel], for headphones that do not advertise their serial port.
 *
 * Android only documents connecting by service UUID, but that service is sometimes missing from what a QC35 advertises.
 * The method used here is private; Google lists it as "unsupported", which means allowed, from Android 9 to 17.
 * See docs/adr/0001-connexion-rfcomm.md.
 */
class FixedChannelSocketFactory(private val adapter: BluetoothAdapter, private val channel: Int) :
    HeadphonesSocketFactory {

    @SuppressLint("DiscouragedPrivateApi")
    override fun create(headphones: Headphones): HeadphonesSocket {
        val device = adapter.getRemoteDevice(headphones.address)
        try {
            val createSocket =
                BluetoothDevice::class.java.getDeclaredMethod("createRfcommSocket", Int::class.javaPrimitiveType)
            return AndroidHeadphonesSocket(createSocket.invoke(device, channel) as BluetoothSocket)
        } catch (exception: InvocationTargetException) {
            throw exception.targetException
        } catch (exception: ReflectiveOperationException) {
            throw IOException("This Android version hides RFCOMM channels", exception)
        }
    }
}

private class AndroidHeadphonesSocket(private val socket: BluetoothSocket) : HeadphonesSocket {
    override val input: InputStream get() = socket.inputStream
    override val output: OutputStream get() = socket.outputStream

    @SuppressLint("MissingPermission") // HeadphonesDirectory.blocker() has checked it.
    override fun connect() = socket.connect()

    override fun close() = socket.close()
}
