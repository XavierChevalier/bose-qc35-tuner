package io.github.xavierchevalier.qc35tuner

import io.github.xavierchevalier.qc35tuner.headphones.Headphones
import io.github.xavierchevalier.qc35tuner.headphones.HeadphonesDirectory
import io.github.xavierchevalier.qc35tuner.headphones.HeadphonesLink
import io.github.xavierchevalier.qc35tuner.headphones.HeadphonesMemory
import io.github.xavierchevalier.qc35tuner.headphones.NoiseState
import io.github.xavierchevalier.qc35tuner.headphones.Problem
import io.github.xavierchevalier.qc35tuner.protocol.BmapConnection
import io.github.xavierchevalier.qc35tuner.protocol.BmapSession
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import io.github.xavierchevalier.qc35tuner.update.Release
import io.github.xavierchevalier.qc35tuner.update.Releases
import io.github.xavierchevalier.qc35tuner.widget.PillPosition
import io.github.xavierchevalier.qc35tuner.widget.WidgetSettings
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

val QC35 = Headphones(address = "04:52:C7:00:00:01", name = "Bose QC35 II")
val SPEAKER = Headphones(address = "04:52:C7:00:00:02", name = "Kitchen speaker")

/** What the controller knows while the headphones are connected. */
fun connected(
    level: NoiseLevel? = null,
    pending: NoiseLevel? = null,
    isReading: Boolean = false,
    problem: Problem? = null
) = NoiseState(level, pending, isReading, problem, isConnected = true)

class FakeDirectory(var devices: List<Headphones> = listOf(QC35), var problem: Problem? = null) : HeadphonesDirectory {
    /** Set it to null to take the headphones away. */
    var connected: Headphones? = QC35

    /** Whether Android tells who is connected. */
    var isSilent = false

    /** When set, Android waits for it before it tells who was connected. */
    var slowAnswer: CompletableDeferred<Unit>? = null

    override fun blocker() = problem

    override fun paired() = if (problem == null) devices else emptyList()

    override suspend fun isConnected(headphones: Headphones): Boolean? {
        val answer = problem == null && headphones == connected
        slowAnswer?.await()
        return answer.takeUnless { isSilent }
    }
}

class FakeMemory : HeadphonesMemory {
    override val chosenAddress = MutableStateFlow<String?>(null)
    override val level = MutableStateFlow<NoiseLevel?>(null)

    override suspend fun choose(address: String) {
        chosenAddress.value = address
        level.value = null
    }

    override suspend fun rememberLevel(level: NoiseLevel) {
        this.level.value = level
    }

    override suspend fun forgetLevel() {
        level.value = null
    }
}

class FakeWidgetSettings : WidgetSettings {
    override val pillPosition = MutableStateFlow(PillPosition.CENTER)

    override suspend fun movePill(position: PillPosition) {
        pillPosition.value = position
    }
}

/** Publishes nothing until a test says so. */
class FakeReleases : Releases {
    var latest: Release? = null
    var isOnline = true
    var checks = 0
    var downloads = 0

    /** Called in the middle of the download. */
    var onDownload: suspend () -> Unit = {}

    override suspend fun latest(): Release? {
        checks++
        if (!isOnline) throw IOException("offline")
        return latest
    }

    override suspend fun download(release: Release, destination: File, onProgress: (Int) -> Unit) {
        downloads++
        onProgress(50)
        destination.writeText("half")
        onDownload()
        if (!isOnline) throw IOException("offline")
        destination.writeText(release.version.toString())
    }
}

/** Headphones that keep their level between conversations, and can misbehave on demand. */
class FakeLink(var level: NoiseLevel = NoiseLevel.HIGH) : HeadphonesLink {
    var failure: Exception? = null
    var failureOf: Map<Headphones, Exception> = emptyMap()
    val applied = mutableListOf<NoiseLevel>()
    val reached = mutableListOf<Headphones>()

    /** When set, conversations wait for [answer]. */
    private val gate = MutableStateFlow<CompletableDeferred<Unit>?>(null)

    fun holdAnswers() {
        gate.value = CompletableDeferred()
    }

    fun answer() {
        gate.value?.complete(Unit)
    }

    override suspend fun <T> converse(headphones: Headphones, exchange: (BmapSession) -> T): T {
        reached += headphones
        gate.first()?.await()
        (failureOf[headphones] ?: failure)?.let { throw it }
        val connection = SimulatedQc35(level)
        return exchange(BmapSession.open(connection)).also {
            if (connection.level != level) level = connection.level
            connection.requestedLevel?.let(applied::add)
        }
    }
}

/** Answers like a QC35, in memory. */
class SimulatedQc35(var level: NoiseLevel) : BmapConnection {
    var requestedLevel: NoiseLevel? = null
        private set

    private var answers = ByteArrayInputStream(ByteArray(0))
    override val input = object : InputStream() {
        override fun read(): Int = answers.read()

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = answers.read(buffer, offset, length)
    }
    override val output = object : ByteArrayOutputStream() {
        override fun flush() {
            answers = ByteArrayInputStream(answerTo(toByteArray()))
            reset()
        }
    }

    override fun close() = Unit

    private fun answerTo(request: ByteArray): ByteArray = when (request.toList().take(3)) {
        listOf<Byte>(0, 1, 1) -> GREETING

        listOf<Byte>(1, 6, 1) -> status()

        listOf<Byte>(1, 6, 2) -> {
            level = CODES.entries.first { it.value == request[4] }.key
            requestedLevel = level
            status()
        }

        else -> byteArrayOf(request[0], request[1], 4, 1, 4)
    }

    private fun status() = byteArrayOf(1, 6, 3, 2, CODES.getValue(level), 0x0b)

    companion object {
        val GREETING = byteArrayOf(0, 1, 3, 5) + "1.0.4".toByteArray()

        private val CODES = mapOf<NoiseLevel, Byte>(NoiseLevel.HIGH to 1, NoiseLevel.LOW to 3, NoiseLevel.OFF to 0)
    }
}
