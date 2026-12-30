package io.github.xavierchevalier.qc35tuner.widget

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker.Result
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.TestApp
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SelectLevelWorkerTest {

    private val app = ApplicationProvider.getApplicationContext<TestApp>()

    @Test
    fun `applies the level of the button`() = runBlocking {
        assertThat(run(NoiseLevel.OFF.name)).isEqualTo(Result.success())

        assertThat(app.link.applied).containsExactly(NoiseLevel.OFF)
        assertThat(app.widgetRedraws).isGreaterThan(0)
    }

    @Test
    fun `does not apply a tap that Android interrupted earlier`() = runBlocking {
        app.link.level = NoiseLevel.LOW

        run(NoiseLevel.OFF.name, attempt = 1)

        assertThat(app.link.applied).isEmpty()
        assertThat(app.container.controller.state.first().level).isEqualTo(NoiseLevel.LOW)
    }

    @Test
    fun `rejects an unknown level`() = runBlocking {
        assertThat(run("LOUD")).isEqualTo(Result.failure())
        assertThat(run(null)).isEqualTo(Result.failure())
        assertThat(app.link.reached).isEmpty()
    }

    @Test
    fun `keeps a single request at a time`() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)

        NoiseLevel.entries.forEach { SelectLevelWorker.enqueue(app, it) }

        val requests = WorkManager.getInstance(app).getWorkInfosForUniqueWork(SelectLevelWorker.UNIQUE_NAME).get()
        assertThat(requests).hasSize(1)
    }

    private suspend fun run(level: String?, attempt: Int = 0): Result =
        TestListenableWorkerBuilder<SelectLevelWorker>(app)
            .setInputData(workDataOf(SelectLevelWorker.LEVEL to level))
            .setRunAttemptCount(attempt)
            .build()
            .doWork()
}
