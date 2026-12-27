package com.axil.vlcplayer.ui

import android.graphics.Bitmap
import android.os.Build
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.axil.vlcplayer.model.VideoItem
import com.axil.vlcplayer.nativebridge.ResolutionTier
import com.axil.vlcplayer.ui.components.ClayAccentPill
import com.axil.vlcplayer.ui.components.ClayCard
import com.axil.vlcplayer.ui.theme.ClayAmber
import com.axil.vlcplayer.ui.theme.ClayCanvas
import com.axil.vlcplayer.ui.theme.ClayCoral
import com.axil.vlcplayer.ui.theme.ClayCoralDark
import com.axil.vlcplayer.ui.theme.ClayCoralLight
import com.axil.vlcplayer.ui.theme.ClayIndigo
import com.axil.vlcplayer.ui.theme.ClayIndigoLight
import com.axil.vlcplayer.ui.theme.ClayRecessed
import com.axil.vlcplayer.ui.theme.ClaySurface
import com.axil.vlcplayer.ui.theme.InkPrimary
import com.axil.vlcplayer.ui.theme.InkSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun LibraryScreen(
    videos: List<VideoItem>,
    hasStoragePermission: Boolean,
    onRequestPermission: () -> Unit,
    onRefreshVideos: () -> Unit,
    onPickLocalFile: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onPlayStreamUrl: (url: String, title: String) -> Unit
) {
    var showStreamDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = ClayCanvas
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .statusBarsPadding(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Two Clean Sculpted Clay Action Buttons
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ClayAccentPill(
                        modifier = Modifier
                            .weight(1f)
                            .height(62.dp),
                        cornerRadius = 22.dp,
                        topColor = ClayCoralLight,
                        bottomColor = ClayCoral,
                        shadowColor = ClayCoralDark,
                        onClick = onPickLocalFile
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Text("Open File", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }

                    ClayAccentPill(
                        modifier = Modifier
                            .weight(1f)
                            .height(62.dp),
                        cornerRadius = 22.dp,
                        topColor = ClayIndigoLight,
                        bottomColor = ClayIndigo,
                        shadowColor = ClayIndigo,
                        onClick = { showStreamDialog = true }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Text("Stream URL", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                }
            }

            // Videos Section Header + Refresh
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (videos.isEmpty()) "Videos" else "Videos (${videos.size})",
                        color = InkPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!hasStoragePermission) {
                            TextButton(onClick = onRequestPermission) {
                                Text("Allow Access", color = ClayCoral, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        ClayCard(
                            modifier = Modifier.size(40.dp),
                            cornerRadius = 14.dp,
                            elevation = 6.dp,
                            onClick = onRefreshVideos,
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh",
                                tint = InkPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (videos.isEmpty()) {
                item {
                    ClayCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 28.dp,
                        elevation = 10.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(ClayRecessed),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VideoLibrary,
                                    contentDescription = null,
                                    tint = InkSecondary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Text(
                                text = if (hasStoragePermission) "No videos found" else "Access your videos",
                                color = InkPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Text(
                                text = "Tap Open File above to play any video on your device.",
                                color = InkSecondary,
                                fontSize = 13.sp
                            )
                            if (!hasStoragePermission) {
                                ClayAccentPill(
                                    modifier = Modifier
                                        .height(44.dp)
                                        .padding(horizontal = 4.dp),
                                    cornerRadius = 16.dp,
                                    topColor = ClayCoralLight,
                                    bottomColor = ClayCoral,
                                    onClick = onRequestPermission
                                ) {
                                    Text(
                                        text = "Allow Video Access",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                items(videos, key = { it.id }) { item ->
                    ClayVideoCard(item = item, onClick = { onPlayVideo(item) })
                }
            }
        }
    }

    if (showStreamDialog) {
        StreamUrlDialog(
            onDismiss = { showStreamDialog = false },
            onPlay = { url ->
                showStreamDialog = false
                val cleanTitle = url.substringAfterLast('/').substringBefore('?').ifBlank { "Stream" }
                onPlayStreamUrl(url.trim(), cleanTitle)
            }
        )
    }
}

@Composable
private fun ClayVideoCard(item: VideoItem, onClick: () -> Unit) {
    val context = LocalContext.current
    var thumb by remember(item.uri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(item.uri) {
        thumb = withContext(Dispatchers.IO) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val (tw, th) = com.axil.vlcplayer.nativebridge.AxilVideoEngine.thumbnailDims(item.width, item.height, 240)
                    context.contentResolver.loadThumbnail(item.uri, Size(tw, th), null)
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    val qualityLabel = when (item.resolutionTier) {
        ResolutionTier.UHD_8K -> "8K"
        ResolutionTier.UHD_4K -> "4K"
        ResolutionTier.QHD_2K -> "2K"
        ResolutionTier.FHD_1080P -> "1080p"
        ResolutionTier.HD_720P -> "HD"
        else -> null
    }

    ClayCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 24.dp,
        elevation = 9.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Rounded Thumbnail
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(62.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(ClayRecessed),
                contentAlignment = Alignment.Center
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb!!.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = ClayCoral,
                        modifier = Modifier.size(28.dp)
                    )
                }
                if (item.durationMs > 0L) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(5.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = formatTimeMs(item.durationMs),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Clean Title + Subtle Quality Pill
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.title.substringBeforeLast('.'),
                    color = InkPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (qualityLabel != null) {
                        val badgeColor = if (item.resolutionTier.code >= 4) ClayAmber else ClayIndigo
                        BadgeChip(text = qualityLabel, color = badgeColor)
                    }
                    if (item.sizeBytes > 0L) {
                        val mb = item.sizeBytes / (1024.0 * 1024.0)
                        val sizeText = if (mb >= 1024.0) String.format("%.1f GB", mb / 1024.0) else String.format("%.0f MB", mb)
                        Text(text = sizeText, color = InkSecondary, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun BadgeChip(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text = text, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun StreamUrlDialog(
    onDismiss: () -> Unit,
    onPlay: (String) -> Unit
) {
    var url by remember { mutableStateOf("https://") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ClaySurface,
        shape = RoundedCornerShape(28.dp),
        title = { Text("Stream URL", color = InkPrimary, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                singleLine = true,
                placeholder = { Text("Paste video link") },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            ClayAccentPill(
                modifier = Modifier.height(42.dp),
                cornerRadius = 14.dp,
                topColor = ClayCoralLight,
                bottomColor = ClayCoral,
                onClick = { if (url.isNotBlank()) onPlay(url) }
            ) {
                Text(
                    text = "Play",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 22.dp)
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = InkSecondary)
            }
        }
    )
}

fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) String.format("%d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
}
