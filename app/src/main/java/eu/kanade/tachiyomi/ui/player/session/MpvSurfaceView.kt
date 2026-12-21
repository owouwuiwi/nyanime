package eu.kanade.tachiyomi.ui.player.session

import android.content.Context
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import eu.kanade.tachiyomi.ui.base.activity.BaseActivity
import eu.kanade.tachiyomi.ui.player.Anime4KContentAnalysis
import eu.kanade.tachiyomi.ui.player.Anime4KImageSample
import eu.kanade.tachiyomi.ui.player.PlayerSession
import eu.kanade.tachiyomi.ui.privacy.PrivacyArea
import eu.kanade.tachiyomi.ui.privacy.PrivacyMedia
import eu.kanade.tachiyomi.ui.privacy.observeContentIncognito
import eu.kanade.tachiyomi.ui.privacy.registerNsfwView
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlin.coroutines.resume

/** A disposable rendering host. Creating or releasing it never loads a file or destroys MPV. */
internal class MpvSurfaceView(
    context: Context,
    private val session: PlayerSession,
    private val activity: BaseActivity,
) : SurfaceView(context), SurfaceHolder.Callback, DefaultLifecycleObserver {
    private val token = Any()
    private var released = false
    private var active = false
    private var surfaceGeneration = 0L
    private val engine get() = session.player

    init {
        if (android.os.Build.VERSION.SDK_INT >= 34) setSurfaceLifecycle(SURFACE_LIFECYCLE_FOLLOWS_ATTACHMENT)
        holder.addCallback(this)
        // addObserver synchronously delivers onResume for an already resumed host.
        activity.lifecycle.addObserver(this)
        activity.privacyDisplayController?.registerView(this, PrivacyArea.VIDEO)
        activity.privacyDisplayController?.registerNsfwView(this, PrivacyArea.VIDEO) {
            session.live.value?.session?.state?.value?.media?.channel ?: session.viewModel.currentAnime.value
        }
        activity.privacyDisplayController?.observeContentIncognito(
            PrivacyArea.VIDEO,
            PrivacyMedia.VIDEO,
            combine(session.viewModel.currentAnime, session.live) {
                    anime,
                    live,
                ->
                if (live ==
                    null
                ) {
                    anime?.source
                } else {
                    null
                }
            },
            owner = this,
        )
    }

    private fun activate() {
        if (released || !session.available) return
        active = true
        session.attachHost(activity)
        session.renderHost(this)
        engine.activateSurface(token)
        offer()
    }

    private fun offer() {
        if (released || !active || !session.available) return
        if (holder.surface.isValid) {
            val frame = holder.surfaceFrame
            engine.offerSurface(token, this, frame.width(), frame.height())
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) = offer()
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = offer()
    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceGeneration++
        if (session.isRenderHost(this)) session.finishAnime4KReveal()
        engine.removeSurface(token)
    }
    override fun onResume(owner: LifecycleOwner) = activate()
    override fun onStop(owner: LifecycleOwner) {
        if (!activity.isInPictureInPictureMode) deactivate()
    }

    private fun deactivate() {
        active = false
        surfaceGeneration++
        engine.deactivateSurface(token)
        engine.removeSurface(token)
        // A previous AndroidView can be disposed after its replacement in the same Activity.
        if (session.isRenderHost(this)) {
            session.releaseRenderHost(this)
            session.detachHost(activity)
        }
    }

    private fun captureAllowed(): Boolean =
        !released &&
            active &&
            session.available &&
            session.isRenderHost(this) &&
            holder.surface.isValid &&
            width > 0 &&
            height > 0 &&
            activity.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_SECURE == 0

    /** PixelCopy scales to a bounded temporary preview; original video rendering stays untouched. */
    internal suspend fun captureAnalysisFrame(): Anime4KImageSample? {
        if (!captureAllowed()) return null
        val scale = minOf(1f, Anime4KContentAnalysis.MAX_DIMENSION.toFloat() / maxOf(width, height))
        val copied = copyFrame(scale, analysis = true) ?: return null
        return try {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                val pixels = IntArray(copied.width * copied.height)
                copied.getPixels(pixels, 0, copied.width, 0, 0, copied.width, copied.height)
                Anime4KImageSample(copied.width, copied.height, pixels)
            }
        } finally {
            copied.recycle()
        }
    }

    internal suspend fun captureFrame(): android.graphics.Bitmap? {
        if (!captureAllowed()) return null
        return copyFrame(minOf(1f, 720f / width, 480f / height), analysis = false)
    }

    private suspend fun copyFrame(scale: Float, analysis: Boolean): android.graphics.Bitmap? {
        val surface = engine.captureSurface(token, this) ?: return null
        val generation = surfaceGeneration
        // Cancelling the coroutine cannot stop PixelCopy. Keep the permit until its callback.
        if (analysis && !session.anime4kCaptureInFlight.compareAndSet(false, true)) return null
        val bitmap = try {
            android.graphics.Bitmap.createBitmap(
                (width * scale).toInt().coerceAtLeast(1),
                (height * scale).toInt().coerceAtLeast(1),
                android.graphics.Bitmap.Config.ARGB_8888,
            )
        } catch (failure: Throwable) {
            if (analysis) session.anime4kCaptureInFlight.set(false)
            throw failure
        }
        return kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
            try {
                android.view.PixelCopy.request(surface, bitmap, { result ->
                    try {
                        if (result == android.view.PixelCopy.SUCCESS &&
                            continuation.isActive &&
                            generation == surfaceGeneration &&
                            captureAllowed() &&
                            engine.captureSurface(token, this) === surface
                        ) {
                            continuation.resume(bitmap) { _, value, _ -> value.recycle() }
                        } else {
                            bitmap.recycle()
                            if (continuation.isActive) continuation.resume(null)
                        }
                    } finally {
                        if (analysis) session.anime4kCaptureInFlight.set(false)
                    }
                }, android.os.Handler(android.os.Looper.getMainLooper()))
            } catch (failure: Throwable) {
                bitmap.recycle()
                if (analysis) session.anime4kCaptureInFlight.set(false)
                if (continuation.isActive) continuation.resumeWith(Result.failure(failure))
            }
        }
    }

    fun release() {
        if (released) return
        released = true
        activity.privacyDisplayController?.run {
            unregister(this@MpvSurfaceView to PrivacyArea.VIDEO)
            unregister(this@MpvSurfaceView to PrivacyArea.NSFW)
            stopObservingIncognito(PrivacyArea.VIDEO, this@MpvSurfaceView)
        }
        holder.removeCallback(this)
        activity.lifecycle.removeObserver(this)
        deactivate()
    }
}
