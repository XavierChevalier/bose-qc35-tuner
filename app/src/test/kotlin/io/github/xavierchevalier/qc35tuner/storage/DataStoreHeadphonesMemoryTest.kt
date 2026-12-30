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
            memory.rememberLevel(level)

            assertThat(memory.level.first()).isEqualTo(level)
        }
    }

    @Test
    fun `choosing other headphones forgets the level of the previous ones`() = scope.runTest {
        memory.rememberLevel(NoiseLevel.LOW)

        memory.choose(ADDRESS)

        assertThat(memory.chosenAddress.first()).isEqualTo(ADDRESS)
        assertThat(memory.level.first()).isNull()
    }

    @Test
    fun `forgets the level but not the headphones`() = scope.runTest {
        memory.choose(ADDRESS)
        memory.rememberLevel(NoiseLevel.OFF)

        memory.forgetLevel()

        assertThat(memory.level.first()).isNull()
        assertThat(memory.chosenAddress.first()).isEqualTo(ADDRESS)
    }

    private companion object {
        const val ADDRESS = "04:52:C7:00:00:01"
    }
}
