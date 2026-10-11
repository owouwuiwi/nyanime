package eu.kanade.tachiyomi.ui.reader.viewer

/** Maps the native decoder's regions to the dimensions exposed by the page renderer. */
internal class QualityPageGeometry private constructor(
    val sourceWidth: Int,
    val sourceHeight: Int,
    renderedWidth: Int,
    renderedHeight: Int,
) {
    private val sourcePerRenderedX = sourceWidth.toFloat() / renderedWidth
    private val sourcePerRenderedY = sourceHeight.toFloat() / renderedHeight

    fun sourceX(renderedX: Float): Float = renderedX * sourcePerRenderedX
    fun sourceY(renderedY: Float): Float = renderedY * sourcePerRenderedY
    fun renderedX(sourceX: Int): Float = sourceX / sourcePerRenderedX
    fun renderedY(sourceY: Int): Float = sourceY / sourcePerRenderedY
    fun sourceScale(renderedScale: Float): Float =
        renderedScale / maxOf(sourcePerRenderedX, sourcePerRenderedY)

    companion object {
        fun resolve(
            sourceWidth: Int,
            sourceHeight: Int,
            renderedWidth: Int,
            renderedHeight: Int,
            sampledByRenderer: Boolean,
        ): QualityPageGeometry? {
            if (minOf(sourceWidth, sourceHeight, renderedWidth, renderedHeight) <= 0) return null
            if (sourceWidth != renderedWidth || sourceHeight != renderedHeight) {
                if (!sampledByRenderer) return null
                // Coil asks the same decoder for a power-of-two sample. The decoded edge
                // can round down or up by one pixel, so use each axis's actual dimensions.
                var sample = 2L
                val largestDimension = maxOf(sourceWidth, sourceHeight).toLong()
                while (sample <= largestDimension &&
                    (!matchesSample(sourceWidth, renderedWidth, sample) ||
                        !matchesSample(sourceHeight, renderedHeight, sample))
                ) {
                    sample *= 2
                }
                if (sample > largestDimension) return null
            }
            return QualityPageGeometry(sourceWidth, sourceHeight, renderedWidth, renderedHeight)
        }

        private fun matchesSample(source: Int, rendered: Int, sample: Long): Boolean {
            val lower = (source / sample).coerceAtLeast(1L)
            val upper = (source + sample - 1) / sample
            return rendered.toLong() in lower..upper
        }
    }
}
