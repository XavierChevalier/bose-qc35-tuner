package io.github.xavierchevalier.qc35tuner.storage

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreHeadphonesMemoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val scope = TestScope(UnconfinedTestDispatcher())
    private val memory by lazy {
        DataStoreHeadphonesMemory(
            PreferenceDataStoreFactory.create(scope = scope.backgroundScope) {
                folder.root.resolve("test.preferences_pb")
            }
        )
    }

    @Test
    fun `starts empty`() = scope.runTest {
        assertThat(memory.chosenAddress.first()).isNull()
        assertThat(memory.level.first()).isNull()
    }

    @Test
    fun `remembers every level`() = scope.runTest {
        NoiseLevel.entries.forEach { level ->
            memory.rememberLevel(HERE, level)

            assertThat(memory.level.first()).isEqualTo(level)
        }
    }

    @Test
    fun `choosing other headphones forgets the level of the previous ones`() = scope.runTest {
        memory.rememberLevel(HERE, NoiseLevel.LOW)

        memory.choose(ELSEWHERE)

        assertThat(memory.chosenAddress.first()).isEqualTo(ELSEWHERE)
        assertThat(memory.level.first()).isNull()
    }

    @Test
    fun `only forgets the level of the headphones that left`() = scope.runTest {
        memory.rememberLevel(HERE, NoiseLevel.OFF)

        memory.forgetLevel(ELSEWHERE)
        assertThat(memory.level.first()).isEqualTo(NoiseLevel.OFF)

        memory.forgetLevel(HERE)
        assertThat(memory.level.first()).isNull()
    }

    private companion object {
        const val HERE = "04:52:C7:00:00:01"
        const val ELSEWHERE = "04:52:C7:00:00:02"
    }
}
