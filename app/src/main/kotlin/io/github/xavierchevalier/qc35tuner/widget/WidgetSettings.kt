package io.github.xavierchevalier.qc35tuner.widget

import kotlinx.coroutines.flow.Flow

/** Where the pill is in the cells of the widget while the headphones are away. */
enum class PillPosition { LEFT, CENTER, RIGHT }

/** What the user decides about the look of the widget. */
interface WidgetSettings {
    val pillPosition: Flow<PillPosition>

    suspend fun movePill(position: PillPosition)
}
