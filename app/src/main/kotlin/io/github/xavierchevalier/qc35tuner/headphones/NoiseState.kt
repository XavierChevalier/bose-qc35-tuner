package io.github.xavierchevalier.qc35tuner.headphones

import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel

/** What the app and the widget show. */
data class NoiseState(
    /** Last level confirmed by the headphones, or null when it is unknown. */
    val level: NoiseLevel? = null,
    /** Level being applied. */
    val pending: NoiseLevel? = null,
    /** Whether the headphones are being asked for their level. */
    val isReading: Boolean = false,
    /** Why the last exchange failed. Null as soon as another one starts. */
    val problem: Problem? = null,
    /** Whether the phone can play its sound on the headphones. */
    val isConnected: Boolean = false
)

/** Everything that can keep the user from changing the level. */
enum class Problem {
    PERMISSION_MISSING,
    BLUETOOTH_OFF,
    NO_HEADPHONES,
    UNREACHABLE,
    UNSUPPORTED
}
