package eu.kanade.tachiyomi.ui.player.session

/** Last geometry published by MPV, consumed on the UI dispatcher without synchronous JNI reads. */
internal class PlaybackVideoGeometry {
    private var ratio: Double? = null
    private var rotation = 0L
    var hasVideo = false
        private set

    val aspect: Double?
        get() = ratio?.let { if (rotation % 180L != 0L) 1.0 / it else it }

    fun aspect(value: Double) {
        ratio = value.takeIf { it.isFinite() && it in 0.1..10.0 }
    }

    fun rotation(value: Long) {
        rotation = value.takeIf { it % 90L == 0L } ?: 0L
    }

    fun height(value: Long) {
        hasVideo = value > 0
    }

    fun reset() {
        ratio = null
        rotation = 0L
        hasVideo = false
    }
}
