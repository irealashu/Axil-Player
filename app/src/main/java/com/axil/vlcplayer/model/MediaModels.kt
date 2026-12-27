package com.axil.vlcplayer.model

import android.net.Uri
import com.axil.vlcplayer.nativebridge.AvSyncAction
import com.axil.vlcplayer.nativebridge.ContainerFormat
import com.axil.vlcplayer.nativebridge.DecoderStrategy
import com.axil.vlcplayer.nativebridge.EqPreset
import com.axil.vlcplayer.nativebridge.HdrMode
import com.axil.vlcplayer.nativebridge.ResolutionTier

data class VideoItem(
    val id: Long,
    val uri: Uri,
    val title: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val containerFormat: ContainerFormat,
    val resolutionTier: ResolutionTier,
    val bitrateKbps: Long,
    val mediaKeyHash: Long,
    val isNetwork: Boolean = false
)

data class TrackOption(
    val id: Int,
    val name: String,
    val isSelected: Boolean
)

enum class AspectRatioMode(val label: String, val vlcRatio: String?) {
    BEST_FIT("Best Fit", null),
    FILL("Fill Screen", null),
    RATIO_16_9("16:9", "16:9"),
    RATIO_21_9("21:9 Cinema", "21:9"),
    RATIO_4_3("4:3", "4:3"),
    ORIGINAL("Original", null)
}

enum class DecoderPreference(val label: String, val description: String) {
    AUTO_8K_HDR("Auto 8K HDR (HW Zero-Copy)", "Hardware MediaCodec zero-copy with automatic SW fallback"),
    HARDWARE_ONLY("Hardware MediaCodec", "Force GPU/MediaCodec decoding for 4K/8K 60fps HDR"),
    SOFTWARE_ALL_CODEC("Software All-Codec (FFmpeg/dav1d)", "Multi-threaded CPU decoding for rare/legacy codecs")
}

data class PlayerTelemetry(
    val width: Int = 0,
    val height: Int = 0,
    val fps: Float = 60f,
    val resolutionTier: ResolutionTier = ResolutionTier.SD,
    val hdrMode: HdrMode = HdrMode.SDR,
    val frameBudgetUs: Long = 16666L,
    val avSyncAction: AvSyncAction = AvSyncAction.PRESENT,
    val healthScore: Int = 100,
    val decoderStrategy: DecoderStrategy = DecoderStrategy.HW_ZERO_COPY_HDR,
    val estimatedBandwidthKbps: Long = 0L,
    val videoCodec: String = "Auto",
    val audioCodec: String = "Auto",
    val containerFormat: ContainerFormat = ContainerFormat.UNKNOWN,
    val toneMapInputNits: Int = 1000,
    val toneMapOutputNits: Int = 600,
    val droppedFrames: Long = 0L,
    val totalFrames: Long = 0L
)

data class PlayerUiState(
    val currentTitle: String = "",
    val currentUri: Uri? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val aspectRatioMode: AspectRatioMode = AspectRatioMode.BEST_FIT,
    val decoderPreference: DecoderPreference = DecoderPreference.AUTO_8K_HDR,
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val subtitleDelayMs: Long = 0L,
    val audioDelayMs: Long = 0L,
    val eqEnabled: Boolean = false,
    val eqPreset: EqPreset = EqPreset.FLAT,
    val eqPreampDb: Float = 0f,
    val eqBandsDb: List<Float> = List(10) { 0f },
    val loopAMs: Long? = null,
    val loopBMs: Long? = null,
    val isLocked: Boolean = false,
    val showTelemetryHud: Boolean = false,
    val telemetry: PlayerTelemetry = PlayerTelemetry(),
    val errorMessage: String? = null
)

data class SampleStreamPreset(
    val title: String,
    val subtitle: String,
    val url: String,
    val badge: String
)

object SampleStreams {
    val presets = listOf(
        SampleStreamPreset(
            title = "Big Buck Bunny 60fps (MP4)",
            subtitle = "High-framerate H.264 60fps reference stream",
            url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
            badge = "60 FPS"
        ),
        SampleStreamPreset(
            title = "Tears of Steel 4K Master (HLS)",
            subtitle = "Adaptive bitrate HLS cinema stream",
            url = "https://demo.unified-streaming.com/k8s/features/stable/video/tears-of-steel/tears-of-steel.ism/.m3u8",
            badge = "HLS 4K"
        ),
        SampleStreamPreset(
            title = "Sintel Open Movie (MP4)",
            subtitle = "Multi-channel cinema audio & widescreen test",
            url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
            badge = "CINEMA"
        )
    )
}
