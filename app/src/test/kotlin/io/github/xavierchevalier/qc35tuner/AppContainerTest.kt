package io.github.xavierchevalier.qc35tuner

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.headphones.NoiseState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith

/** The other tests replace the container: this one checks that the real one can start. */
@RunWith(AndroidJUnit4::class)
class AppContainerTest {

    @Test
    fun `assembles an app that starts without any known level`(): Unit = runBlocking {
        val container = AppContainer.forDevice(ApplicationProvider.getApplicationContext<Context>())

        assertThat(container.controller.state.first()).isEqualTo(NoiseState())
    }
}
