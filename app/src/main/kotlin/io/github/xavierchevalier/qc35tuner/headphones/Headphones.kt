package io.github.xavierchevalier.qc35tuner.headphones

/** Headphones already paired with this phone. */
data class Headphones(val address: String, val name: String) {

    /** Whether the name is one Bose gives to a QC35. Owners can rename them, so this only ranks candidates. */
    val looksLikeQc35: Boolean get() = QC35_NAME.containsMatchIn(name)

    /** The address identifies its owner: keep it out of logs and crash reports. */
    override fun toString(): String = "Headphones(name=$name)"

    private companion object {
        val QC35_NAME = Regex("""(QC|QuietComfort)\s?35""", RegexOption.IGNORE_CASE)
    }
}
