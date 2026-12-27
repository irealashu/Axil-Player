package com.axil.vlcplayer

import com.axil.vlcplayer.nativebridge.AvSyncAction
import com.axil.vlcplayer.nativebridge.AxilVideoEngine
import com.axil.vlcplayer.nativebridge.ContainerFormat
import com.axil.vlcplayer.nativebridge.DecoderStrategy
import com.axil.vlcplayer.nativebridge.EqPreset
import com.axil.vlcplayer.nativebridge.HdrMode
import com.axil.vlcplayer.nativebridge.ResolutionTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AxilVideoEngineTest {

    @Test
    fun classifies8kAnd4kResolutionTiers() {
        assertEquals(ResolutionTier.UHD_8K, AxilVideoEngine.resolutionTier(7680, 4320))
        assertEquals(ResolutionTier.UHD_4K, AxilVideoEngine.resolutionTier(3840, 2160))
        assertEquals(ResolutionTier.FHD_1080P, AxilVideoEngine.resolutionTier(1920, 1080))
        assertEquals(ResolutionTier.HD_720P, AxilVideoEngine.resolutionTier(1280, 720))
        assertEquals(ResolutionTier.SD, AxilVideoEngine.resolutionTier(854, 480))
    }

    @Test
    fun computes60fpsHdrFrameBudgetUs() {
        assertEquals(16666L, AxilVideoEngine.frameBudgetUs(60f, HdrMode.SDR))
        assertEquals(15832L, AxilVideoEngine.frameBudgetUs(60f, HdrMode.HDR10))
    }

    @Test
    fun evaluatesAvSyncDecisions() {
        assertEquals(AvSyncAction.PRESENT, AxilVideoEngine.avSyncDecision(100_000L, 100_000L, 16_666L, 2_000L))
        assertEquals(AvSyncAction.HOLD, AxilVideoEngine.avSyncDecision(150_000L, 100_000L, 16_666L, 2_000L))
        assertEquals(AvSyncAction.DROP_FRAME, AxilVideoEngine.avSyncDecision(70_000L, 100_000L, 16_666L, 2_000L))
        assertEquals(AvSyncAction.HARD_RESYNC, AxilVideoEngine.avSyncDecision(400_000L, 100_000L, 16_666L, 2_000L))
    }

    @Test
    fun selectsZeroCopyHwFor8kHdr() {
        assertEquals(
            DecoderStrategy.HW_ZERO_COPY_HDR,
            AxilVideoEngine.decoderStrategy(ResolutionTier.UHD_8K, HdrMode.HDR10, hwAvailable = true, codecId = 1)
        )
        assertEquals(
            DecoderStrategy.SW_MULTITHREAD,
            AxilVideoEngine.decoderStrategy(ResolutionTier.UHD_8K, HdrMode.HDR10, hwAvailable = false, codecId = 1)
        )
    }

    @Test
    fun clampsSeekTargetsAndComputesEqCurves() {
        assertEquals(0L, AxilVideoEngine.seekTargetMs(5_000L, 60_000L, -10_000L))
        assertEquals(60_000L, AxilVideoEngine.seekTargetMs(55_000L, 60_000L, 10_000L))
        assertEquals(4.5f, AxilVideoEngine.eqBandDb(0, EqPreset.CINEMA, 0f), 0.01f)
        assertEquals(7.5f, AxilVideoEngine.eqBandDb(1, EqPreset.BASS_BOOST, 0f), 0.01f)
    }

    @Test
    fun sniffsMajorVideoContainerMagicBytes() {
        assertEquals(
            ContainerFormat.MKV_WEBM,
            AxilVideoEngine.sniffContainer(byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0x00, 0x00))
        )
        assertEquals(
            ContainerFormat.MP4_MOV,
            AxilVideoEngine.sniffContainer(byteArrayOf(0x00, 0x00, 0x00, 0x20, 0x66, 0x74))
        )
        assertEquals(
            ContainerFormat.MPEG_TS,
            AxilVideoEngine.sniffContainer(byteArrayOf(0x47, 0x40, 0x00, 0x10, 0x00, 0x00))
        )
        assertTrue(AxilVideoEngine.hdrToneMapNits(1000, 600, 4000) in 400..600)
    }
}
