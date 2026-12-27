package com.axil.vlcplayer

import com.axil.vlcplayer.nativebridge.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AxilVideoEngineTest {

    @Test
    fun classifies8kAnd4kResolutionTiers() {
        assertEquals(ResolutionTier.UHD_8K, AxilEngine.resolutionTier(7680, 4320))
        assertEquals(ResolutionTier.UHD_4K, AxilEngine.resolutionTier(3840, 2160))
        assertEquals(ResolutionTier.FHD_1080P, AxilEngine.resolutionTier(1920, 1080))
        assertEquals(ResolutionTier.HD_720P, AxilEngine.resolutionTier(1280, 720))
        assertEquals(ResolutionTier.SD, AxilEngine.resolutionTier(854, 480))
    }

    @Test
    fun computes60fpsHdrFrameBudgetUs() {
        assertEquals(16666L, AxilEngine.frameBudgetUs(60f, HdrMode.SDR))
        assertEquals(15832L, AxilEngine.frameBudgetUs(60f, HdrMode.HDR10))
    }

    @Test
    fun evaluatesAvSyncDecisions() {
        assertEquals(AvSyncAction.PRESENT, AxilEngine.avSyncDecision(100_000L, 100_000L, 16_666L, 2_000L))
        assertEquals(AvSyncAction.HOLD, AxilEngine.avSyncDecision(150_000L, 100_000L, 16_666L, 2_000L))
        assertEquals(AvSyncAction.DROP_FRAME, AxilEngine.avSyncDecision(70_000L, 100_000L, 16_666L, 2_000L))
        assertEquals(AvSyncAction.HARD_RESYNC, AxilEngine.avSyncDecision(400_000L, 100_000L, 16_666L, 2_000L))
    }

    @Test
    fun selectsZeroCopyHwFor8kHdr() {
        assertEquals(
            DecoderStrategy.HW_ZERO_COPY_HDR,
            AxilEngine.decoderStrategy(ResolutionTier.UHD_8K, HdrMode.HDR10, hwAvailable = true, codecId = 1)
        )
        assertEquals(
            DecoderStrategy.SW_MULTITHREAD,
            AxilEngine.decoderStrategy(ResolutionTier.UHD_8K, HdrMode.HDR10, hwAvailable = false, codecId = 1)
        )
    }

    @Test
    fun clampsSeekTargetsAndComputesEqCurves() {
        assertEquals(0L, AxilEngine.seekTargetMs(5_000L, 60_000L, -10_000L))
        assertEquals(60_000L, AxilEngine.seekTargetMs(55_000L, 60_000L, 10_000L))
        assertEquals(4.5f, AxilEngine.eqBandDb(0, EqPreset.CINEMA, 0f), 0.01f)
        assertEquals(7.5f, AxilEngine.eqBandDb(1, EqPreset.BASS_BOOST, 0f), 0.01f)
    }

    @Test
    fun sniffsMajorVideoContainerMagicBytes() {
        assertEquals(
            ContainerFormat.MKV_WEBM,
            AxilEngine.sniffContainer(byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0x00, 0x00))
        )
        assertEquals(
            ContainerFormat.MP4_MOV,
            AxilEngine.sniffContainer(byteArrayOf(0x00, 0x00, 0x00, 0x20, 0x66, 0x74))
        )
        assertEquals(
            ContainerFormat.MPEG_TS,
            AxilEngine.sniffContainer(byteArrayOf(0x47, 0x40, 0x00, 0x10, 0x00, 0x00))
        )
        assertTrue(AxilEngine.hdrToneMapNits(1000, 600, 4000) in 400..600)
    }
}
