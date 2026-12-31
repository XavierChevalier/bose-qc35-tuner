package io.github.xavierchevalier.qc35tuner.update

/** A version of the app, such as 1.2.3. */
data class Version(val major: Int, val minor: Int, val patch: Int) : Comparable<Version> {
    override fun compareTo(other: Version) =
        compareValuesBy(this, other, Version::major, Version::minor, Version::patch)

    override fun toString() = "$major.$minor.$patch"

    companion object {
        private val FORMAT = Regex("""v?(\d{1,6})\.(\d{1,6})\.(\d{1,6})""")

        /** Null when it is not a plain version: a beta, for example, is not for everybody. */
        fun parse(text: String): Version? = FORMAT.matchEntire(text)?.destructured?.let { (major, minor, patch) ->
            Version(major.toInt(), minor.toInt(), patch.toInt())
        }
    }
}
