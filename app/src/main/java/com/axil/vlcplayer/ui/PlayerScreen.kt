package com.axil.vlcplayer.ui

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.axil.vlcplayer.model.AspectRatioMode
import com.axil.vlcplayer.model.DecoderPreference
import com.axil.vlcplayer.model.PlayerTelemetry
import com.axil.vlcplayer.model.PlayerUiState
import com.axil.vlcplayer.nativebridge.AxilVideoEngine
import com.axil.vlcplayer.nativebridge.EqPreset
import com.axil.vlcplayer.nativebridge.HdrMode
import com.axil.vlcplayer.player.VlcPlaybackEngine
import com.axil.vlcplayer.ui.components.ClayAccentPill
import com.axil.vlcplayer.ui.components.ClayCard
import com.axil.vlcplayer.ui.theme.ClayAmber
import com.axil.vlcplayer.ui.theme.ClayCoral
import com.axil.vlcplayer.ui.theme.ClayCoralDark
import com.axil.vlcplayer.ui.theme.ClayCoralLight
import com.axil.vlcplayer.ui.theme.ClayIndigo
import com.axil.vlcplayer.ui.theme.ClayRecessed
import com.axil.vlcplayer.ui.theme.ClaySurface
import com.axil.vlcplayer.ui.theme.InkPrimary
import com.axil.vlcplayer.ui.theme.InkSecondary
import kotlinx.coroutines.delay
import org.videolan.libvlc.util.VLCVideoLayout
import kotlin.math.abs

private enum class ActiveSheet { NONE, TRACKS, EQUALIZER, SETTINGS, INFO }
private enum class GestureMode { NONE, BRIGHTNESS, VOLUME, SEEK }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    engine: VlcPlaybackEngine,
    state: PlayerUiState,
    isInPipMode: Boolean,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    onPickExternalSubtitle: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var controlsVisible by remember { mutableStateOf(true) }
    var activeSheet by remember { mutableStateOf(ActiveSheet.NONE) }
    var viewportSize by remember { mutableStateOf(IntSize(1080, 1920)) }

    var gestureHudText by remember { mutableStateOf<String?>(null) }
    var gestureMode by remember { mutableStateOf(GestureMode.NONE) }
    var gestureStartVal by remember { mutableStateOf(0) }
    var gestureAccumPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(controlsVisible, state.isPlaying, activeSheet) {
        if (controlsVisible && state.isPlaying && activeSheet == ActiveSheet.NONE) {
            delay(3500L)
            controlsVisible = false
        }
    }

    DisposableEffect(Unit) {
        onDispose { engine.detachVideoLayout() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { viewportSize = it }
    ) {
        // Video Surface
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                VLCVideoLayout(ctx).also { layout ->
                    engine.attachVideoLayout(layout)
                }
            },
            update = { layout ->
                engine.attachVideoLayout(layout)
            }
        )

        // Touch Gesture Layer
        if (!isInPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(state.isLocked, state.durationMs, viewportSize) {
                        detectTapGestures(
                            onTap = { controlsVisible = !controlsVisible },
                            onDoubleTap = { offset ->
                                if (state.isLocked) return@detectTapGestures
                                val step = AxilVideoEngine.adaptiveSeekStepMs(state.durationMs, 1000L)
                                if (offset.x < viewportSize.width / 2f) {
                                    engine.seekByDelta(-step)
                                    gestureHudText = "-${step / 1000}s"
                                } else {
                                    engine.seekByDelta(step)
                                    gestureHudText = "+${step / 1000}s"
                                }
                            }
                        )
                    }
                    .pointerInput(state.isLocked, viewportSize) {
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                if (state.isLocked) return@detectDragGestures
                                gestureAccumPx = 0f
                                gestureMode = GestureMode.NONE
                                if (startOffset.x < viewportSize.width / 2f) {
                                    val curBr = ((activity?.window?.attributes?.screenBrightness ?: 0.5f)
                                        .coerceIn(0.05f, 1f) * 100f).toInt()
                                    gestureStartVal = curBr
                                } else {
                                    gestureStartVal = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                }
                            },
                            onDragEnd = {
                                gestureMode = GestureMode.NONE
                                gestureHudText = null
                            },
                            onDragCancel = {
                                gestureMode = GestureMode.NONE
                                gestureHudText = null
                            },
                            onDrag = { change, dragAmount ->
                                if (state.isLocked) return@detectDragGestures
                                change.consume()
                                if (gestureMode == GestureMode.NONE) {
                                    gestureMode = if (abs(dragAmount.x) > abs(dragAmount.y)) {
                                        GestureMode.SEEK
                                    } else if (change.position.x < viewportSize.width / 2f) {
                                        GestureMode.BRIGHTNESS
                                    } else {
                                        GestureMode.VOLUME
                                    }
                                }
                                when (gestureMode) {
                                    GestureMode.BRIGHTNESS -> {
                                        gestureAccumPx -= dragAmount.y
                                        val next = AxilVideoEngine.gestureLevel(
                                            startLevel = gestureStartVal,
                                            deltaPx = gestureAccumPx.toInt(),
                                            spanPx = (viewportSize.height / 2).coerceAtLeast(300),
                                            maxLevel = 100
                                        )
                                        activity?.window?.let { win ->
                                            val lp = win.attributes
                                            lp.screenBrightness = (next / 100f).coerceIn(0.02f, 1f)
                                            win.attributes = lp
                                        }
                                        gestureHudText = "Brightness $next%"
                                    }
                                    GestureMode.VOLUME -> {
                                        gestureAccumPx -= dragAmount.y
                                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(15)
                                        val next = AxilVideoEngine.gestureLevel(
                                            startLevel = gestureStartVal,
                                            deltaPx = gestureAccumPx.toInt(),
                                            spanPx = (viewportSize.height / 2).coerceAtLeast(300),
                                            maxLevel = maxVol
                                        )
                                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
                                        gestureHudText = "Volume ${(next * 100) / maxVol}%"
                                    }
                                    GestureMode.SEEK -> {
                                        engine.seekByDelta((dragAmount.x * 80f).toLong())
                                        gestureHudText = formatTimeMs(state.positionMs)
                                    }
                                    GestureMode.NONE -> Unit
                                }
                            }
                        )
                    }
            )
        }

        LaunchedEffect(gestureHudText, gestureMode) {
            if (gestureHudText != null && gestureMode == GestureMode.NONE) {
                delay(700L)
                gestureHudText = null
            }
        }

        if (state.isBuffering && state.errorMessage == null) {
            CircularProgressIndicator(
                color = ClayCoral,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Gesture Pill
        if (gestureHudText != null && !isInPipMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xDD1A1F2B))
                    .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 22.dp, vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val icon = when (gestureMode) {
                        GestureMode.BRIGHTNESS -> Icons.Rounded.Brightness6
                        GestureMode.VOLUME -> Icons.AutoMirrored.Rounded.VolumeUp
                        else -> Icons.Rounded.Forward10
                    }
                    Icon(icon, contentDescription = null, tint = ClayCoralLight, modifier = Modifier.size(20.dp))
                    Text(gestureHudText ?: "", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }

        // Clean Non-Overlapping Error Card
        if (state.errorMessage != null && !isInPipMode) {
            ClayCard(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 28.dp),
                cornerRadius = 26.dp,
                elevation = 14.dp
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = state.errorMessage,
                        color = InkPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ClayAccentPill(
                            modifier = Modifier.height(44.dp),
                            cornerRadius = 16.dp,
                            topColor = ClayCoralLight,
                            bottomColor = ClayCoral,
                            onClick = { engine.setDecoderPreference(DecoderPreference.SOFTWARE_ALL_CODEC) }
                        ) {
                            Text(
                                text = "Use Software",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 18.dp)
                            )
                        }
                        ClayCard(
                            modifier = Modifier.height(44.dp),
                            cornerRadius = 16.dp,
                            elevation = 4.dp,
                            onClick = { engine.retryCurrent() },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Retry",
                                color = InkPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Floating Controls
        if (!isInPipMode) {
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                if (state.isLocked) {
                    Box(modifier = Modifier.fillMaxSize().padding(20.dp)) {
                        IconButton(
                            onClick = { engine.toggleLock() },
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.65f))
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = "Unlock", tint = ClayCoralLight)
                        }
                    }
                } else {
                    PlayerControlsOverlay(
                        state = state,
                        showCenterTransport = state.errorMessage == null,
                        onBack = onBack,
                        onTogglePlay = { engine.togglePlayPause() },
                        onSeek = { engine.seekTo(it) },
                        onSeekDelta = { engine.seekByDelta(it) },
                        onToggleLock = { engine.toggleLock() },
                        onEnterPip = onEnterPip,
                        onOpenTracks = { activeSheet = ActiveSheet.TRACKS },
                        onOpenEqualizer = { activeSheet = ActiveSheet.EQUALIZER },
                        onOpenSettings = { activeSheet = ActiveSheet.SETTINGS },
                        onOpenInfo = { activeSheet = ActiveSheet.INFO }
                    )
                }
            }
        }
    }

    if (activeSheet != ActiveSheet.NONE) {
        ModalBottomSheet(
            onDismissRequest = { activeSheet = ActiveSheet.NONE },
            containerColor = ClaySurface,
            shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
        ) {
            when (activeSheet) {
                ActiveSheet.TRACKS -> TracksBottomSheet(
                    state = state,
                    onSelectAudio = { engine.selectAudioTrack(it) },
                    onSelectSub = { engine.selectSubtitleTrack(it) },
                    onPickExternalSub = {
                        activeSheet = ActiveSheet.NONE
                        onPickExternalSubtitle()
                    },
                    onSubtitleDelayChange = { engine.setSubtitleDelayMs(it) },
                    onAudioDelayChange = { engine.setAudioDelayMs(it) }
                )
                ActiveSheet.EQUALIZER -> EqualizerBottomSheet(
                    state = state,
                    onToggleEq = { engine.setEqEnabled(it) },
                    onSelectPreset = { engine.applyEqPreset(it) },
                    onBandChange = { idx, db -> engine.setEqBandGain(idx, db) }
                )
                ActiveSheet.SETTINGS -> SettingsBottomSheet(
                    state = state,
                    onSpeedChange = { engine.setPlaybackSpeed(it) },
                    onAspectChange = { engine.setAspectRatio(it) },
                    onDecoderChange = { engine.setDecoderPreference(it) },
                    onToggleLoop = { engine.toggleLoopPoint() }
                )
                ActiveSheet.INFO -> VideoInfoSheet(telemetry = state.telemetry)
                ActiveSheet.NONE -> Unit
            }
        }
    }
}

@Composable
private fun PlayerControlsOverlay(
    state: PlayerUiState,
    showCenterTransport: Boolean,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekDelta: (Long) -> Unit,
    onToggleLock: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenTracks: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenInfo: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.72f),
                    0.22f to Color.Transparent,
                    0.75f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.82f)
                )
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.currentTitle.substringBeforeLast('.').ifBlank { "Video" },
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (state.telemetry.width > 0) {
                        BadgeChip(state.telemetry.resolutionTier.label, ClayAmber)
                    }
                    if (state.telemetry.hdrMode != HdrMode.SDR) {
                        BadgeChip(state.telemetry.hdrMode.label, ClayCoralLight)
                    }
                    if (state.playbackSpeed != 1.0f) {
                        BadgeChip("${state.playbackSpeed}x", ClayIndigo)
                    }
                }
            }
            IconButton(onClick = onEnterPip) {
                Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "PiP", tint = Color.White)
            }
            IconButton(onClick = onToggleLock) {
                Icon(Icons.Rounded.LockOpen, contentDescription = "Lock", tint = Color.White)
            }
        }

        // Center Controls (hidden if error card is visible)
        if (showCenterTransport) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onSeekDelta(-10_000L) },
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                ) {
                    Icon(Icons.Rounded.Replay10, contentDescription = "Back 10s", tint = Color.White, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(28.dp))
                ClayAccentPill(
                    modifier = Modifier.size(68.dp),
                    cornerRadius = 34.dp,
                    topColor = ClayCoralLight,
                    bottomColor = ClayCoral,
                    shadowColor = ClayCoralDark,
                    onClick = onTogglePlay
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }
                Spacer(Modifier.width(28.dp))
                IconButton(
                    onClick = { onSeekDelta(10_000L) },
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                ) {
                    Icon(Icons.Rounded.Forward10, contentDescription = "Forward 10s", tint = Color.White, modifier = Modifier.size(28.dp))
                }
            }
        } else {
            Spacer(Modifier.height(1.dp))
        }

        // Bottom Floating Pill Dock
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xB8141822))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatTimeMs(state.positionMs), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                if (state.loopAMs != null) {
                    val loopLabel = if (state.loopBMs != null) {
                        "Repeat ${formatTimeMs(state.loopAMs)} – ${formatTimeMs(state.loopBMs)}"
                    } else {
                        "Repeat from ${formatTimeMs(state.loopAMs)}"
                    }
                    Text(loopLabel, color = ClayAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Text(formatTimeMs(state.durationMs), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
            }
            val dur = state.durationMs.coerceAtLeast(1L)
            val permille = AxilVideoEngine.scrubProgressPermille(state.positionMs, dur)
            Slider(
                value = permille.toFloat(),
                onValueChange = { onSeek((it.toLong() * dur) / 1000L) },
                valueRange = 0f..1000f,
                colors = SliderDefaults.colors(
                    thumbColor = ClayCoralLight,
                    activeTrackColor = ClayCoral,
                    inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                DockButton(Icons.Rounded.Subtitles, "Tracks", onOpenTracks)
                DockButton(Icons.Rounded.Equalizer, "EQ", onOpenEqualizer)
                DockButton(Icons.Rounded.Tune, "Playback", onOpenSettings)
                DockButton(Icons.Rounded.Info, "Info", onOpenInfo)
            }
        }
    }
}

@Composable
private fun DockButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(18.dp))
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun VideoInfoSheet(telemetry: PlayerTelemetry) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Video Info", color = InkPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        InfoRow("Resolution", if (telemetry.width > 0) "${telemetry.width} × ${telemetry.height}" else "Auto")
        InfoRow("Frame Rate", "${String.format("%.2f", telemetry.fps)} fps")
        InfoRow("Color", telemetry.hdrMode.label)
        InfoRow("Video Codec", telemetry.videoCodec)
        InfoRow("Audio", telemetry.audioCodec)
        InfoRow("Decoder", telemetry.decoderStrategy.label)
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ClayRecessed)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = InkSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Text(value, color = InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TracksBottomSheet(
    state: PlayerUiState,
    onSelectAudio: (Int) -> Unit,
    onSelectSub: (Int) -> Unit,
    onPickExternalSub: () -> Unit,
    onSubtitleDelayChange: (Long) -> Unit,
    onAudioDelayChange: (Long) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Audio & Subtitles", color = InkPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)

        Text("Audio", color = InkSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        if (state.audioTracks.isEmpty()) {
            Text("Default audio", color = InkSecondary, fontSize = 13.sp)
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.audioTracks) { track ->
                    FilterChip(
                        selected = track.isSelected,
                        onClick = { onSelectAudio(track.id) },
                        label = { Text(track.name) }
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Subtitles", color = InkSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = onPickExternalSub) {
                Text("+ Add file", color = ClayCoral, fontWeight = FontWeight.SemiBold)
            }
        }
        if (state.subtitleTracks.isEmpty()) {
            Text("No subtitles", color = InkSecondary, fontSize = 13.sp)
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.subtitleTracks) { track ->
                    FilterChip(
                        selected = track.isSelected,
                        onClick = { onSelectSub(track.id) },
                        label = { Text(track.name) }
                    )
                }
            }
        }

        Text("Subtitle sync: ${state.subtitleDelayMs} ms", color = InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Slider(
            value = state.subtitleDelayMs.toFloat(),
            onValueChange = { onSubtitleDelayChange(it.toLong()) },
            valueRange = -5000f..5000f
        )

        Text("Audio sync: ${state.audioDelayMs} ms", color = InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Slider(
            value = state.audioDelayMs.toFloat(),
            onValueChange = { onAudioDelayChange(it.toLong()) },
            valueRange = -2000f..2000f
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun EqualizerBottomSheet(
    state: PlayerUiState,
    onToggleEq: (Boolean) -> Unit,
    onSelectPreset: (EqPreset) -> Unit,
    onBandChange: (Int, Float) -> Unit
) {
    val freqLabels = listOf("60Hz", "170Hz", "310Hz", "600Hz", "1kHz", "3kHz", "6kHz", "12kHz", "14kHz", "16kHz")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Equalizer", color = InkPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Switch(checked = state.eqEnabled, onCheckedChange = onToggleEq)
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(EqPreset.entries) { preset ->
                FilterChip(
                    selected = state.eqPreset == preset && state.eqEnabled,
                    onClick = { onSelectPreset(preset) },
                    label = { Text(preset.label) }
                )
            }
        }

        state.eqBandsDb.forEachIndexed { idx, gain ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = freqLabels.getOrElse(idx) { "B$idx" },
                    color = InkSecondary,
                    fontSize = 11.sp,
                    modifier = Modifier.width(46.dp)
                )
                Slider(
                    value = gain,
                    onValueChange = { onBandChange(idx, it) },
                    valueRange = -12f..12f,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = String.format("%+.1f", gain),
                    color = InkPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.width(44.dp)
                )
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun SettingsBottomSheet(
    state: PlayerUiState,
    onSpeedChange: (Float) -> Unit,
    onAspectChange: (AspectRatioMode) -> Unit,
    onDecoderChange: (DecoderPreference) -> Unit,
    onToggleLoop: () -> Unit
) {
    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Playback", color = InkPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)

        Text("Speed", color = InkSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(speeds) { sp ->
                FilterChip(
                    selected = state.playbackSpeed == sp,
                    onClick = { onSpeedChange(sp) },
                    label = { Text("${sp}x") }
                )
            }
        }

        Text("Screen Fit", color = InkSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AspectRatioMode.entries) { mode ->
                FilterChip(
                    selected = state.aspectRatioMode == mode,
                    onClick = { onAspectChange(mode) },
                    label = { Text(mode.label) }
                )
            }
        }

        Text("Decoder", color = InkSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val labels = mapOf(
                DecoderPreference.AUTO_8K_HDR to "Auto",
                DecoderPreference.HARDWARE_ONLY to "Hardware",
                DecoderPreference.SOFTWARE_ALL_CODEC to "Software"
            )
            DecoderPreference.entries.forEach { pref ->
                FilterChip(
                    selected = state.decoderPreference == pref,
                    onClick = { onDecoderChange(pref) },
                    label = { Text(labels[pref] ?: pref.label) }
                )
            }
        }

        ClayAccentPill(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            cornerRadius = 18.dp,
            topColor = ClayCoralLight,
            bottomColor = ClayCoral,
            onClick = onToggleLoop
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Repeat, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                val btnLabel = when {
                    state.loopAMs == null -> "Set Repeat Start (A)"
                    state.loopBMs == null -> "Set Repeat End (B)"
                    else -> "Clear Repeat"
                }
                Text(btnLabel, color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}
