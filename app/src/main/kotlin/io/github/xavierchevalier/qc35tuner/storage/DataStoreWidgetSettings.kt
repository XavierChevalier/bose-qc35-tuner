package io.github.xavierchevalier.qc35tuner.storage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.xavierchevalier.qc35tuner.widget.PillPosition
import io.github.xavierchevalier.qc35tuner.widget.WidgetSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class DataStoreWidgetSettings(private val store: DataStore<Preferences>) : WidgetSettings {

    override val pillPosition: Flow<PillPosition> = store.data
        .map { preferences ->
            PillPosition.entries.firstOrNull { it.name == preferences[PILL_POSITION] } ?: PillPosition.CENTER
        }
        .distinctUntilChanged()

    override suspend fun movePill(position: PillPosition) {
        store.edit { it[PILL_POSITION] = position.name }
    }

    private companion object {
        val PILL_POSITION = stringPreferencesKey("pill_position")
    }
}
