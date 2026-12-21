package eu.kanade.tachiyomi.ui.player.session

import android.view.Surface
import android.view.SurfaceControl
import android.view.SurfaceView
import androidx.annotation.RequiresApi

internal interface RetainedVideoSurface {
    val surface: Surface?
    fun attach(view: SurfaceView)
    fun resize(width: Int, height: Int)
    fun detach()
    suspend fun disconnect()
    fun release()
}

/**
 * The SurfaceView is only a parent for a session-owned compositor layer. Its holder is
 * never submitted to MPV. On surfaceDestroyed the parent is unlinked synchronously,
 * even when a decoder call is still using the independent producer surface.
 */
@RequiresApi(29)
internal class SessionVideoSurface(
    private val output: PlaybackSurfaceQueue<Surface>,
    private val failure: (Exception) -> Unit,
) : RetainedVideoSurface {
    private var parent: SurfaceControl? = null
    private var layer: SurfaceControl? = null
    override var surface: Surface? = null
        private set

    override fun attach(view: SurfaceView) {
        parent = view.surfaceControl
    }

    /** Called with a valid size immediately after attach and on subsequent layout changes. */
    override fun resize(width: Int, height: Int) {
        try {
            val window = checkNotNull(parent?.takeIf { it.isValid }) { "No valid playback window" }
            val child = layer ?: SurfaceControl.Builder()
                .setName("Playback")
                .setParent(window)
                .setBufferSize(width, height)
                .build()
                .also { layer = it }
            val producer = surface ?: Surface(child).also { surface = it }
            SurfaceControl.Transaction().use { transaction ->
                transaction.reparent(child, window)
                    .setLayer(child, 1)
                    .setBufferSize(child, width, height)
                    .setVisibility(child, true)
                    .apply()
            }
            output.show(producer, width, height)
        } catch (error: Exception) {
            output.hide()
            failure(error)
        }
    }

    override fun detach() {
        parent = null
        output.hide()
        val child = layer?.takeIf { it.isValid } ?: return
        try {
            SurfaceControl.Transaction().use { transaction ->
                transaction.setVisibility(child, false).reparent(child, null).apply()
            }
        } catch (error: Exception) {
            failure(error)
        }
    }

    override suspend fun disconnect() = output.close()

    /** Called after MPV has exited and its JNI global reference has been cleared. */
    override fun release() {
        surface?.release()
        surface = null
        layer?.release()
        layer = null
    }
}
