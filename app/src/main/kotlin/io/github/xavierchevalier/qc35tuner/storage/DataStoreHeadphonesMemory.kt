package io.github.xavierchevalier.qc35tuner.storage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.xavierchevalier.qc35tuner.headphones.HeadphonesMemory
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class DataStoreHeadphonesMemory(private val store: DataStore<Preferences>) : HeadphonesMemory {

    override val chosenAddress: Flow<String?> = store.data.map { it[CHOSEN_ADDRESS] }.distinctUntilChanged()

    override val level: Flow<NoiseLevel?> = store.data
        .map { preferences -> NoiseLevel.entries.firstOrNull { it.name == preferences[LEVEL] } }
        .distinctUntilChanged()

    override suspend fun choose(address: String) {
        store.edit { preferences ->
            preferences[CHOSEN_ADDRESS] = address
            preferences.remove(LEVEL)
        }
    }

    override suspend fun rememberLevel(level: NoiseLevel) {
        store.edit { it[LEVEL] = level.name }
    }

    override suspend fun forgetLevel() {
        store.edit { it.remove(LEVEL) }
    }

    private companion object {
        val CHOSEN_ADDRESS = stringPreferencesKey("chosen_address")
        val LEVEL = stringPreferencesKey("level")
    }
}
