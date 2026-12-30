package io.github.xavierchevalier.qc35tuner.headphones

/** Headphones already paired with this phone. */
data class Headphones(val address: String, val name: String) {

    /**
     * Whether the name is one Bose gives to a QC35.
     *
     * A single match is controlled without asking the user, so widening this check means talking to other devices.
     * Owners can rename their headphones: those are not recognised, and the user has to choose them.
     */
    val looksLikeQc35: Boolean get() = QC35_NAME.containsMatchIn(name)

    /** The address identifies its owner: keep it out of logs and crash reports. */
    override fun toString(): String = "Headphones(name=$name)"

    private companion object {
        val QC35_NAME = Regex("""(QC|QuietComfort)\s?35""", RegexOption.IGNORE_CASE)
    }
}
