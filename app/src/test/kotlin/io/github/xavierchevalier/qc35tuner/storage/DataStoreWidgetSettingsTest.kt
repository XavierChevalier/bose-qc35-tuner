package io.github.xavierchevalier.qc35tuner.storage

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.widget.PillPosition
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreWidgetSettingsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val scope = TestScope(UnconfinedTestDispatcher())
    private val settings by lazy {
        DataStoreWidgetSettings(
            PreferenceDataStoreFactory.create(scope = scope.backgroundScope) {
                folder.root.resolve("test.preferences_pb")
            }
        )
    }

    @Test
    fun `puts the pill in the center at first`() = scope.runTest {
        assertThat(settings.pillPosition.first()).isEqualTo(PillPosition.CENTER)
    }

    @Test
    fun `remembers every position`() = scope.runTest {
        PillPosition.entries.forEach { position ->
            settings.movePill(position)

            assertThat(settings.pillPosition.first()).isEqualTo(position)
        }
    }
}
