package io.github.xavierchevalier.qc35tuner.protocol

/** Noise-cancelling levels a QC35 user can choose, strongest first. */
public enum class NoiseLevel(internal val code: Int) {
    HIGH(0x01),
    LOW(0x03),
    OFF(0x00)
    ;

    internal companion object {
        fun fromCode(code: Int): NoiseLevel? = entries.firstOrNull { it.code == code }
    }
}
