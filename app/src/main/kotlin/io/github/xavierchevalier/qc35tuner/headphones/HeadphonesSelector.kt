package io.github.xavierchevalier.qc35tuner.headphones

import kotlinx.coroutines.flow.first

/** Decides which of the paired headphones to control. */
class HeadphonesSelector(private val directory: HeadphonesDirectory, private val memory: HeadphonesMemory) {

    /** The headphones the user chose, else the only QC35 around, else null: the user has to choose. */
    suspend fun current(): Headphones? {
        val paired = directory.paired()
        val chosen = memory.chosenAddress.first()
        return paired.firstOrNull { it.address == chosen } ?: paired.singleOrNull(Headphones::looksLikeQc35)
    }
}
