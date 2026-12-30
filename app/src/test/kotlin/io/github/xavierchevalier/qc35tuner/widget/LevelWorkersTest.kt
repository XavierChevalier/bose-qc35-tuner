package io.github.xavierchevalier.qc35tuner.widget

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker.Result
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.TestApp
import io.github.xavierchevalier.qc35tuner.connected
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class LevelWorkersTest {

    private val app = ApplicationProvider.getApplicationContext<TestApp>()

    @Test
    fun `applies the level of the button`() = runTest {
        assertThat(select(NoiseLevel.OFF.name)).isEqualTo(Result.success())

        assertThat(app.link.applied).containsExactly(NoiseLevel.OFF)
        assertThat(app.drawings.last()).isEqualTo(connected(level = NoiseLevel.OFF))
    }

    @Test
    fun `does not apply a tap that Android interrupted earlier`() = runTest {
        app.link.level = NoiseLevel.LOW

        select(NoiseLevel.OFF.name, attempt = 1)

        assertThat(app.link.applied).isEmpty()
        assertThat(state()).isEqualTo(connected(level = NoiseLevel.LOW))
    }

    @Test
    fun `rejects an unknown level`() = runTest {
        assertThat(select("LOUD")).isEqualTo(Result.failure())
        assertThat(select(null)).isEqualTo(Result.failure())
        assertThat(app.link.reached).isEmpty()
    }

    @Test
    fun `reads the level without touching it`() = runTest {
        app.link.level = NoiseLevel.LOW

        read()

        assertThat(app.link.applied).isEmpty()
        assertThat(state()).isEqualTo(connected(level = NoiseLevel.LOW))
    }

    @Test
    fun `lets the headphones settle before it reads`() = runTest {
        read()

        assertThat(currentTime).isAtLeast(2_000)
    }

    @Test
    fun `does not interrupt a reading to start another one`() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)

        ReadLevelWorker.enqueue(app)
        val first = readings()
        ReadLevelWorker.enqueue(app)

        assertThat(first).hasSize(1)
        assertThat(readings()).isEqualTo(first)
    }

    @Test
    fun `does not complain when a reading that nobody asked fails`() = runTest {
        app.link.failure = IOException()

        read()

        assertThat(state()).isEqualTo(connected())
    }

    private fun readings() =
        WorkManager.getInstance(app).getWorkInfosForUniqueWork(ReadLevelWorker.UNIQUE_NAME).get().map { it.id }

    private suspend fun state() = app.container.controller.state.first()

    private suspend fun read() = worker<ReadLevelWorker>().build().doWork()

    private suspend fun select(level: String?, attempt: Int = 0): Result = worker<SelectLevelWorker>()
        .setInputData(workDataOf(SelectLevelWorker.LEVEL to level))
        .setRunAttemptCount(attempt)
        .build()
        .doWork()

    private inline fun <reified W : CoroutineWorker> worker() = TestListenableWorkerBuilder<W>(app)
}
