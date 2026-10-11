/*
 * Copyright 2024 Abdallah Mehiz
 * https://github.com/abdallahmehiz/mpvKt
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.tachiyomi.ui.player.session

import android.content.Context
import android.os.Build
import android.os.Environment
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.Surface
import android.view.SurfaceView
import eu.kanade.tachiyomi.network.NetworkPreferences
import eu.kanade.tachiyomi.ui.player.Anime4KTelemetry
import eu.kanade.tachiyomi.ui.player.Debanding
import eu.kanade.tachiyomi.ui.player.Decoder
import eu.kanade.tachiyomi.ui.player.PlayerActivity
import eu.kanade.tachiyomi.ui.player.VideoFilters
import eu.kanade.tachiyomi.ui.player.controls.components.panels.toColorHexString
import eu.kanade.tachiyomi.ui.player.settings.AdvancedPlayerPreferences
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.DecoderPreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.player.settings.SubtitlePreferences
import `is`.xyz.mpv.KeyMapping
import `is`.xyz.mpv.MPVLib
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import logcat.LogPriority
import logcat.logcat
import uy.kohesive.injekt.injectLazy
import kotlin.reflect.KProperty

/** Native lifetime belongs to the playback service, independently of its current surface. */
class MpvPlaybackEngine(
    private val context: Context,
    onSurfaceFailure: (Exception) -> Unit,
) {
    private val mutableSurfaceReady = kotlinx.coroutines.flow.MutableStateFlow(false)
    internal val surfaceReady = mutableSurfaceReady

    @Volatile private var initialized = false
    var width: Int = 0
        private set
    var height: Int = 0
        private set
    private var voInUse = "gpu"
    internal var requiresCpuVideoFrames = false
        private set

    @Volatile var isExiting = true
        internal set

    private val retained: RetainedVideoSurface? = if (Build.VERSION.SDK_INT >= 29) {
        SessionVideoSurface(
            PlaybackSurfaceQueue(
                dispatcher = Dispatchers.IO,
                ready = mutableSurfaceReady,
                attach = ::connectOutput,
                resize = ::sizeOutput,
                detach = {
                    // Stop the file before dropping the final video output. Switching to
                    // vo=null with a paused file can start a fresh MediaCodec without a window.
                    try {
                        MPVLib.command(arrayOf("stop"))
                    } finally {
                        disconnectOutput()
                    }
                },
                failure = onSurfaceFailure,
            ),
            onSurfaceFailure,
        )
    } else {
        null
    }

    private fun connectOutput(surface: Surface) {
        MPVLib.attachSurface(surface)
        try {
            MPVLib.setOptionString("force-window", "yes")
            MPVLib.setPropertyString("vo", voInUse)
        } catch (failure: Exception) {
            // attachSurface has already created a JNI global reference.
            MPVLib.detachSurface()
            throw failure
        }
    }

    private fun disconnectOutput() {
        try {
            MPVLib.setOptionString("force-window", "no")
            MPVLib.setPropertyString("vo", "null")
        } finally {
            MPVLib.detachSurface()
        }
    }

    private fun sizeOutput(width: Int, height: Int) {
        MPVLib.setPropertyString("android-surface-size", "${width}x$height")
    }

    // Before Android 10 only a borrowed Surface is available. It must be detached
    // synchronously before SurfaceHolder.Callback.surfaceDestroyed can return.
    private val surfaces = PlaybackSurfaceLease<SurfaceView>(
        attach = { view ->
            if (retained != null) {
                retained.attach(view)
            } else {
                connectOutput(view.holder.surface)
            }
        },
        detach = {
            if (retained != null) {
                retained.detach()
            } else {
                mutableSurfaceReady.value = false
                disconnectOutput()
            }
        },
        resize = { width, height ->
            this.width = width
            this.height = height
            if (retained != null) {
                retained.resize(width, height)
            } else {
                sizeOutput(width, height)
                mutableSurfaceReady.value = true
            }
        },
    )

    internal fun activateSurface(token: Any) = surfaces.activate(token)
    internal fun deactivateSurface(token: Any) = surfaces.deactivate(token)
    internal fun offerSurface(token: Any, view: SurfaceView, width: Int, height: Int) {
        if (view.holder.surface.isValid && width > 0 && height > 0) surfaces.offer(token, view, width, height)
    }
    internal fun removeSurface(token: Any) = surfaces.removed(token)

    internal fun captureSurface(token: Any, view: SurfaceView): Surface? {
        if (!surfaces.owns(token) || !mutableSurfaceReady.value || isExiting) return null
        return (if (retained != null) retained.surface else view.holder.surface)?.takeIf { it.isValid }
    }

    internal fun closeSurfaces() = surfaces.close()

    suspend fun initialize(configDir: String, cacheDir: String, logLvl: String) {
        check(!initialized)
        MPVLib.create(context, logLvl)
        initialized = true
        isExiting = false
        try {
            MPVLib.setOptionString("config", "yes")
            MPVLib.setOptionString("config-dir", configDir)
            for (option in arrayOf("gpu-shader-cache-dir", "icc-cache-dir")) {
                MPVLib.setOptionString(option, cacheDir)
            }
            initOptions()
            MPVLib.init()
            postInitOptions()
            MPVLib.setOptionString("force-window", "no")
            MPVLib.setOptionString("idle", "yes")
            observeProperties()
            surfaces.initialized()
        } catch (error: Throwable) {
            destroy()
            throw error
        }
    }

    internal fun restoreProperties() {
        if (initialized && !isExiting) observeProperties()
    }

    suspend fun destroy() {
        if (!initialized) return
        isExiting = true
        closeSurfaces()
        initialized = false
        withContext(NonCancellable + Dispatchers.IO) {
            try {
                retained?.disconnect()
            } finally {
                try {
                    MPVLib.destroy()
                } finally {
                    retained?.release()
                }
            }
        }
    }

    private val playerPreferences: PlayerPreferences by injectLazy()
    private val decoderPreferences: DecoderPreferences by injectLazy()
    private val subtitlePreferences: SubtitlePreferences by injectLazy()
    private val audioPreferences: AudioPreferences by injectLazy()
    private val advancedPreferences: AdvancedPlayerPreferences by injectLazy()
    private val networkPreferences: NetworkPreferences by injectLazy()

    private fun getPropertyInt(property: String): Int? {
        return if (!initialized || isExiting) null else MPVLib.getPropertyInt(property) as Int?
    }

    private fun getPropertyBoolean(property: String): Boolean? {
        return if (!initialized || isExiting) null else MPVLib.getPropertyBoolean(property) as Boolean?
    }

    private fun getPropertyString(property: String): String? {
        return if (!initialized || isExiting) null else MPVLib.getPropertyString(property) as String?
    }

    val duration: Int?
        get() = getPropertyInt("duration")

    var timePos: Int?
        get() = getPropertyInt("time-pos")
        set(position) {
            if (initialized && !isExiting && position != null) MPVLib.setPropertyInt("time-pos", position)
        }

    var paused: Boolean?
        get() = getPropertyBoolean("pause")
        set(paused) {
            if (initialized && !isExiting && paused != null) {
                if (it.lorelore.nyanime.attention.core.AttentionControl.isActive) {
                    it.lorelore.nyanime.attention.core.AttentionControl.playbackCommand(
                        "native",
                        paused,
                        getPropertyBoolean("pause") != paused,
                    )
                }
                MPVLib.setPropertyBoolean("pause", paused)
            }
        }

    val hwdecActive: String
        get() = getPropertyString("hwdec-current") ?: "no"

    inner class TrackDelegate(private val name: String) {
        operator fun getValue(thisRef: Any?, property: KProperty<*>): Int {
            val v = getPropertyString(name)
            // we can get null here for "no" or other invalid value
            return v?.toIntOrNull() ?: -1
        }
        operator fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) {
            if (!initialized || isExiting) return
            if (value == -1) {
                MPVLib.setPropertyString(name, "no")
            } else {
                MPVLib.setPropertyInt(name, value)
            }
        }
    }

    var sid: Int by TrackDelegate("sid")
    var secondarySid: Int by TrackDelegate("secondary-sid")
    var aid: Int by TrackDelegate("aid")

    internal fun updateDecoder(decoder: Decoder) {
        MPVLib.setPropertyString("hwdec", decoder.withVideoFilters(requiresCpuVideoFrames).value)
    }

    private fun initOptions() {
        voInUse = if (decoderPreferences.gpuNext().get()) "gpu-next" else "gpu"
        MPVLib.setOptionString("vo", voInUse)
        // The host applies fit/crop/stretch via its transform. Never reconfigure
        // the decoder as a side effect of resuming, rotating or entering PiP.
        MPVLib.setOptionString("panscan", "0")
        MPVLib.setOptionString("video-aspect-override", "-1")
        MPVLib.setPropertyBoolean("pause", true)
        MPVLib.setOptionString("profile", "fast")
        val filter = decoderPreferences.cpuVideoFilter()
        requiresCpuVideoFrames = filter != null
        val decoder = if (decoderPreferences.tryHWDecoding().get()) Decoder.Auto else Decoder.SW
        MPVLib.setOptionString("hwdec", decoder.withVideoFilters(requiresCpuVideoFrames).value)
        filter?.let { MPVLib.setOptionString("vf", it) }
        if (decoderPreferences.videoDebanding().get() == Debanding.GPU) {
            MPVLib.setOptionString("deband", "yes")
        }
        MPVLib.setOptionString("msg-level", "all=" + if (networkPreferences.verboseLogging().get()) "v" else "warn")

        MPVLib.setPropertyBoolean("keep-open", true)
        MPVLib.setPropertyBoolean("input-default-bindings", true)

        MPVLib.setOptionString("ytdl", "no")
        MPVLib.setOptionString("tls-verify", "yes")
        MPVLib.setOptionString("tls-ca-file", "${context.filesDir.path}/${PlayerActivity.MPV_DIR}/cacert.pem")

        // Retry failed TCP/TLS connections as well as interrupted transfers.
        MPVLib.setOptionString("stream-lavf-o", "reconnect=1,reconnect_on_network_error=1,reconnect_delay_max=7")
        // FFmpeg otherwise skips an HLS segment after its first failed open.
        MPVLib.setOptionString("demuxer-lavf-o", "seg_max_retry=2")

        // Limit demuxer cache since the defaults are too high for mobile devices
        val cacheMegs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) 64 else 32
        MPVLib.setOptionString("demuxer-max-bytes", "${cacheMegs * 1024 * 1024}")
        MPVLib.setOptionString("demuxer-max-back-bytes", "${cacheMegs * 1024 * 1024}")
        //
        val screenshotDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        screenshotDir.mkdirs()
        MPVLib.setOptionString("screenshot-directory", screenshotDir.path)

        VideoFilters.entries.forEach {
            MPVLib.setOptionString(it.mpvProperty, it.preference(decoderPreferences).get().toString())
        }

        MPVLib.setOptionString("speed", playerPreferences.playerSpeed().get().toString())
        // workaround for <https://github.com/mpv-player/mpv/issues/14651>
        MPVLib.setOptionString("vd-lavc-film-grain", "cpu")

        setupSubtitlesOptions()
        setupAudioOptions()
    }

    private fun observeProperties() {
        for ((name, format) in observedProps) MPVLib.observeProperty(name, format)
    }

    private fun postInitOptions() {
        advancedPreferences.playerStatisticsPage().get().let {
            if (it != 0) {
                MPVLib.command(arrayOf("script-binding", "stats/display-stats-toggle"))
                MPVLib.command(arrayOf("script-binding", "stats/display-page-$it"))
            }
        }
    }

    fun onKey(event: KeyEvent): Boolean {
        if (!initialized || isExiting) return false
        if (event.action == KeyEvent.ACTION_MULTIPLE || KeyEvent.isModifierKey(event.keyCode)) {
            return false
        }

        var mapped = KeyMapping.map.get(event.keyCode)
        if (mapped == null) {
            // Fallback to produced glyph
            if (!event.isPrintingKey) {
                if (event.repeatCount == 0) {
                    logcat(LogPriority.DEBUG) { "Unmapped non-printable key ${event.keyCode}" }
                }
                return false
            }

            val ch = event.unicodeChar
            if (ch.and(KeyCharacterMap.COMBINING_ACCENT) != 0) {
                return false // dead key
            }
            mapped = ch.toChar().toString()
        }

        if (event.repeatCount > 0) {
            return true // eat event but ignore it, mpv has its own key repeat
        }

        val mod: MutableList<String> = mutableListOf()
        event.isShiftPressed && mod.add("shift")
        event.isCtrlPressed && mod.add("ctrl")
        event.isAltPressed && mod.add("alt")
        event.isMetaPressed && mod.add("meta")

        val action = if (event.action == KeyEvent.ACTION_DOWN) "keydown" else "keyup"
        mod.add(mapped)
        MPVLib.command(arrayOf(action, mod.joinToString("+")))

        return true
    }

    private val observedProps = mapOf(
        "chapter" to MPVLib.mpvFormat.MPV_FORMAT_INT64,
        "chapter-list" to MPVLib.mpvFormat.MPV_FORMAT_NONE,
        "track-list" to MPVLib.mpvFormat.MPV_FORMAT_NONE,

        "time-pos" to MPVLib.mpvFormat.MPV_FORMAT_INT64,
        "demuxer-cache-time" to MPVLib.mpvFormat.MPV_FORMAT_INT64,
        "duration" to MPVLib.mpvFormat.MPV_FORMAT_INT64,
        "volume" to MPVLib.mpvFormat.MPV_FORMAT_DOUBLE,
        "volume-max" to MPVLib.mpvFormat.MPV_FORMAT_INT64,
        "osd-dimensions" to MPVLib.mpvFormat.MPV_FORMAT_NONE,
        Anime4KTelemetry.PROPERTY to MPVLib.mpvFormat.MPV_FORMAT_STRING,

        "sid" to MPVLib.mpvFormat.MPV_FORMAT_STRING,
        "secondary-sid" to MPVLib.mpvFormat.MPV_FORMAT_STRING,
        "aid" to MPVLib.mpvFormat.MPV_FORMAT_STRING,

        "speed" to MPVLib.mpvFormat.MPV_FORMAT_DOUBLE,
        "container-fps" to MPVLib.mpvFormat.MPV_FORMAT_DOUBLE,
        "display-fps" to MPVLib.mpvFormat.MPV_FORMAT_DOUBLE,
        "estimated-display-fps" to MPVLib.mpvFormat.MPV_FORMAT_DOUBLE,
        "video-params/aspect" to MPVLib.mpvFormat.MPV_FORMAT_DOUBLE,
        "video-params/rotate" to MPVLib.mpvFormat.MPV_FORMAT_INT64,
        "video-params/h" to MPVLib.mpvFormat.MPV_FORMAT_INT64,

        "hwdec-current" to MPVLib.mpvFormat.MPV_FORMAT_STRING,
        "hwdec" to MPVLib.mpvFormat.MPV_FORMAT_STRING,

        "pause" to MPVLib.mpvFormat.MPV_FORMAT_FLAG,
        "paused-for-cache" to MPVLib.mpvFormat.MPV_FORMAT_FLAG,
        "seeking" to MPVLib.mpvFormat.MPV_FORMAT_FLAG,
        "eof-reached" to MPVLib.mpvFormat.MPV_FORMAT_FLAG,

        "user-data/aniyomi/show_text" to MPVLib.mpvFormat.MPV_FORMAT_STRING,
        "user-data/aniyomi/toggle_ui" to MPVLib.mpvFormat.MPV_FORMAT_STRING,
        "user-data/aniyomi/show_panel" to MPVLib.mpvFormat.MPV_FORMAT_STRING,
        "user-data/aniyomi/software_keyboard" to MPVLib.mpvFormat.MPV_FORMAT_STRING,
        "user-data/aniyomi/set_button_title" to MPVLib.mpvFormat.MPV_FORMAT_STRING,
        "user-data/aniyomi/reset_button_title" to MPVLib.mpvFormat.MPV_FORMAT_STRING,
        "user-data/aniyomi/toggle_button" to MPVLib.mpvFormat.MPV_FORMAT_STRING,
        "user-data/aniyomi/switch_episode" to MPVLib.mpvFormat.MPV_FORMAT_STRING,
        "user-data/aniyomi/pause" to MPVLib.mpvFormat.MPV_FORMAT_STRING,
        "user-data/aniyomi/seek_by" to MPVLib.mpvFormat.MPV_FORMAT_STRING,
        "user-data/aniyomi/seek_to" to MPVLib.mpvFormat.MPV_FORMAT_STRING,
        "user-data/aniyomi/seek_by_with_text" to MPVLib.mpvFormat.MPV_FORMAT_STRING,
        "user-data/aniyomi/seek_to_with_text" to MPVLib.mpvFormat.MPV_FORMAT_STRING,
        "user-data/aniyomi/launch_int_picker" to MPVLib.mpvFormat.MPV_FORMAT_STRING,

        "user-data/current-anime/intro-length" to MPVLib.mpvFormat.MPV_FORMAT_INT64,
    )

    private fun setupAudioOptions() {
        MPVLib.setOptionString("alang", audioPreferences.preferredAudioLanguages().get())
        MPVLib.setOptionString("audio-delay", (audioPreferences.audioDelay().get() / 1000.0).toString())
        MPVLib.setOptionString("audio-pitch-correction", audioPreferences.enablePitchCorrection().get().toString())
        MPVLib.setOptionString("volume-max", (audioPreferences.volumeBoostCap().get() + 100).toString())
    }

    private fun setupSubtitlesOptions() {
        MPVLib.setOptionString("sub-delay", (subtitlePreferences.subtitlesDelay().get() / 1000.0).toString())
        MPVLib.setOptionString("sub-speed", subtitlePreferences.subtitlesSpeed().get().toString())
        MPVLib.setOptionString(
            "secondary-sub-delay",
            (subtitlePreferences.subtitlesSecondaryDelay().get() / 1000.0).toString(),
        )

        MPVLib.setOptionString("sub-font", subtitlePreferences.subtitleFont().get())
        if (subtitlePreferences.overrideSubsASS().get()) {
            MPVLib.setOptionString("sub-ass-override", "force")
            MPVLib.setOptionString("sub-ass-justify", "yes")
        }
        MPVLib.setOptionString("sub-font-size", subtitlePreferences.subtitleFontSize().get().toString())
        MPVLib.setOptionString("sub-bold", if (subtitlePreferences.boldSubtitles().get()) "yes" else "no")
        MPVLib.setOptionString("sub-italic", if (subtitlePreferences.italicSubtitles().get()) "yes" else "no")
        MPVLib.setOptionString("sub-justify", subtitlePreferences.subtitleJustification().get().value)
        MPVLib.setOptionString("sub-color", subtitlePreferences.textColorSubtitles().get().toColorHexString())
        MPVLib.setOptionString(
            "sub-back-color",
            subtitlePreferences.backgroundColorSubtitles().get().toColorHexString(),
        )
        MPVLib.setOptionString("sub-border-color", subtitlePreferences.borderColorSubtitles().get().toColorHexString())
        MPVLib.setOptionString("sub-border-size", subtitlePreferences.subtitleBorderSize().get().toString())
        MPVLib.setOptionString("sub-border-style", subtitlePreferences.borderStyleSubtitles().get().value)
        MPVLib.setOptionString("sub-shadow-offset", subtitlePreferences.shadowOffsetSubtitles().get().toString())
        MPVLib.setOptionString("sub-pos", subtitlePreferences.subtitlePos().get().toString())
        MPVLib.setOptionString("sub-scale", subtitlePreferences.subtitleFontScale().get().toString())
    }
}
