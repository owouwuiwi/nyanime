package tachiyomi.domain.release.model

/** Public versions have four numeric components. The two transition releases follow 0.87.0.0. */
data class ReleaseVersion private constructor(private val components: List<Int>) : Comparable<ReleaseVersion> {
    private val order = transitionOrder[components] ?: (components + 0)

    override fun compareTo(other: ReleaseVersion): Int {
        order.zip(other.order).forEach { (current, candidate) ->
            val comparison = current.compareTo(candidate)
            if (comparison != 0) return comparison
        }
        return 0
    }

    override fun toString(): String = components.joinToString(".")

    companion object {
        private val transitionOrder = mapOf(
            listOf(1, 0, 0, 0) to listOf(0, 87, 0, 0, 1),
            listOf(1, 0, 1, 0) to listOf(0, 87, 0, 0, 2),
        )
        private val pattern = Regex("^v?(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)$")
        private val legacyInstalled = Regex("^(v?\\d+\\.\\d+\\.\\d+\\.\\d+)-\\d+$")

        fun parse(value: String?): ReleaseVersion? {
            val match = value?.let(pattern::matchEntire) ?: return null
            val numbers = match.groupValues.drop(1).map { it.toIntOrNull() ?: return null }
            return ReleaseVersion(numbers)
        }

        /** The old Android versionName had a commit suffix; it is never a new public release. */
        fun installed(value: String?): ReleaseVersion? = parse(value) ?: value
            ?.let(legacyInstalled::matchEntire)?.groupValues?.get(1)?.let(::parse)
    }
}
