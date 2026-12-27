package com.axil.vlcplayer.nativebridge

import java.nio.ByteBuffer

/**
 * Direct JNI bridge to the Axil Native Video Engine (`libaxil_video_engine.so`).
 *
 * Compiled directly from `src/main.axil` to 16 KB page-aligned ELF64 shared libraries
 * for both `arm64-v8a` and `x86_64` using the Axil native compiler (Zero NDK).
 */
object AxilVideoEngine {
    @Volatile
    var isNativeLoaded: Boolean = false
        private set

    init {
        isNativeLoaded = try {
            System.loadLibrary("axil_video_engine")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }

    // --- Raw Axil JNI External Symbols (1:1 with src/main.axil) ---

    @JvmStatic external fun classifyResolutionTier(w: Long, h: Long): Long
    @JvmStatic external fun computeFrameBudgetUs(fpsX100: Long, hdrFlags: Long): Long
    @JvmStatic external fun computeAvSyncDecision(videoPtsUs: Long, audioPtsUs: Long, frameBudgetUs: Long, jitterUs: Long): Long
    @JvmStatic external fun computePlaybackHealthScore(droppedFrames: Long, totalFrames: Long, decodeUs: Long, budgetUs: Long): Long
    @JvmStatic external fun estimateBandwidthKbps(width: Long, height: Long, fps: Long, bitDepth: Long, hdrFlags: Long): Long
    @JvmStatic external fun selectDecoderMode(resTier: Long, hdrFlags: Long, hwAvailable: Long, codecId: Long): Long
    @JvmStatic external fun computeSeekTargetMs(currentMs: Long, durationMs: Long, deltaMs: Long): Long
    @JvmStatic external fun computeAdaptiveSeekStepMs(durationMs: Long, velocityPx: Long): Long
    @JvmStatic external fun computeGestureLevel(startLevel: Long, deltaPx: Long, spanPx: Long, maxLevel: Long): Long
    @JvmStatic external fun adjustSubtitlePtsMs(ptsMs: Long, delayMs: Long, speedX100: Long): Long
    @JvmStatic external fun computeEqBandMillibel(bandIdx: Long, presetId: Long, preampMb: Long): Long
    @JvmStatic external fun computeHdrToneMapNits(inputNits: Long, maxDisplayNits: Long, peakContentNits: Long): Long
    @JvmStatic external fun sniffContainerMagic(b0: Long, b1: Long, b2: Long, b3: Long, b4: Long, b5: Long): Long
    @JvmStatic external fun hashMediaKey(ptr: Long, len: Long): Long
    @JvmStatic external fun computeBitrateKbps(fileBytes: Long, durationMs: Long): Long
    @JvmStatic external fun computeScrubProgressPermille(posMs: Long, durMs: Long): Long
    @JvmStatic external fun computeDisplayRefreshHz(fpsX100: Long, maxDisplayHz: Long): Long
    @JvmStatic external fun computeCacheWindowMs(resTier: Long, isNetwork: Long, bitrateKbps: Long): Long
    @JvmStatic external fun computeThumbnailDims(srcW: Long, srcH: Long, maxPx: Long): Long

    // --- Safe Kotlin Helpers (delegate to Axil .so on Android, mirror for host JVM tests) ---

    fun resolutionTier(width: Int, height: Int): ResolutionTier {
        val code = if (isNativeLoaded) {
            classifyResolutionTier(width.toLong(), height.toLong()).toInt()
        } else {
            when {
                width >= 7000 || height >= 4000 -> 5
                width >= 3500 || height >= 2000 -> 4
                width >= 2400 -> 3
                width >= 1800 -> 2
                width >= 1200 -> 1
                else -> 0
            }
        }
        return ResolutionTier.fromCode(code)
    }

    fun frameBudgetUs(fps: Float, hdrMode: HdrMode): Long {
        val fpsX100 = (fps * 100f).toLong().coerceAtLeast(100L)
        return if (isNativeLoaded) {
            computeFrameBudgetUs(fpsX100, hdrMode.flag.toLong())
        } else {
            val base = 100_000_000L / fpsX100
            if (hdrMode.flag > 0) (base * 95L) / 100L else base
        }
    }

    fun avSyncDecision(videoPtsUs: Long, audioPtsUs: Long, frameBudgetUs: Long, jitterUs: Long = 2000L): AvSyncAction {
        val code = if (isNativeLoaded) {
            computeAvSyncDecision(videoPtsUs, audioPtsUs, frameBudgetUs, jitterUs).toInt()
        } else {
            val bud = if (frameBudgetUs <= 0L) 16666L else frameBudgetUs
            val diff = videoPtsUs - audioPtsUs
            val resync = bud * 12L
            when {
                diff > resync || diff < -resync -> 3
                diff > bud * 2L + jitterUs -> 1
                diff < -bud - jitterUs -> 2
                else -> 0
            }
        }
        return AvSyncAction.fromCode(code)
    }

    fun playbackHealthScore(dropped: Long, total: Long, decodeUs: Long, budgetUs: Long): Int {
        val raw = if (isNativeLoaded) {
            computePlaybackHealthScore(dropped, total, decodeUs, budgetUs).toInt()
        } else {
            var score = 100L
            if (total > 0L) score -= ((dropped * 100L) / total) * 2L
            if (budgetUs > 0L && decodeUs > budgetUs) score -= ((decodeUs - budgetUs) * 50L) / budgetUs
            score.coerceIn(0L, 100L).toInt()
        }
        return raw.coerceIn(0, 100)
    }

    fun estimatedBandwidthKbps(width: Int, height: Int, fps: Int, bitDepth: Int, hdrMode: HdrMode): Long {
        return if (isNativeLoaded) {
            estimateBandwidthKbps(width.toLong(), height.toLong(), fps.toLong(), bitDepth.toLong(), hdrMode.flag.toLong())
        } else {
            val bd = bitDepth.coerceAtLeast(8).toLong()
            val f = if (fps <= 0) 60L else fps.toLong()
            val kpx = (width.toLong() * height.toLong() * f) / 1000L
            val est = ((kpx * bd * 3L) / 2L) / 120L
            if (hdrMode.flag > 0) (est * 125L) / 100L else est
        }
    }

    fun decoderStrategy(tier: ResolutionTier, hdrMode: HdrMode, hwAvailable: Boolean, codecId: Int): DecoderStrategy {
        val code = if (isNativeLoaded) {
            selectDecoderMode(tier.code.toLong(), hdrMode.flag.toLong(), if (hwAvailable) 1L else 0L, codecId.toLong()).toInt()
        } else {
            when {
                !hwAvailable -> 3
                tier.code >= 4 -> 0
                hdrMode.flag > 0 -> 1
                codecId <= 4 -> 1
                else -> 2
            }
        }
        return DecoderStrategy.fromCode(code)
    }

    fun seekTargetMs(currentMs: Long, durationMs: Long, deltaMs: Long): Long {
        return if (isNativeLoaded) {
            computeSeekTargetMs(currentMs, durationMs, deltaMs)
        } else {
            val t = (currentMs + deltaMs).coerceAtLeast(0L)
            if (durationMs > 0L) t.coerceAtMost(durationMs) else t
        }
    }

    fun adaptiveSeekStepMs(durationMs: Long, velocityPx: Long): Long {
        return if (isNativeLoaded) {
            computeAdaptiveSeekStepMs(durationMs, velocityPx)
        } else {
            val v = kotlin.math.abs(velocityPx)
            val base = when {
                durationMs > 3_600_000L -> 30_000L
                durationMs > 900_000L -> 15_000L
                durationMs < 120_000L -> 5_000L
                else -> 10_000L
            }
            if (v > 2400L) base * 2L else base
        }
    }

    fun gestureLevel(startLevel: Int, deltaPx: Int, spanPx: Int, maxLevel: Int): Int {
        return if (isNativeLoaded) {
            computeGestureLevel(startLevel.toLong(), deltaPx.toLong(), spanPx.toLong(), maxLevel.toLong()).toInt()
        } else {
            val sp = if (spanPx <= 0) 1000 else spanPx
            (startLevel + (deltaPx * maxLevel) / sp).coerceIn(0, maxLevel)
        }
    }

    fun subtitlePtsMs(ptsMs: Long, delayMs: Long, speed: Float): Long {
        val sp = (speed * 100f).toLong().coerceAtLeast(25L)
        return if (isNativeLoaded) {
            adjustSubtitlePtsMs(ptsMs, delayMs, sp)
        } else {
            ((ptsMs * 100L) / sp + delayMs).coerceAtLeast(0L)
        }
    }

    fun eqBandDb(bandIdx: Int, preset: EqPreset, preampDb: Float = 0f): Float {
        val preampMb = (preampDb * 100f).toLong()
        val mb = if (isNativeLoaded) {
            computeEqBandMillibel(bandIdx.toLong(), preset.id.toLong(), preampMb)
        } else {
            val g = when (preset) {
                EqPreset.FLAT -> 0L
                EqPreset.CINEMA -> when {
                    bandIdx <= 1 -> 450L; bandIdx <= 3 -> 150L; bandIdx <= 6 -> 300L; else -> 350L
                }
                EqPreset.BASS_BOOST -> when {
                    bandIdx <= 2 -> 750L; bandIdx <= 4 -> 200L; else -> 0L
                }
                EqPreset.VOCAL -> when {
                    bandIdx <= 2 -> -200L; bandIdx <= 6 -> 550L; else -> 150L
                }
                EqPreset.NIGHT -> when {
                    bandIdx <= 2 -> -500L; bandIdx <= 6 -> 400L; else -> -150L
                }
                EqPreset.HI_RES -> when {
                    bandIdx <= 1 -> 300L; bandIdx >= 7 -> 400L; else -> 50L
                }
            }
            (g + preampMb).coerceIn(-2000L, 2000L)
        }
        return mb / 100f
    }

    fun hdrToneMapNits(inputNits: Int, maxDisplayNits: Int, peakContentNits: Int): Int {
        return if (isNativeLoaded) {
            computeHdrToneMapNits(inputNits.toLong(), maxDisplayNits.toLong(), peakContentNits.toLong()).toInt()
        } else {
            val disp = if (maxDisplayNits <= 0) 400 else maxDisplayNits
            val peak = if (peakContentNits <= 0) 1000 else peakContentNits
            if (inputNits <= 0) return 0
            var out = (inputNits.toLong() * disp) / (inputNits + disp)
            if (peak > disp) out = (out * 115L) / 100L
            out.coerceAtMost(disp.toLong()).toInt()
        }
    }

    fun sniffContainer(header: ByteArray): ContainerFormat {
        if (header.size < 6) return ContainerFormat.UNKNOWN
        val code = if (isNativeLoaded) {
            sniffContainerMagic(
                (header[0].toInt() and 0xFF).toLong(),
                (header[1].toInt() and 0xFF).toLong(),
                (header[2].toInt() and 0xFF).toLong(),
                (header[3].toInt() and 0xFF).toLong(),
                (header[4].toInt() and 0xFF).toLong(),
                (header[5].toInt() and 0xFF).toLong(),
            ).toInt()
        } else {
            val b = header.map { it.toInt() and 0xFF }
            when {
                b[0] == 0x1A && b[1] == 0x45 && b[2] == 0xDF && b[3] == 0xA3 -> 1
                b[4] == 0x66 && b[5] == 0x74 -> 2
                b[0] == 0x52 && b[1] == 0x49 && b[2] == 0x46 && b[3] == 0x46 -> 3
                b[0] == 0x46 && b[1] == 0x4C && b[2] == 0x56 -> 4
                b[0] == 0x47 -> 5
                b[0] == 0x4F && b[1] == 0x67 && b[2] == 0x67 && b[3] == 0x53 -> 6
                b[0] == 0x30 && b[1] == 0x26 && b[2] == 0xB2 && b[3] == 0x75 -> 7
                else -> 0
            }
        }
        return ContainerFormat.fromCode(code)
    }

    fun bitrateKbps(fileBytes: Long, durationMs: Long): Long {
        return if (isNativeLoaded) {
            computeBitrateKbps(fileBytes, durationMs)
        } else {
            if (durationMs > 0L) (fileBytes * 8L) / durationMs else 0L
        }
    }

    fun scrubProgressPermille(posMs: Long, durMs: Long): Int {
        return if (isNativeLoaded) {
            computeScrubProgressPermille(posMs, durMs).toInt()
        } else {
            if (durMs > 0L && posMs > 0L) ((posMs * 1000L) / durMs).coerceIn(0L, 1000L).toInt() else 0
        }
    }

    fun optimalDisplayRefreshHz(fps: Float, maxDisplayHz: Int): Float {
        val fpsX100 = (fps * 100f).toLong().coerceAtLeast(100L)
        val hz = if (isNativeLoaded) {
            computeDisplayRefreshHz(fpsX100, maxDisplayHz.toLong()).toInt()
        } else {
            if (maxDisplayHz >= 120 && (fpsX100 >= 5500L || fpsX100 <= 2500L)) 120 else 60
        }
        return hz.toFloat()
    }

    fun cacheWindowMs(tier: ResolutionTier, isNetwork: Boolean, bitrateKbps: Long): Long {
        return if (isNativeLoaded) {
            computeCacheWindowMs(tier.code.toLong(), if (isNetwork) 1L else 0L, bitrateKbps)
        } else {
            if (isNetwork) (if (tier.code >= 4) 2000L else 1200L) else (if (tier.code >= 5) 500L else 350L)
        }
    }

    fun thumbnailDims(srcW: Int, srcH: Int, maxPx: Int = 240): Pair<Int, Int> {
        val packed = if (isNativeLoaded) {
            computeThumbnailDims(srcW.toLong(), srcH.toLong(), maxPx.toLong())
        } else {
            ((maxPx.toLong() shl 16) or ((maxPx * 9) / 16).toLong())
        }
        val w = ((packed ushr 16) and 0xFFFFL).toInt().coerceAtLeast(32)
        val h = (packed and 0xFFFFL).toInt().coerceAtLeast(32)
        return w to h
    }

    fun mediaKeyHash(uri: String): Long {
        val bytes = uri.toByteArray(Charsets.UTF_8)
        var h = 2166136261L
        for (b in bytes) {
            h = ((h xor (b.toInt() and 0xFF).toLong()) * 16777619L) and 0xFFFFFFFFL
        }
        return h
    }
}

enum class ResolutionTier(val code: Int, val label: String) {
    SD(0, "SD"),
    HD_720P(1, "720p HD"),
    FHD_1080P(2, "1080p FHD"),
    QHD_2K(3, "2K QHD"),
    UHD_4K(4, "4K UHD"),
    UHD_8K(5, "8K UHD");

    companion object {
        fun fromCode(code: Int): ResolutionTier = entries.firstOrNull { it.code == code } ?: SD
    }
}

enum class HdrMode(val flag: Int, val label: String) {
    SDR(0, "SDR"),
    HDR10(1, "HDR10"),
    HDR10_PLUS(2, "HDR10+"),
    HLG(3, "HLG"),
    DOLBY_VISION(4, "Dolby Vision")
}

enum class AvSyncAction(val code: Int, val label: String) {
    PRESENT(0, "LOCKED"),
    HOLD(1, "HOLD"),
    DROP_FRAME(2, "DROP"),
    HARD_RESYNC(3, "RESYNC");

    companion object {
        fun fromCode(code: Int): AvSyncAction = entries.firstOrNull { it.code == code } ?: PRESENT
    }
}

enum class DecoderStrategy(val code: Int, val label: String) {
    HW_ZERO_COPY_HDR(0, "HW Zero-Copy 8K HDR"),
    HW_MEDIACODEC(1, "HW MediaCodec"),
    HYBRID_HW_SW(2, "Hybrid HW/SW"),
    SW_MULTITHREAD(3, "SW Multi-Thread (dav1d/FFmpeg)");

    companion object {
        fun fromCode(code: Int): DecoderStrategy = entries.firstOrNull { it.code == code } ?: HW_MEDIACODEC
    }
}

enum class EqPreset(val id: Int, val label: String) {
    FLAT(0, "Flat"),
    CINEMA(1, "Cinema"),
    BASS_BOOST(2, "Bass Boost"),
    VOCAL(3, "Vocal"),
    NIGHT(4, "Night"),
    HI_RES(5, "Hi-Res")
}

enum class ContainerFormat(val code: Int, val label: String) {
    UNKNOWN(0, "MEDIA"),
    MKV_WEBM(1, "MKV / WebM"),
    MP4_MOV(2, "MP4 / MOV"),
    AVI(3, "AVI"),
    FLV(4, "FLV"),
    MPEG_TS(5, "MPEG-TS"),
    OGG(6, "OGG"),
    WMV_ASF(7, "WMV / ASF");

    companion object {
        fun fromCode(code: Int): ContainerFormat = entries.firstOrNull { it.code == code } ?: UNKNOWN
    }
}
