package io.github.xavierchevalier.qc35tuner.protocol

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** A connection that replays [answers] and records everything it is sent. */
internal class FakeHeadphones(answers: String, private val chunkSize: Int = Int.MAX_VALUE) : BmapConnection {

    override val input: InputStream = object : ByteArrayInputStream(hex(answers)) {
        // RFCOMM may deliver a packet in several pieces.
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            super.read(buffer, offset, minOf(length, chunkSize))
    }

    override val output = ByteArrayOutputStream()

    val received: String get() = output.toByteArray().joinToString(" ") { "%02x".format(it) }

    override fun close() = Unit
}

internal fun hex(text: String): ByteArray =
    text.split(' ').filter(String::isNotBlank).map { it.toInt(radix = 16).toByte() }.toByteArray()
