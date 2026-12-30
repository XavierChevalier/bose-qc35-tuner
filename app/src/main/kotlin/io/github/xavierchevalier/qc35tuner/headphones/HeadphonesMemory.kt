package io.github.xavierchevalier.qc35tuner.headphones

import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import kotlinx.coroutines.flow.Flow

/** What survives the process. */
interface HeadphonesMemory {

    /** Address of the headphones the user picked, or null. */
    val chosenAddress: Flow<String?>

    /** Last level the headphones confirmed, or null. */
    val level: Flow<NoiseLevel?>

    /** Remembers the headphones to control and forgets the level of the previous ones. */
    suspend fun choose(address: String)

    suspend fun rememberLevel(address: String, level: NoiseLevel)

    /** Forgets the level if it came from the headphones at [address]. */
    suspend fun forgetLevel(address: String)
}
