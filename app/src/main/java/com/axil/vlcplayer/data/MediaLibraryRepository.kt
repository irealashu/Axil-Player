package com.axil.vlcplayer.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.axil.vlcplayer.model.VideoItem
import com.axil.vlcplayer.nativebridge.AxilVideoEngine
import com.axil.vlcplayer.nativebridge.ContainerFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaLibraryRepository(private val context: Context) {

    suspend fun scanDeviceVideos(): List<VideoItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<VideoItem>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.SIZE
        )
        val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC"

        try {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val title = cursor.getString(nameCol) ?: "Video $id"
                    val durationMs = cursor.getLong(durCol).coerceAtLeast(0L)
                    val width = cursor.getInt(widthCol).coerceAtLeast(0)
                    val height = cursor.getInt(heightCol).coerceAtLeast(0)
                    val sizeBytes = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)

                    val container = sniffUriContainer(uri, title)
                    val tier = AxilVideoEngine.resolutionTier(width, height)
                    val bitrate = AxilVideoEngine.bitrateKbps(sizeBytes, durationMs)
                    val keyHash = AxilVideoEngine.mediaKeyHash(uri.toString())

                    items.add(
                        VideoItem(
                            id = id,
                            uri = uri,
                            title = title,
                            durationMs = durationMs,
                            width = width,
                            height = height,
                            sizeBytes = sizeBytes,
                            containerFormat = container,
                            resolutionTier = tier,
                            bitrateKbps = bitrate,
                            mediaKeyHash = keyHash
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            // Permission not granted yet; UI shows permission request & SAF file picker.
        }
        items
    }

    fun sniffUriContainer(uri: Uri, fallbackName: String = ""): ContainerFormat {
        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val buf = ByteArray(12)
                val read = stream.read(buf)
                if (read >= 6) {
                    val detected = AxilVideoEngine.sniffContainer(buf)
                    if (detected != ContainerFormat.UNKNOWN) return detected
                }
            }
        } catch (_: Exception) {
            // Fall back to extension inspection below.
        }
        val lower = fallbackName.lowercase()
        return when {
            lower.endsWith(".mkv") || lower.endsWith(".webm") -> ContainerFormat.MKV_WEBM
            lower.endsWith(".mp4") || lower.endsWith(".mov") || lower.endsWith(".m4v") -> ContainerFormat.MP4_MOV
            lower.endsWith(".avi") -> ContainerFormat.AVI
            lower.endsWith(".flv") -> ContainerFormat.FLV
            lower.endsWith(".ts") || lower.endsWith(".m2ts") -> ContainerFormat.MPEG_TS
            lower.endsWith(".ogg") || lower.endsWith(".ogv") -> ContainerFormat.OGG
            lower.endsWith(".wmv") || lower.endsWith(".asf") -> ContainerFormat.WMV_ASF
            else -> ContainerFormat.UNKNOWN
        }
    }
}
