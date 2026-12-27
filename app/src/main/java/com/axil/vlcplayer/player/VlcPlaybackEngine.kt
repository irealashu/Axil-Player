package com.axil.vlcplayer.player

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.axil.vlcplayer.model.AspectRatioMode
import com.axil.vlcplayer.model.DecoderPreference
import com.axil.vlcplayer.model.PlayerTelemetry
import com.axil.vlcplayer.model.PlayerUiState
import com.axil.vlcplayer.model.TrackOption
import com.axil.vlcplayer.nativebridge.AxilVideoEngine
import com.axil.vlcplayer.nativebridge.ContainerFormat
import com.axil.vlcplayer.nativebridge.EqPreset
import com.axil.vlcplayer.nativebridge.HdrMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout

class VlcPlaybackEngine(private val context: Context) {

    private val prefs = context.getSharedPreferences("axil_vlc_resume", Context.MODE_PRIVATE)

    private var libVlc: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private var attachedLayout: VLCVideoLayout? = null
    private var openFd: ParcelFileDescriptor? = null
    private var currentMediaKeyHash: Long = 0L
    private var totalFrameSamples: Long = 0L
    private var droppedFrameSamples: Long = 0L
    private var equalizer: MediaPlayer.Equalizer? = null

    private data class PendingMedia(
        val uri: Uri,
        val title: String,
        val container: ContainerFormat,
        val seekMs: Long = 0L
    )
    private var pendingMedia: PendingMedia? = null

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    init {
        initLibVlc(_uiState.value.decoderPreference)
    }

    private fun buildVlcOptions(pref: DecoderPreference): ArrayList<String> {
        val opts = arrayListOf(
            "--file-caching=600",
            "--network-caching=1500",
            "--live-caching=800",
            "--clock-jitter=0",
            "--audio-time-stretch",
            "--avcodec-threads=0",
            "--http-user-agent=Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36",
            "--http-reconnect"
        )
        when (pref) {
            DecoderPreference.AUTO_8K_HDR -> {
                opts.add("--avcodec-hw=any")
                opts.add("--mediacodec-dr")
            }
            DecoderPreference.HARDWARE_ONLY -> {
                opts.add("--avcodec-hw=any")
                opts.add("--mediacodec-dr")
            }
            DecoderPreference.SOFTWARE_ALL_CODEC -> {
                opts.add("--avcodec-hw=none")
                opts.add("--avcodec-fast")
            }
        }
        return opts
    }

    private fun initLibVlc(pref: DecoderPreference) {
        releasePlayerOnly()
        val vlc = LibVLC(context, buildVlcOptions(pref))
        val mp = MediaPlayer(vlc)
        mp.setEventListener { event -> handleVlcEvent(event) }
        libVlc = vlc
        mediaPlayer = mp
        attachedLayout?.let { layout ->
            mp.attachViews(layout, null, true, false)
        }
        if (_uiState.value.eqEnabled) {
            applyEqualizerBands(_uiState.value.eqBandsDb, _uiState.value.eqPreampDb)
        }
    }

    fun attachVideoLayout(layout: VLCVideoLayout) {
        if (attachedLayout === layout) return
        attachedLayout = layout
        mediaPlayer?.let { mp ->
            if (mp.vlcVout.areViewsAttached()) {
                mp.detachViews()
            }
            mp.attachViews(layout, null, true, false)
            applyAspectRatio(_uiState.value.aspectRatioMode)
        }
        pendingMedia?.let { pending ->
            pendingMedia = null
            startMediaInternal(pending.uri, pending.title, pending.container, pending.seekMs)
        }
    }

    fun detachVideoLayout() {
        mediaPlayer?.let { mp ->
            if (mp.vlcVout.areViewsAttached()) {
                mp.detachViews()
            }
        }
        attachedLayout = null
    }

    fun openMedia(uri: Uri, title: String, sniffedContainer: ContainerFormat = ContainerFormat.UNKNOWN, seekMs: Long = 0L) {
        _uiState.update {
            it.copy(
                currentTitle = title,
                currentUri = uri,
                isPlaying = false,
                isBuffering = true,
                positionMs = 0L,
                durationMs = 0L,
                loopAMs = null,
                loopBMs = null,
                errorMessage = null,
                telemetry = it.telemetry.copy(containerFormat = sniffedContainer)
            )
        }
        if (attachedLayout == null) {
            pendingMedia = PendingMedia(uri, title, sniffedContainer, seekMs)
            return
        }
        startMediaInternal(uri, title, sniffedContainer, seekMs)
    }

    private fun startMediaInternal(uri: Uri, title: String, sniffedContainer: ContainerFormat, explicitSeekMs: Long) {
        val vlc = libVlc ?: return
        val mp = mediaPlayer ?: return
        saveCurrentResumePosition()
        closeOpenFd()

        totalFrameSamples = 0L
        droppedFrameSamples = 0L
        currentMediaKeyHash = AxilVideoEngine.mediaKeyHash(uri.toString())

        val media: Media = try {
            if (uri.scheme == "content") {
                val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                if (pfd != null) {
                    openFd = pfd
                    Media(vlc, pfd.fileDescriptor)
                } else {
                    Media(vlc, uri)
                }
            } else {
                Media(vlc, uri)
            }
        } catch (e: Exception) {
            _uiState.update { it.copy(isBuffering = false, errorMessage = "Unable to open this video.") }
            return
        }

        val pref = _uiState.value.decoderPreference
        val useHw = pref != DecoderPreference.SOFTWARE_ALL_CODEC
        val isNet = uri.scheme != "content" && uri.scheme != "file"
        val cacheMs = AxilVideoEngine.cacheWindowMs(_uiState.value.telemetry.resolutionTier, isNet, 0L)
        media.setHWDecoderEnabled(useHw, pref == DecoderPreference.HARDWARE_ONLY)
        if (isNet) {
            media.addOption(":network-caching=$cacheMs")
        } else {
            media.addOption(":file-caching=$cacheMs")
        }

        mp.media = media
        media.release()

        mp.play()
        mp.rate = _uiState.value.playbackSpeed

        val targetPos = if (explicitSeekMs > 0L) explicitSeekMs else prefs.getLong("pos_$currentMediaKeyHash", 0L)
        if (targetPos > 3000L) {
            mp.time = targetPos
        }
    }

    fun retryCurrent() {
        val uri = _uiState.value.currentUri ?: return
        openMedia(uri, _uiState.value.currentTitle, _uiState.value.telemetry.containerFormat)
    }

    fun togglePlayPause() {
        val mp = mediaPlayer ?: return
        if (mp.isPlaying) {
            mp.pause()
            _uiState.update { it.copy(isPlaying = false) }
        } else {
            mp.play()
            _uiState.update { it.copy(isPlaying = true) }
        }
    }

    fun pause() {
        mediaPlayer?.let {
            if (it.isPlaying) it.pause()
        }
        _uiState.update { it.copy(isPlaying = false) }
        saveCurrentResumePosition()
    }

    fun seekTo(targetMs: Long) {
        val mp = mediaPlayer ?: return
        val dur = mp.length.coerceAtLeast(_uiState.value.durationMs)
        val clamped = AxilVideoEngine.seekTargetMs(targetMs, dur, 0L)
        mp.time = clamped
        _uiState.update { it.copy(positionMs = clamped) }
    }

    fun seekByDelta(deltaMs: Long) {
        val mp = mediaPlayer ?: return
        val cur = mp.time.coerceAtLeast(0L)
        val dur = mp.length.coerceAtLeast(_uiState.value.durationMs)
        val target = AxilVideoEngine.seekTargetMs(cur, dur, deltaMs)
        mp.time = target
        _uiState.update { it.copy(positionMs = target) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 4.0f)
        mediaPlayer?.rate = clamped
        _uiState.update { it.copy(playbackSpeed = clamped) }
    }

    fun setAspectRatio(mode: AspectRatioMode) {
        applyAspectRatio(mode)
        _uiState.update { it.copy(aspectRatioMode = mode) }
    }

    private fun applyAspectRatio(mode: AspectRatioMode) {
        val mp = mediaPlayer ?: return
        when (mode) {
            AspectRatioMode.BEST_FIT -> {
                mp.aspectRatio = null
                mp.videoScale = MediaPlayer.ScaleType.SURFACE_BEST_FIT
            }
            AspectRatioMode.FILL -> {
                mp.aspectRatio = null
                mp.videoScale = MediaPlayer.ScaleType.SURFACE_FILL
            }
            AspectRatioMode.ORIGINAL -> {
                mp.aspectRatio = null
                mp.videoScale = MediaPlayer.ScaleType.SURFACE_ORIGINAL
            }
            else -> {
                mp.videoScale = MediaPlayer.ScaleType.SURFACE_BEST_FIT
                mp.aspectRatio = mode.vlcRatio
            }
        }
    }

    fun setDecoderPreference(pref: DecoderPreference) {
        val curUri = _uiState.value.currentUri
        val curTitle = _uiState.value.currentTitle
        val curPos = mediaPlayer?.time ?: _uiState.value.positionMs
        val curContainer = _uiState.value.telemetry.containerFormat
        _uiState.update { it.copy(decoderPreference = pref) }
        initLibVlc(pref)
        if (curUri != null) {
            openMedia(curUri, curTitle, curContainer, seekMs = curPos)
        }
    }

    fun selectAudioTrack(trackId: Int) {
        mediaPlayer?.audioTrack = trackId
        refreshTracks()
    }

    fun selectSubtitleTrack(trackId: Int) {
        mediaPlayer?.spuTrack = trackId
        refreshTracks()
    }

    fun addExternalSubtitle(uri: Uri) {
        mediaPlayer?.addSlave(IMedia.Slave.Type.Subtitle, uri, true)
        refreshTracks()
    }

    fun setSubtitleDelayMs(delayMs: Long) {
        val clamped = delayMs.coerceIn(-10_000L, 10_000L)
        mediaPlayer?.spuDelay = clamped * 1000L
        _uiState.update { it.copy(subtitleDelayMs = clamped) }
    }

    fun setAudioDelayMs(delayMs: Long) {
        val clamped = delayMs.coerceIn(-5_000L, 5_000L)
        mediaPlayer?.audioDelay = clamped * 1000L
        _uiState.update { it.copy(audioDelayMs = clamped) }
    }

    fun setEqEnabled(enabled: Boolean) {
        _uiState.update { it.copy(eqEnabled = enabled) }
        if (enabled) {
            applyEqualizerBands(_uiState.value.eqBandsDb, _uiState.value.eqPreampDb)
        } else {
            mediaPlayer?.setEqualizer(null)
        }
    }

    fun applyEqPreset(preset: EqPreset) {
        val preamp = _uiState.value.eqPreampDb
        val bands = (0 until 10).map { band ->
            AxilVideoEngine.eqBandDb(band, preset, preamp)
        }
        _uiState.update {
            it.copy(eqEnabled = true, eqPreset = preset, eqBandsDb = bands)
        }
        applyEqualizerBands(bands, preamp)
    }

    fun setEqBandGain(bandIdx: Int, gainDb: Float) {
        val updated = _uiState.value.eqBandsDb.toMutableList()
        if (bandIdx in updated.indices) {
            updated[bandIdx] = gainDb.coerceIn(-20f, 20f)
        }
        _uiState.update { it.copy(eqEnabled = true, eqBandsDb = updated) }
        applyEqualizerBands(updated, _uiState.value.eqPreampDb)
    }

    private fun applyEqualizerBands(bandsDb: List<Float>, preampDb: Float) {
        val mp = mediaPlayer ?: return
        val eq = equalizer ?: MediaPlayer.Equalizer.create().also { equalizer = it }
        eq.preAmp = preampDb.coerceIn(-20f, 20f)
        val count = minOf(bandsDb.size, MediaPlayer.Equalizer.getBandCount())
        for (i in 0 until count) {
            eq.setAmp(i, bandsDb[i].coerceIn(-20f, 20f))
        }
        mp.setEqualizer(eq)
    }

    fun toggleLoopPoint() {
        val pos = _uiState.value.positionMs
        val a = _uiState.value.loopAMs
        val b = _uiState.value.loopBMs
        when {
            a == null -> _uiState.update { it.copy(loopAMs = pos, loopBMs = null) }
            b == null -> {
                if (pos > a + 500L) {
                    _uiState.update { it.copy(loopBMs = pos) }
                } else {
                    _uiState.update { it.copy(loopAMs = null, loopBMs = null) }
                }
            }
            else -> _uiState.update { it.copy(loopAMs = null, loopBMs = null) }
        }
    }

    fun toggleLock() {
        _uiState.update { it.copy(isLocked = !it.isLocked) }
    }

    fun toggleTelemetryHud() {
        _uiState.update { it.copy(showTelemetryHud = !it.showTelemetryHud) }
    }

    private fun handleVlcEvent(event: MediaPlayer.Event) {
        val mp = mediaPlayer ?: return
        when (event.type) {
            MediaPlayer.Event.Playing -> {
                refreshTracks()
                updateTelemetryFromCurrentMedia()
                _uiState.update {
                    it.copy(
                        isPlaying = true,
                        isBuffering = false,
                        errorMessage = null,
                        durationMs = mp.length.coerceAtLeast(0L)
                    )
                }
            }
            MediaPlayer.Event.Paused -> {
                _uiState.update { it.copy(isPlaying = false, isBuffering = false) }
            }
            MediaPlayer.Event.Buffering -> {
                _uiState.update { it.copy(isBuffering = event.buffering < 100f) }
            }
            MediaPlayer.Event.TimeChanged -> {
                val timeMs = event.timeChanged.coerceAtLeast(0L)
                val durMs = mp.length.coerceAtLeast(_uiState.value.durationMs)
                val loopA = _uiState.value.loopAMs
                val loopB = _uiState.value.loopBMs
                if (loopA != null && loopB != null && timeMs >= loopB) {
                    mp.time = loopA
                }
                totalFrameSamples++
                if (totalFrameSamples % 4L == 0L) {
                    updateTelemetryFromCurrentMedia()
                }
                _uiState.update {
                    it.copy(positionMs = timeMs, durationMs = durMs, isBuffering = false)
                }
            }
            MediaPlayer.Event.LengthChanged -> {
                _uiState.update { it.copy(durationMs = event.lengthChanged.coerceAtLeast(0L)) }
            }
            MediaPlayer.Event.EndReached -> {
                _uiState.update { it.copy(isPlaying = false, isBuffering = false) }
            }
            MediaPlayer.Event.EncounteredError -> {
                _uiState.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = "Couldn't play this video. Check the link or try Software decoder."
                    )
                }
            }
        }
    }

    private fun refreshTracks() {
        val mp = mediaPlayer ?: return
        val curAudio = mp.audioTrack
        val curSpu = mp.spuTrack
        val audioList = mp.audioTracks?.map { t ->
            TrackOption(id = t.id, name = t.name ?: "Track ${t.id}", isSelected = t.id == curAudio)
        } ?: emptyList()
        val subList = mp.spuTracks?.map { t ->
            TrackOption(id = t.id, name = t.name ?: "Subtitle ${t.id}", isSelected = t.id == curSpu)
        } ?: emptyList()
        _uiState.update { it.copy(audioTracks = audioList, subtitleTracks = subList) }
    }

    private fun updateTelemetryFromCurrentMedia() {
        val mp = mediaPlayer ?: return
        val vTrack = mp.currentVideoTrack
        val w = vTrack?.width ?: _uiState.value.telemetry.width
        val h = vTrack?.height ?: _uiState.value.telemetry.height
        val fps = if (vTrack != null && vTrack.frameRateDen > 0) {
            (vTrack.frameRateNum.toFloat() / vTrack.frameRateDen.toFloat()).coerceIn(1f, 240f)
        } else {
            60f
        }

        val codecRaw = vTrack?.codec ?: "Auto"
        val codecUpper = codecRaw.uppercase()
        val codecId = when {
            codecUpper.contains("HEVC") || codecUpper.contains("H265") || codecUpper.contains("HVC1") -> 1
            codecUpper.contains("AV01") || codecUpper.contains("AV1") -> 2
            codecUpper.contains("VP9") || codecUpper.contains("VP09") -> 3
            codecUpper.contains("H264") || codecUpper.contains("AVC") -> 4
            codecUpper.contains("MP4") || codecUpper.contains("MPG") -> 5
            else -> 6
        }

        val descLower = (vTrack?.description ?: "").lowercase()
        val hdrMode = when {
            descLower.contains("dolby") || codecUpper.contains("DVHE") || codecUpper.contains("DVH1") -> HdrMode.DOLBY_VISION
            descLower.contains("hdr10+") -> HdrMode.HDR10_PLUS
            descLower.contains("hlg") -> HdrMode.HLG
            descLower.contains("hdr") || descLower.contains("10bit") || descLower.contains("main10") -> HdrMode.HDR10
            else -> HdrMode.SDR
        }

        val tier = AxilVideoEngine.resolutionTier(w, h)
        val budgetUs = AxilVideoEngine.frameBudgetUs(fps, hdrMode)
        val avSync = AxilVideoEngine.avSyncDecision(0L, _uiState.value.audioDelayMs * 1000L, budgetUs, 2000L)
        val hwEnabled = _uiState.value.decoderPreference != DecoderPreference.SOFTWARE_ALL_CODEC
        val decStrategy = AxilVideoEngine.decoderStrategy(tier, hdrMode, hwEnabled, codecId)
        val bitDepth = if (hdrMode != HdrMode.SDR) 10 else 8
        val bwKbps = AxilVideoEngine.estimatedBandwidthKbps(w, h, fps.toInt(), bitDepth, hdrMode)
        val health = AxilVideoEngine.playbackHealthScore(
            dropped = droppedFrameSamples,
            total = totalFrameSamples.coerceAtLeast(1L),
            decodeUs = (budgetUs * 65L) / 100L,
            budgetUs = budgetUs
        )
        val toneMappedNits = AxilVideoEngine.hdrToneMapNits(
            inputNits = 1000,
            maxDisplayNits = 600,
            peakContentNits = if (hdrMode != HdrMode.SDR) 4000 else 100
        )

        _uiState.update { state ->
            state.copy(
                telemetry = PlayerTelemetry(
                    width = w,
                    height = h,
                    fps = fps,
                    resolutionTier = tier,
                    hdrMode = hdrMode,
                    frameBudgetUs = budgetUs,
                    avSyncAction = avSync,
                    healthScore = health,
                    decoderStrategy = decStrategy,
                    estimatedBandwidthKbps = bwKbps,
                    videoCodec = codecRaw,
                    audioCodec = state.audioTracks.firstOrNull { it.isSelected }?.name ?: "Auto",
                    containerFormat = state.telemetry.containerFormat,
                    toneMapInputNits = if (hdrMode != HdrMode.SDR) 1000 else 100,
                    toneMapOutputNits = toneMappedNits,
                    droppedFrames = droppedFrameSamples,
                    totalFrames = totalFrameSamples
                )
            )
        }
    }

    private fun saveCurrentResumePosition() {
        val pos = mediaPlayer?.time ?: 0L
        if (currentMediaKeyHash != 0L && pos > 3000L) {
            prefs.edit().putLong("pos_$currentMediaKeyHash", pos).apply()
        }
    }

    private fun closeOpenFd() {
        try {
            openFd?.close()
        } catch (_: Exception) {
        }
        openFd = null
    }

    private fun releasePlayerOnly() {
        try {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                if (mp.vlcVout.areViewsAttached()) mp.detachViews()
                mp.release()
            }
        } catch (_: Exception) {
        }
        try {
            libVlc?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        libVlc = null
    }

    fun release() {
        saveCurrentResumePosition()
        closeOpenFd()
        releasePlayerOnly()
        attachedLayout = null
    }
}
